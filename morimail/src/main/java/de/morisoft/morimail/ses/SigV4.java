package de.morisoft.morimail.ses;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs a request with AWS Signature Version 4, following the AWS IAM user guide page "Create a
 * signed AWS API request". It signs the headers {@code content-type} (when given), {@code host},
 * {@code x-amz-date} and {@code x-amz-security-token} (when a session token is given), with an
 * empty query string and the path as given: that is all a SES SendEmail call needs. The class is
 * stateless; the method is safe for concurrent use.
 */
final class SigV4 {

    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private static final HexFormat HEX = HexFormat.of();

    private SigV4() {
    }

    /**
     * Returns the headers to add to the request: {@code x-amz-date}, {@code authorization} and, with
     * a non-blank session token, {@code x-amz-security-token}. The caller sends the {@code host}
     * and {@code content-type} headers itself, with exactly the values given here.
     *
     * @param method the HTTP method
     * @param path the raw path, used as the canonical URI
     * @param host the host as the HTTP client sends it, with the port when it is not the default
     * @param contentType the content type, or null when the request has none
     * @param body the body bytes that are sent
     * @param accessKeyId the access key id
     * @param secretKey the secret access key
     * @param sessionToken the session token; null or blank means none
     * @param region the region of the credential scope
     * @param service the signing name of the service
     * @param now the signing time
     * @return the headers, in insertion order
     */
    static Map<String, String> sign(String method, String path, String host, String contentType, byte[] body,
            String accessKeyId, String secretKey, String sessionToken, String region, String service,
            Instant now) {
        String amzDate = AMZ_DATE.format(now);
        String day = amzDate.substring(0, 8);
        boolean token = sessionToken != null && !sessionToken.isBlank();
        // Canonical headers in alphabetical order: content-type, host, x-amz-date, x-amz-security-token.
        StringBuilder headers = new StringBuilder();
        StringBuilder names = new StringBuilder();
        if (contentType != null) {
            headers.append("content-type:").append(contentType.strip()).append('\n');
            names.append("content-type;");
        }
        headers.append("host:").append(host).append('\n');
        headers.append("x-amz-date:").append(amzDate).append('\n');
        names.append("host;x-amz-date");
        if (token) {
            headers.append("x-amz-security-token:").append(sessionToken.strip()).append('\n');
            names.append(";x-amz-security-token");
        }
        String canonicalRequest = method + "\n" + path + "\n\n" + headers + "\n" + names + "\n"
                + HEX.formatHex(sha256(body));
        String scope = day + "/" + region + "/" + service + "/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n"
                + HEX.formatHex(sha256(canonicalRequest.getBytes(UTF_8)));
        byte[] key = hmac(("AWS4" + secretKey).getBytes(UTF_8), day);
        key = hmac(key, region);
        key = hmac(key, service);
        key = hmac(key, "aws4_request");
        String signature = HEX.formatHex(hmac(key, stringToSign));

        Map<String, String> result = new LinkedHashMap<>();
        result.put("x-amz-date", amzDate);
        result.put("authorization", "AWS4-HMAC-SHA256 Credential=" + accessKeyId + "/" + scope
                + ", SignedHeaders=" + names + ", Signature=" + signature);
        if (token) {
            result.put("x-amz-security-token", sessionToken);
        }
        return Collections.unmodifiableMap(result);
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("HmacSHA256 or SHA-256 is not available", e);
        }
    }

    private static byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HmacSHA256 or SHA-256 is not available", e);
        }
    }
}
