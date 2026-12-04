package de.morisoft.morimail.google;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.TransientMailException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

@WireMockTest
class GoogleTokenCacheTest {

    private static final String SCOPE = GoogleCredentialsTest.SCOPE;
    private static final String TOKEN_PATH = GoogleCredentialsTest.TOKEN_PATH;
    private static final Instant START = Instant.parse("2026-12-04T09:00:00Z");

    /** A clock the test moves by hand. */
    private static final class MutableClock extends Clock {
        private volatile Instant now = START;

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static String body(String token, String expiresIn) {
        return "{\"access_token\":\"" + token + "\",\"token_type\":\"Bearer\",\"expires_in\":" + expiresIn + "}";
    }

    private static void stubToken(String token, String expiresIn) {
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(okJson(body(token, expiresIn))));
    }

    private static GoogleCredentials refresh(WireMockRuntimeInfo wm, Clock clock) {
        return GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0")
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH))
                .forTest(clock, Duration.ofSeconds(5));
    }

    private static int requests() {
        return findAll(postRequestedFor(urlEqualTo(TOKEN_PATH))).size();
    }

    /** Answers t1 on the first request and t2 on every later one. */
    private static void stubTwoTokens(int delayMillis) {
        stubFor(post(urlEqualTo(TOKEN_PATH)).inScenario("tokens").whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("second")
                .willReturn(okJson(body("t1", "3599")).withFixedDelay(delayMillis)));
        stubFor(post(urlEqualTo(TOKEN_PATH)).inScenario("tokens").whenScenarioStateIs("second")
                .willReturn(okJson(body("t2", "3599")).withFixedDelay(delayMillis)));
    }

    private static <T> List<T> runTogether(int threads, Callable<T> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return call.call();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void tokenIsReusedWithinItsLifetime(WireMockRuntimeInfo wm) throws MailException {
        stubToken("cached-token", "3599");
        GoogleCredentials credentials = refresh(wm, new MutableClock());

        assertThat(credentials.accessToken(SCOPE)).isEqualTo("cached-token");
        assertThat(credentials.accessToken(SCOPE)).isEqualTo("cached-token");

        assertThat(requests()).isEqualTo(1);
    }

    @Test
    void tokenExpiresFiveMinutesBeforeTheEnd(WireMockRuntimeInfo wm) throws MailException {
        stubToken("cached-token", "3600");
        MutableClock clock = new MutableClock();
        GoogleCredentials credentials = refresh(wm, clock);

        credentials.accessToken(SCOPE);
        clock.advance(Duration.ofSeconds(3299));
        credentials.accessToken(SCOPE);
        assertThat(requests()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(1));
        credentials.accessToken(SCOPE);
        assertThat(requests()).isEqualTo(2);
    }

    @Test
    void shortLivedTokenIsNeverReused(WireMockRuntimeInfo wm) throws MailException {
        stubToken("short", "300");
        GoogleCredentials credentials = refresh(wm, new MutableClock());

        credentials.accessToken(SCOPE);
        credentials.accessToken(SCOPE);
        credentials.accessToken(SCOPE);

        assertThat(requests()).isEqualTo(3);
    }

    @Test
    void anotherScopeFetchesSeparately(WireMockRuntimeInfo wm) throws MailException {
        stubToken("scoped", "3599");
        GoogleCredentials credentials = refresh(wm, new MutableClock());

        credentials.accessToken("scope-a");
        credentials.accessToken("scope-b");
        assertThat(requests()).isEqualTo(2);

        credentials.accessToken("scope-b");
        assertThat(requests()).isEqualTo(2);
    }

    @Test
    void eightThreadsOnAnEmptyCacheMakeOneRequest(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(okJson(body("shared", "3599")).withFixedDelay(300)));
        GoogleCredentials credentials = refresh(wm, new MutableClock());

        List<String> tokens = runTogether(8, () -> credentials.accessToken(SCOPE));

        assertThat(tokens).hasSize(8).containsOnly("shared");
        assertThat(requests()).isEqualTo(1);
    }

    @Test
    void freshAccessTokenDropsTheRejectedToken(WireMockRuntimeInfo wm) throws MailException {
        stubTwoTokens(0);
        GoogleCredentials credentials = refresh(wm, new MutableClock());

        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t1");
        assertThat(credentials.freshAccessToken(SCOPE, "t1")).isEqualTo("t2");
        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t2");

        assertThat(requests()).isEqualTo(2);
    }

    @Test
    void freshAccessTokenKeepsAnotherToken(WireMockRuntimeInfo wm) throws MailException {
        stubToken("t1", "3599");
        GoogleCredentials credentials = refresh(wm, new MutableClock());
        credentials.accessToken(SCOPE);

        assertThat(credentials.freshAccessToken(SCOPE, "old-token")).isEqualTo("t1");

        assertThat(requests()).isEqualTo(1);
    }

    @Test
    void twoThreadsRejectingTheSameTokenCauseOneNewRequest(WireMockRuntimeInfo wm) throws Exception {
        stubTwoTokens(300);
        GoogleCredentials credentials = refresh(wm, new MutableClock());
        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t1");

        List<String> tokens = runTogether(2, () -> credentials.freshAccessToken(SCOPE, "t1"));

        assertThat(tokens).containsOnly("t2");
        assertThat(requests()).isEqualTo(2);
    }

    @Test
    void aFailedRequestIsNotCached(WireMockRuntimeInfo wm) throws MailException {
        stubFor(post(urlEqualTo(TOKEN_PATH)).inScenario("flaky").whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("up").willReturn(aResponse().withStatus(503)));
        stubFor(post(urlEqualTo(TOKEN_PATH)).inScenario("flaky").whenScenarioStateIs("up")
                .willReturn(okJson(body("recovered", "3599"))));
        GoogleCredentials credentials = refresh(wm, new MutableClock());

        assertThatThrownBy(() -> credentials.accessToken(SCOPE)).isInstanceOf(TransientMailException.class);
        assertThat(credentials.accessToken(SCOPE)).isEqualTo("recovered");

        assertThat(requests()).isEqualTo(2);
    }

    @Test
    void serviceAccountModeCachesTheSameWay(WireMockRuntimeInfo wm) throws Exception {
        stubTwoTokens(300);
        MutableClock clock = new MutableClock();
        GoogleCredentials credentials = GoogleCredentialsTest.serviceAccount(wm, clock);

        List<String> tokens = runTogether(8, () -> credentials.accessToken(SCOPE));
        assertThat(tokens).hasSize(8).containsOnly("t1");
        assertThat(requests()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(3298));
        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t1");
        assertThat(requests()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(1));
        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t2");
        assertThat(requests()).isEqualTo(2);
    }
}
