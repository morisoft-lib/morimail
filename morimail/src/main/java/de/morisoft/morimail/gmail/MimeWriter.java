package de.morisoft.morimail.gmail;

import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Writes a {@link MailMessage} as an RFC 5322 message with MIME parts (RFC 2045 to 2047).
 *
 * <p>The output is US-ASCII with CRLF line ends only. Every value that comes from the mail model
 * goes through one header writer: text that is not printable ASCII becomes RFC 2047 encoded-words,
 * and every header is folded at 76 characters with CRLF and a space, so a value cannot add a
 * header line or a part. Every body is base64 in lines of at most 76 characters.
 *
 * <p>This class holds no state and is safe for concurrent use.
 */
final class MimeWriter {

    private static final String CRLF = "\r\n";
    private static final byte[] CRLF_BYTES = CRLF.getBytes(StandardCharsets.US_ASCII);
    private static final int LINE_LIMIT = 76;
    /** 45 UTF-8 bytes give 60 base64 characters, so an encoded-word of 72 characters, below the 75 of RFC 2047. */
    private static final int MAX_WORD_BYTES = 45;
    private static final int MAX_LITERAL = 75;
    private static final String ATEXT_SPECIALS = "!#$%&'*+-/=?^_`{|}~";
    private static final Pattern LINE_ENDS = Pattern.compile("\r\n|\r|\n");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss xx", Locale.ENGLISH);

    private MimeWriter() {
    }

    /** One MIME entity: its content type, and its content headers, blank line and body without a final CRLF. */
    private record Entity(String contentType, byte[] bytes) {
    }

    /**
     * Writes the message. {@code now} is the value of the {@code Date} header.
     *
     * @param message the message to write
     * @param now the time for the {@code Date} header
     * @return the message as US-ASCII bytes with CRLF line ends
     * @throws InvalidMailException if a value cannot be written safely
     */
    static byte[] write(MailMessage message, Instant now) throws InvalidMailException {
        Entity content = content(message);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        put(out, "Date: " + DATE.format(ZonedDateTime.ofInstant(now, ZoneOffset.UTC)) + CRLF);
        put(out, "MIME-Version: 1.0" + CRLF);
        put(out, fold("From", addressTokens(List.of(message.from()))));
        addressHeader(out, "To", message.to());
        addressHeader(out, "Cc", message.cc());
        addressHeader(out, "Bcc", message.bcc());
        if (message.replyTo() != null) {
            put(out, fold("Reply-To", addressTokens(List.of(message.replyTo()))));
        }
        put(out, fold("Subject", subjectTokens(message.subject())));
        out.writeBytes(content.bytes());
        out.writeBytes(CRLF_BYTES);
        return out.toByteArray();
    }

    /**
     * Splits text into RFC 2047 B encoded-words of at most 45 UTF-8 bytes, cut at code point
     * boundaries, so no UTF-8 sequence and no surrogate pair is split. An empty text gives no words.
     */
    static List<String> encodedWords(String text) {
        List<String> words = new ArrayList<>();
        ByteArrayOutputStream chunk = new ByteArrayOutputStream();
        for (int codePoint : text.codePoints().toArray()) {
            byte[] bytes = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8);
            if (chunk.size() + bytes.length > MAX_WORD_BYTES) {
                words.add(encodedWord(chunk));
                chunk.reset();
            }
            chunk.writeBytes(bytes);
        }
        if (chunk.size() > 0) {
            words.add(encodedWord(chunk));
        }
        return words;
    }

    private static String encodedWord(ByteArrayOutputStream bytes) {
        return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(bytes.toByteArray()) + "?=";
    }

    private static Entity content(MailMessage message) {
        Entity text = isBlank(message.text()) ? null : textLeaf("text/plain", message.text());
        Entity html = isBlank(message.html()) ? null : textLeaf("text/html", message.html());
        if (text != null && html != null) {
            return multipart("alternative", List.of(), List.of(text, html));
        }
        return text != null ? text : html;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static Entity textLeaf(String contentType, String body) {
        byte[] bytes = LINE_ENDS.matcher(body).replaceAll(CRLF).getBytes(StandardCharsets.UTF_8);
        String headers = fold("Content-Type", List.of(contentType + ";", "charset=UTF-8"))
                + fold("Content-Transfer-Encoding", List.of("base64"));
        return leaf(contentType, headers, bytes);
    }

    /** A leaf: the given header lines, a blank line, and the content in base64 lines. */
    private static Entity leaf(String contentType, String headers, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        put(out, headers + CRLF);
        out.writeBytes(Base64.getMimeEncoder(LINE_LIMIT, CRLF_BYTES).encode(content));
        return new Entity(contentType, out.toByteArray());
    }

    /**
     * Wraps the children as {@code multipart/<subtype>}. {@code parameters} are written before the
     * boundary. The boundary is random and quoted; a base64 body cannot hold it, because the base64
     * alphabet has no hyphen.
     */
    private static Entity multipart(String subtype, List<String> parameters, List<Entity> children) {
        String boundary = "morimail-" + UUID.randomUUID();
        List<String> tokens = new ArrayList<>();
        tokens.add("multipart/" + subtype + ";");
        for (String parameter : parameters) {
            tokens.add(parameter + ";");
        }
        tokens.add("boundary=\"" + boundary + "\"");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        put(out, fold("Content-Type", tokens) + CRLF);
        for (Entity child : children) {
            put(out, "--" + boundary + CRLF);
            out.writeBytes(child.bytes());
            out.writeBytes(CRLF_BYTES);
        }
        put(out, "--" + boundary + "--");
        return new Entity("multipart/" + subtype, out.toByteArray());
    }

    private static void addressHeader(ByteArrayOutputStream out, String name, List<MailAddress> list) {
        if (!list.isEmpty()) {
            put(out, fold(name, addressTokens(list)));
        }
    }

    private static List<String> subjectTokens(String subject) {
        String text = subject == null ? "" : subject;
        if (isPrintable(text) && !text.contains("=?") && !text.startsWith(" ") && !text.endsWith(" ")
                && !text.contains("  ")) {
            List<String> words = text.isEmpty() ? List.of() : List.of(text.split(" "));
            if (words.stream().allMatch(word -> word.length() <= MAX_LITERAL)) {
                return words;
            }
        }
        return encodedWords(text);
    }

    /** The tokens of an address list; a comma ends every address but the last. */
    private static List<String> addressTokens(List<MailAddress> list) {
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            MailAddress address = list.get(i);
            List<String> own = new ArrayList<>();
            String name = address.displayName();
            if (name == null || name.isEmpty()) {
                own.add(address.email());
            } else {
                own.addAll(nameTokens(name));
                own.add("<" + address.email() + ">");
            }
            if (i < list.size() - 1) {
                own.set(own.size() - 1, own.get(own.size() - 1) + ",");
            }
            tokens.addAll(own);
        }
        return tokens;
    }

    /** A display name: one literal token when it can stay literal, else its encoded-words. */
    private static List<String> nameTokens(String name) {
        if (isPrintable(name) && !name.contains("=?")) {
            boolean plain = name.chars().allMatch(c -> c == ' ' || c >= '0' && c <= '9' || c >= 'A' && c <= 'Z'
                    || c >= 'a' && c <= 'z' || ATEXT_SPECIALS.indexOf(c) >= 0);
            String written = plain ? name : "\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
            if (written.length() <= MAX_LITERAL) {
                return List.of(written);
            }
        }
        return encodedWords(name);
    }

    private static boolean isPrintable(String text) {
        return text.chars().allMatch(c -> c >= 0x20 && c <= 0x7E);
    }

    /**
     * Writes a header: the name, a colon, then each token after a space, or after CRLF and a space
     * when the line would pass 76 characters. A token longer than 75 characters stands alone on its line.
     */
    private static String fold(String name, List<String> tokens) {
        StringBuilder out = new StringBuilder(name).append(':');
        int lineStart = 0;
        for (String token : tokens) {
            if (out.length() - lineStart + 1 + token.length() > LINE_LIMIT) {
                out.append(CRLF);
                lineStart = out.length();
            }
            out.append(' ').append(token);
        }
        return out.append(CRLF).toString();
    }

    private static void put(ByteArrayOutputStream out, String ascii) {
        out.writeBytes(ascii.getBytes(StandardCharsets.US_ASCII));
    }
}
