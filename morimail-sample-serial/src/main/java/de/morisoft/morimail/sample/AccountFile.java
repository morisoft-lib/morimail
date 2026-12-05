package de.morisoft.morimail.sample;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.MalformedInputException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The values of an {@code account.properties} file. A blank value counts as absent (null). A value
 * may hold {@code ${NAME}} references, each replaced by the environment variable NAME.
 *
 * <p>The key {@code transport} picks the transport. Keys of the other transports are not used, but
 * their {@code ${NAME}} references are still expanded, so an unset variable there is still a problem.
 *
 * <p>Immutable and safe to share between threads.
 *
 * @param id the account id, key {@code account.id}
 * @param transport key {@code transport}: {@code graph} (also when the key is absent or blank),
 *     {@code ses} or {@code gmail}
 * @param tenantId key {@code tenantId}
 * @param clientId key {@code clientId}, used by graph and by gmail with a refresh token
 * @param from the sender address, key {@code from}
 * @param certificatePath key {@code certificate.path}, or null
 * @param certificatePasswordEnv key {@code certificate.passwordEnv}, the name of an environment
 *     variable, or null
 * @param secretEnv key {@code secretEnv}, the name of an environment variable, or null
 * @param region key {@code region}, or null
 * @param accessKeyId key {@code accessKeyId}, or null
 * @param secretAccessKeyEnv key {@code secretAccessKeyEnv}, the name of an environment variable,
 *     or null
 * @param sessionTokenEnv key {@code sessionTokenEnv}, the name of an environment variable, or null
 * @param keyFile key {@code keyFile}, the path of a service-account JSON key file, or null
 * @param mailbox key {@code mailbox}, the mailbox a service account acts for, or null when it is
 *     the from address
 * @param clientSecretEnv key {@code clientSecretEnv}, the name of an environment variable, or null
 * @param refreshTokenEnv key {@code refreshTokenEnv}, the name of an environment variable, or null
 */
record AccountFile(String id, String transport, String tenantId, String clientId, String from,
        String certificatePath, String certificatePasswordEnv, String secretEnv, String region,
        String accessKeyId, String secretAccessKeyEnv, String sessionTokenEnv, String keyFile,
        String mailbox, String clientSecretEnv, String refreshTokenEnv) {

    /** The NAME rule of spec section 8.1: a letter or underscore, then letters, digits and underscores. */
    static final String VARIABLE_NAME = "[A-Za-z_][A-Za-z0-9_]*";

    private static final Pattern REFERENCE = Pattern.compile("\\$\\{(" + VARIABLE_NAME + ")\\}");

    /**
     * Reads the file and adds one message to {@code problems} for every defect. A message names
     * the file, the key and for a reference the variable, never a value. Every {@code ${NAME}} in a
     * value is replaced by {@code env.apply(NAME)}, taken literally. Returns null when the file
     * cannot be read at all or a reference cannot be expanded; otherwise returns the record even
     * when keys are missing.
     */
    static AccountFile read(Path file, Function<String, String> env, List<String> problems) {
        Path fileName = file.getFileName();
        String name = fileName == null ? file.toString() : fileName.toString();
        if (!Files.isRegularFile(file)) {
            problems.add(name + ": file not found");
            return null;
        }
        Properties properties = new Properties();
        try {
            String text = Files.readString(file);
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            properties.load(new StringReader(text));
        } catch (MalformedInputException e) {
            problems.add(name + " is not valid UTF-8");
            return null;
        } catch (IOException e) {
            problems.add(name + ": cannot be read");
            return null;
        } catch (IllegalArgumentException e) {
            problems.add(name + ": contains a malformed unicode escape");
            return null;
        }
        int before = problems.size();
        String id = value(properties, "account.id", env, name, problems);
        String transport = value(properties, "transport", env, name, problems);
        AccountFile account = new AccountFile(id, transport == null ? "graph" : transport,
                value(properties, "tenantId", env, name, problems),
                value(properties, "clientId", env, name, problems),
                value(properties, "from", env, name, problems),
                value(properties, "certificate.path", env, name, problems),
                value(properties, "certificate.passwordEnv", env, name, problems),
                value(properties, "secretEnv", env, name, problems),
                value(properties, "region", env, name, problems),
                value(properties, "accessKeyId", env, name, problems),
                value(properties, "secretAccessKeyEnv", env, name, problems),
                value(properties, "sessionTokenEnv", env, name, problems),
                value(properties, "keyFile", env, name, problems),
                value(properties, "mailbox", env, name, problems),
                value(properties, "clientSecretEnv", env, name, problems),
                value(properties, "refreshTokenEnv", env, name, problems));
        boolean unresolved = problems.size() > before;
        require(name, "account.id", account.id, problems);
        if (account.transport.equals("ses")) {
            require(name, "from", account.from, problems);
            require(name, "region", account.region, problems);
            require(name, "accessKeyId", account.accessKeyId, problems);
            require(name, "secretAccessKeyEnv", account.secretAccessKeyEnv, problems);
        } else if (account.transport.equals("gmail")) {
            requireGmail(name, account, problems);
        } else if (account.transport.equals("graph")) {
            requireGraph(name, account, problems);
        } else {
            require(name, "from", account.from, problems);
            problems.add(name + ": key 'transport' must be graph, ses or gmail");
        }
        return unresolved ? null : account;
    }

    private static void requireGmail(String name, AccountFile account, List<String> problems) {
        require(name, "from", account.from, problems);
        boolean serviceAccount = account.keyFile != null || account.mailbox != null;
        boolean refreshToken = account.clientId != null || account.clientSecretEnv != null
                || account.refreshTokenEnv != null;
        if (serviceAccount && refreshToken) {
            problems.add(name + ": use either keyFile (with an optional mailbox) for a service account, "
                    + "or clientId, clientSecretEnv and refreshTokenEnv for a refresh token, not both");
        } else if (!serviceAccount && !refreshToken) {
            problems.add(name + ": no credential: set keyFile for a service account, "
                    + "or clientId, clientSecretEnv and refreshTokenEnv for a refresh token");
        } else if (serviceAccount) {
            require(name, "keyFile", account.keyFile, problems);
            if (account.mailbox != null && account.from != null
                    && !account.mailbox.equalsIgnoreCase(account.from)) {
                problems.add(name + ": key 'from' must be the address in key 'mailbox', "
                        + "the mailbox the service account acts for");
            }
        } else {
            require(name, "clientId", account.clientId, problems);
            require(name, "clientSecretEnv", account.clientSecretEnv, problems);
            require(name, "refreshTokenEnv", account.refreshTokenEnv, problems);
        }
    }

    private static void requireGraph(String name, AccountFile account, List<String> problems) {
        require(name, "tenantId", account.tenantId, problems);
        require(name, "clientId", account.clientId, problems);
        require(name, "from", account.from, problems);
        boolean hasPath = account.certificatePath != null;
        boolean hasPasswordEnv = account.certificatePasswordEnv != null;
        boolean hasSecret = account.secretEnv != null;
        if (hasSecret && (hasPath || hasPasswordEnv)) {
            problems.add(name + ": use either certificate.path with certificate.passwordEnv, "
                    + "or secretEnv, not both");
        } else if (!hasSecret && !hasPath && !hasPasswordEnv) {
            problems.add(name + ": no credential: set certificate.path and "
                    + "certificate.passwordEnv, or secretEnv");
        } else if (!hasSecret && hasPath != hasPasswordEnv) {
            problems.add(name + ": certificate.path and certificate.passwordEnv must be set together");
        }
    }

    private static String value(Properties properties, String key, Function<String, String> env,
            String name, List<String> problems) {
        String value = properties.getProperty(key);
        if (value == null) {
            return null;
        }
        value = REFERENCE.matcher(value).replaceAll(match -> {
            String replacement = env.apply(match.group(1));
            if (replacement != null && !replacement.isBlank()) {
                return Matcher.quoteReplacement(replacement);
            }
            problems.add(name + ": key '" + key + "' uses " + match.group()
                    + ", which is not set or is blank");
            return Matcher.quoteReplacement(match.group());
        });
        value = value.trim();
        return value.isEmpty() ? null : value;
    }

    private static void require(String name, String key, String value, List<String> problems) {
        if (value == null) {
            problems.add(name + ": missing key '" + key + "'");
        }
    }
}
