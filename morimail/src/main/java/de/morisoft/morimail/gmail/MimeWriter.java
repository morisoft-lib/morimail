package de.morisoft.morimail.gmail;

import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailMessage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
    private static final int MAX_EMAIL = 254;
    private static final int MAX_CONTENT_TYPE = 127;
    private static final int MAX_CONTENT_ID = 250;
    private static final int MAX_FILE_NAME_PARAMETER = 900;
    private static final String RFC8187_SPECIALS = "!#$&+-.^_`|~";
    private static final Pattern LINE_ENDS = Pattern.compile("\r\n|\r|\n");
    private static final Pattern CONTENT_TYPE = Pattern.compile(
            "[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss xx", Locale.ENGLISH);

    private MimeWriter() {
    }

    /** One MIME entity: its content type, and its content headers, blank line and body, every line ended by CRLF. */
    private record Entity(String contentType, byte[] bytes) {
    }

    /**
     * Writes the message. {@code now} is the value of the {@code Date} header.
     *
     * @param message the message to write
     * @param now the time for the {@code Date} header
     * @return the message as US-ASCII bytes with CRLF line ends
     * @throws InvalidMailException if a value cannot be written safely, or an attachment cannot be read
     */
    static byte[] write(MailMessage message, Instant now) throws InvalidMailException {
        checkWritable(message);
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

    /**
     * Refuses a message this writer cannot write safely. Each message names the field and the rule,
     * never the value. {@link #write} calls this first, so a hand-built message is refused too.
     *
     * @param message the message to check
     * @throws InvalidMailException if a value cannot be written safely
     */
    static void checkWritable(MailMessage message) throws InvalidMailException {
        if (message.from() == null) {
            throw new InvalidMailException("from is required");
        }
        checkAddress("from", message.from());
        checkAddresses("to", message.to());
        checkAddresses("cc", message.cc());
        checkAddresses("bcc", message.bcc());
        if (message.replyTo() != null) {
            checkAddress("replyTo", message.replyTo());
        }
        if (isBlank(message.text()) && isBlank(message.html())) {
            throw new InvalidMailException("a text or an HTML body is required");
        }
        for (int i = 0; i < message.attachments().size(); i++) {
            checkAttachment("attachments[" + i + "]", message.attachments().get(i));
        }
    }

    private static void checkAddresses(String field, List<MailAddress> list) throws InvalidMailException {
        for (int i = 0; i < list.size(); i++) {
            checkAddress(field + "[" + i + "]", list.get(i));
        }
    }

    private static void checkAddress(String field, MailAddress address) throws InvalidMailException {
        String email = address == null ? null : address.email();
        if (email == null || email.isEmpty()) {
            throw new InvalidMailException(field + ": the email address is missing");
        }
        if (email.length() > MAX_EMAIL) {
            throw new InvalidMailException(field + ": the email address is longer than 254 characters");
        }
        for (int i = 0; i < email.length(); i++) {
            char c = email.charAt(i);
            if (c < 0x21 || c > 0x7E || ",;<>()[]\\\":".indexOf(c) >= 0) {
                throw new InvalidMailException(field + ": the email address must be printable ASCII without"
                        + " white space or any of , ; < > ( ) [ ] \\ \" :");
            }
        }
        int at = email.indexOf('@');
        if (at < 1 || at != email.lastIndexOf('@') || at == email.length() - 1) {
            throw new InvalidMailException(field
                    + ": the email address must hold exactly one at sign with text before and after it");
        }
    }

    private static void checkAttachment(String field, Attachment attachment) throws InvalidMailException {
        if (attachment == null || attachment.file() == null) {
            throw new InvalidMailException(field + ": the file is missing");
        }
        String filename = attachment.filename();
        if (filename == null || filename.isBlank()) {
            throw new InvalidMailException(field + ": the file name is missing or blank");
        }
        String type = attachment.contentType();
        if (type == null || type.length() > MAX_CONTENT_TYPE || !CONTENT_TYPE.matcher(type).matches()) {
            throw new InvalidMailException(field
                    + ": the content type must be type/subtype with no parameters, at most 127 characters");
        }
        String id = attachment.contentId();
        if (id != null && (id.isEmpty() || id.length() > MAX_CONTENT_ID || id.chars().anyMatch(
                c -> c < 0x21 || c > 0x7E || "<>\"'()".indexOf(c) >= 0))) {
            throw new InvalidMailException(field + ": the content ID must be 1 to 250 printable ASCII"
                    + " characters, none of < > \" ' ( )");
        }
        if (parameter("filename", filename).length() > MAX_FILE_NAME_PARAMETER) {
            throw new InvalidMailException(
                    field + ": the file name is too long to write, more than 900 characters after encoding");
        }
    }

    /**
     * The number of bytes the writer needs for a file of that many bytes: the base64 lines of at most
     * 76 characters, each with its CRLF. Zero for an empty file.
     *
     * @param bytes the size of the file
     * @return the written size of its body
     */
    static long base64Length(long bytes) {
        if (bytes == 0) {
            return 0;
        }
        long encoded = 4 * ((bytes + 2) / 3);
        return encoded + 2 * ((encoded + LINE_LIMIT - 1) / LINE_LIMIT);
    }

    /**
     * Nests the parts bottom-up, one wrap per level and only when the level has more than one child:
     * alternative [text, html], then related [body, inline images], then mixed [body, attachments].
     */
    private static Entity content(MailMessage message) throws InvalidMailException {
        Entity text = isBlank(message.text()) ? null : textLeaf("text/plain", message.text());
        Entity html = isBlank(message.html()) ? null : textLeaf("text/html", message.html());
        Entity body = text != null && html != null
                ? multipart("alternative", List.of(), List.of(text, html)) : text != null ? text : html;
        List<Entity> inline = new ArrayList<>();
        List<Entity> regular = new ArrayList<>();
        for (Attachment attachment : message.attachments()) {
            (attachment.contentId() != null ? inline : regular).add(filePart(attachment));
        }
        if (!inline.isEmpty()) {
            inline.add(0, body);
            body = multipart("related", List.of("type=\"" + body.contentType() + "\""), inline);
        }
        if (!regular.isEmpty()) {
            regular.add(0, body);
            body = multipart("mixed", List.of(), regular);
        }
        return body;
    }

    private static Entity filePart(Attachment attachment) throws InvalidMailException {
        byte[] content;
        try {
            content = Files.readAllBytes(attachment.file());
        } catch (IOException e) {
            throw new InvalidMailException("attachment " + attachment.filename() + " cannot be read");
        }
        boolean inline = attachment.contentId() != null;
        String headers = fold("Content-Type",
                        List.of(attachment.contentType() + ";", parameter("name", attachment.filename())))
                + fold("Content-Disposition",
                        List.of((inline ? "inline" : "attachment") + ";", parameter("filename", attachment.filename())))
                + (inline ? fold("Content-ID", List.of("<" + attachment.contentId() + ">")) : "")
                + fold("Content-Transfer-Encoding", List.of("base64"));
        return leaf(attachment.contentType(), headers, content);
    }

    /**
     * A file-name parameter: a quoted string for printable ASCII, else the RFC 8187 form
     * {@code name*=UTF-8''} with percent-encoding. Never an RFC 2231 continuation.
     */
    private static String parameter(String name, String value) {
        if (isPrintable(value)) {
            return name + "=\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        }
        StringBuilder out = new StringBuilder(name).append("*=UTF-8''");
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            char c = (char) (b & 0xFF);
            if (c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z'
                    || RFC8187_SPECIALS.indexOf(c) >= 0) {
                out.append(c);
            } else {
                out.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 0xF, 16)));
            }
        }
        return out.toString();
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

    /**
     * A leaf: the given header lines, a blank line, and the content in base64 lines. The encoder
     * writes no CRLF after the last line, so it is added here; an empty body writes nothing.
     */
    private static Entity leaf(String contentType, String headers, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        put(out, headers + CRLF);
        byte[] encoded = Base64.getMimeEncoder(LINE_LIMIT, CRLF_BYTES).encode(content);
        out.writeBytes(encoded);
        if (encoded.length > 0) {
            out.writeBytes(CRLF_BYTES);
        }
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
        }
        put(out, "--" + boundary + "--" + CRLF);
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
