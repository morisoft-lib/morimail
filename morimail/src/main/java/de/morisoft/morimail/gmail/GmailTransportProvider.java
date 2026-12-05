package de.morisoft.morimail.gmail;

import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.TokenProvider;
import de.morisoft.morimail.TransportProvider;
import java.net.URI;
import java.util.Map;

/**
 * Provides the {@code gmail} transport, which sends mail through the Gmail API
 * ({@code users.messages.send}, as a media upload of the finished message). It is one of the
 * built-in transports.
 *
 * <p>The account needs a {@link TokenProvider} whose tokens carry the scope
 * {@code https://www.googleapis.com/auth/gmail.send}; the token decides which mailbox sends. The
 * account accepts one option:
 *
 * <ul>
 *   <li>{@code baseUrl}, optional, a {@link String}: an absolute {@code https} URL with a host, a
 *       port from 1 to 65535 if one is given, and no query, fragment or user info; {@code http} is
 *       accepted only for {@code localhost}, {@code 127.0.0.1} and {@code [::1]}. One trailing
 *       slash is dropped. It defaults to {@value #DEFAULT_BASE_URL}.
 * </ul>
 *
 * <p>{@link #create(Map, TokenProvider)} throws {@link IllegalArgumentException} for an unknown
 * option key, a {@code baseUrl} that breaks its rule, and a missing token provider. The message
 * names the option key and never the value.
 *
 * <p>This class is stateless and thread-safe; the transports it creates are thread-safe too.
 */
public final class GmailTransportProvider implements TransportProvider {

    /** The Gmail API host, used when the account has no {@code baseUrl} option. */
    public static final String DEFAULT_BASE_URL = "https://gmail.googleapis.com";

    /** Creates the provider. */
    public GmailTransportProvider() {
    }

    /**
     * Returns the transport id of this provider.
     *
     * @return the id {@code gmail}
     */
    @Override
    public String id() {
        return "gmail";
    }

    /**
     * Creates a Gmail transport for one account.
     *
     * @param options the account options; only {@code baseUrl} is known
     * @param auth the token provider for the scope {@code gmail.send}; required
     * @return a new transport
     * @throws IllegalArgumentException if an option key is unknown, {@code baseUrl} breaks its rule, or
     *     {@code auth} is {@code null}
     */
    @Override
    public MailTransport create(Map<String, Object> options, TokenProvider auth) {
        String baseUrl = DEFAULT_BASE_URL;
        for (Map.Entry<String, Object> option : options.entrySet()) {
            switch (option.getKey()) {
                case "baseUrl" -> baseUrl = checkedBaseUrl(option.getValue());
                default -> throw new IllegalArgumentException("unknown option '" + option.getKey()
                        + "' for the gmail transport; known options: baseUrl");
            }
        }
        if (auth == null) {
            throw new IllegalArgumentException("the gmail transport needs a TokenProvider (auth)");
        }
        return new GmailTransport(baseUrl, auth, GmailTransport.REQUEST_TIMEOUT);
    }

    // Written in each transport package on purpose: the packages must not import each other.
    private static String checkedBaseUrl(Object value) {
        String problem = "option baseUrl must be an absolute https URL (http only for localhost)"
                + " without query, fragment or user info";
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
        return text.endsWith("/") ? text.substring(0, text.length() - 1) : text;
    }

    /**
     * True for https, and for http only when the host is this machine (a test server). A query, a
     * fragment or user info is refused: the send path is appended to the text, so they would change
     * where the token goes. A port outside 1 to 65535 can never work: above 65535 the HTTP client
     * throws an unchecked exception on the first send, and 0 can never connect.
     */
    private static boolean secureOrLoopback(URI uri) {
        String host = uri.getHost();
        int port = uri.getPort();
        if (host == null || port == 0 || port > 65535 || uri.getRawQuery() != null || uri.getRawFragment() != null
                || uri.getRawUserInfo() != null) {
            return false;
        }
        if ("https".equalsIgnoreCase(uri.getScheme())) {
            return true;
        }
        return "http".equalsIgnoreCase(uri.getScheme())
                && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]"));
    }
}
