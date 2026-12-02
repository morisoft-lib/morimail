package de.morisoft.morimail.ses;

import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.TokenProvider;
import de.morisoft.morimail.TransportProvider;
import java.net.URI;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Provides the {@code ses} transport, which sends mail through the Amazon SES v2 {@code SendEmail}
 * call, signed with AWS Signature Version 4. It is one of the built-in transports.
 *
 * <p>The credentials travel as account options; the account takes no {@link TokenProvider}. The
 * account accepts exactly these options, all {@link String} values:
 *
 * <ul>
 *   <li>{@code region}, required: a region name such as {@code eu-central-1}.
 *   <li>{@code accessKeyId}, required: non-blank printable ASCII without spaces.
 *   <li>{@code secretAccessKey}, required: non-blank printable ASCII without spaces.
 *   <li>{@code sessionToken}, optional: printable ASCII without spaces; a blank value counts as
 *       absent.
 *   <li>{@code baseUrl}, optional: an absolute {@code https} URL with a host, a port from 1 to
 *       65535 if one is given, only ASCII letters, digits and {@code -._~/} in the path (no
 *       {@code //} and no {@code .} or {@code ..} segment; one trailing slash is dropped), and no
 *       query, fragment or user info;
 *       {@code http} is accepted only for {@code localhost}, {@code 127.0.0.1} and
 *       {@code [::1]}. It defaults to
 *       {@code https://email.}<i>region</i>{@code .amazonaws.com}; a FIPS or dual-stack host is
 *       reached through this option, while the {@code region} option still sets the credential
 *       scope.
 * </ul>
 *
 * <p>{@link #create(Map, TokenProvider)} throws {@link IllegalArgumentException} for an unknown
 * option key, a value that is not a {@link String} or breaks the rule of its option, a missing
 * required option, and a token provider. The message names the option key and never the value, so
 * a secret cannot reach a log through it.
 *
 * <p>This class is stateless and thread-safe.
 */
public final class SesTransportProvider implements TransportProvider {

    private static final Pattern REGION = Pattern.compile("[a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}");
    private static final Pattern PLAIN_PATH = Pattern.compile("[A-Za-z0-9._~/-]*");
    private static final Pattern EMPTY_OR_DOT_SEGMENT = Pattern.compile("//|(^|/)\\.{1,2}(/|$)");

    /** Creates the provider. */
    public SesTransportProvider() {
    }

    /**
     * Returns the transport id of this provider.
     *
     * @return the id {@code ses}
     */
    @Override
    public String id() {
        return "ses";
    }

    /**
     * Creates an SES transport for one account.
     *
     * @param options the account options {@code region}, {@code accessKeyId},
     *     {@code secretAccessKey}, {@code sessionToken} and {@code baseUrl}, as described in the
     *     class comment
     * @param auth must be {@code null}: the credentials are options, not a token provider
     * @return a new transport
     * @throws IllegalArgumentException if an option key is unknown, a value has the wrong type or
     *     breaks its rule, a required option is missing, or {@code auth} is not {@code null}
     */
    @Override
    public MailTransport create(Map<String, Object> options, TokenProvider auth) {
        String region = null;
        String accessKeyId = null;
        String secretAccessKey = null;
        String sessionToken = null;
        String baseUrl = null;
        for (Map.Entry<String, Object> option : options.entrySet()) {
            Object value = option.getValue();
            switch (option.getKey()) {
                case "region" -> {
                    if (!(value instanceof String text) || !REGION.matcher(text).matches()) {
                        throw new IllegalArgumentException("option region must be a region name such as eu-central-1");
                    }
                    region = text;
                }
                case "accessKeyId" -> {
                    if (!(value instanceof String text) || text.isBlank() || !printable(text)) {
                        throw new IllegalArgumentException(
                                "option accessKeyId must be a non-blank printable ASCII text");
                    }
                    accessKeyId = text;
                }
                case "secretAccessKey" -> {
                    if (!(value instanceof String text) || text.isBlank() || !printable(text)) {
                        throw new IllegalArgumentException(
                                "option secretAccessKey must be a non-blank printable ASCII text");
                    }
                    secretAccessKey = text;
                }
                case "sessionToken" -> {
                    if (!(value instanceof String text) || !text.isBlank() && !printable(text)) {
                        throw new IllegalArgumentException(
                                "option sessionToken must be printable ASCII text without spaces");
                    }
                    sessionToken = text.isBlank() ? null : text;
                }
                case "baseUrl" -> baseUrl = checkedBaseUrl(value);
                default -> throw new IllegalArgumentException("unknown option '" + option.getKey()
                        + "' for the ses transport; known options: region, accessKeyId, secretAccessKey,"
                        + " sessionToken, baseUrl");
            }
        }
        if (region == null) {
            throw new IllegalArgumentException("the ses transport needs option region");
        }
        if (accessKeyId == null) {
            throw new IllegalArgumentException("the ses transport needs option accessKeyId");
        }
        if (secretAccessKey == null) {
            throw new IllegalArgumentException("the ses transport needs option secretAccessKey");
        }
        if (auth != null) {
            throw new IllegalArgumentException("the ses transport takes no TokenProvider (auth)");
        }
        if (baseUrl == null) {
            baseUrl = "https://email." + region + ".amazonaws.com";
        }
        return new SesTransport(baseUrl, region, accessKeyId, secretAccessKey, sessionToken,
                SesTransport.REQUEST_TIMEOUT);
    }

    /** True when every character is printable ASCII and not a space; the text goes into a header. */
    private static boolean printable(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                return false;
            }
        }
        return true;
    }

    // Written twice on purpose: the ses and graph packages must not import each other.
    private static String checkedBaseUrl(Object value) {
        String problem = "option baseUrl must be an absolute https URL (http only for localhost)";
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException(problem);
        }
        URI uri;
        try {
            uri = URI.create(text);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(problem);
        }
        if (!secureOrLoopback(uri)) {
            throw new IllegalArgumentException(problem);
        }
        return text;
    }

    /**
     * True for https, and for http only when the host is this machine (a test server). A query, a
     * fragment or user info is refused: the send path is appended to the text, so they would move
     * the path that is signed away from the path that is sent. A port outside 1 to 65535 is
     * refused here, because the HTTP client would throw an unchecked exception on the first send.
     * The path may hold only ASCII letters, digits and {@code -._~/}, because it is signed once as
     * written, not encoded a second time; these are the characters that no encoding changes. An
     * empty segment ({@code //}) or a {@code .} or {@code ..} segment is refused too, because a
     * server that normalizes the path would evaluate another path than the one that was signed.
     */
    private static boolean secureOrLoopback(URI uri) {
        String host = uri.getHost();
        int port = uri.getPort();
        if (host == null || port == 0 || port > 65535 || uri.getRawQuery() != null || uri.getRawFragment() != null
                || uri.getRawUserInfo() != null || !PLAIN_PATH.matcher(uri.getRawPath()).matches()
                || EMPTY_OR_DOT_SEGMENT.matcher(uri.getRawPath()).find()) {
            return false;
        }
        if ("https".equalsIgnoreCase(uri.getScheme())) {
            return true;
        }
        return "http".equalsIgnoreCase(uri.getScheme())
                && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]"));
    }
}
