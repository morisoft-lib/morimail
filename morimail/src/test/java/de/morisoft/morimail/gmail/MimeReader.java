package de.morisoft.morimail.gmail;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A strict MIME reader for tests, written from RFC 5322, 2045, 2046, 2047 and 8187 and not from the
 * writer, so a defect in the writer does not cancel itself out. It throws {@link AssertionError}
 * with the rule and the line number for anything those RFCs forbid in what the writer is meant to
 * produce: a CR or LF outside CRLF, a byte above 0x7E or a control byte other than CR, LF and TAB, a
 * line over 998 characters, a header line with an encoded-word over 76, a base64 line over 76, a
 * header line without a colon, a multipart without its closing delimiter.
 */
final class MimeReader {

    private static final Pattern WORD = Pattern.compile("=\\?UTF-8\\?B\\?([A-Za-z0-9+/]+={0,2})\\?=");
    private static final Pattern HEADER_NAME = Pattern.compile("[!-9;-~]+");

    private MimeReader() {
    }

    /** A parsed entity. */
    record Part(List<Map.Entry<String, String>> headers, String contentType, Map<String, String> parameters,
            byte[] body, List<Part> children) {

        /** The first value of a header, unfolded, or null. */
        String header(String name) {
            return headers(name).stream().findFirst().orElse(null);
        }

        /** All values of a header, unfolded, in order. */
        List<String> headers(String name) {
            return headers.stream().filter(h -> h.getKey().equalsIgnoreCase(name)).map(Map.Entry::getValue).toList();
        }

        /** The header names in order. */
        List<String> headerNames() {
            return headers.stream().map(Map.Entry::getKey).toList();
        }

        /** The first value of a header with its B encoded-words decoded as UTF-8 (RFC 2047). */
        String decoded(String name) {
            String value = header(name);
            return value == null ? null : decodeWords(value);
        }

        /** The body as UTF-8 text. */
        String text() {
            return new String(body, StandardCharsets.UTF_8);
        }

        /** The disposition type of Content-Disposition, lower case, or null. */
        String disposition() {
            String value = header("Content-Disposition");
            if (value == null) {
                return null;
            }
            int semicolon = value.indexOf(';');
            return (semicolon < 0 ? value : value.substring(0, semicolon)).trim().toLowerCase(Locale.ROOT);
        }
    }

    /** Parses a whole message; see the class comment for what it refuses. */
    static Part parse(byte[] raw) {
        checkBytes(raw);
        String all = new String(raw, StandardCharsets.US_ASCII);
        if (!all.endsWith("\r\n")) {
            throw new AssertionError("the message does not end with CRLF");
        }
        List<String> lines = List.of(all.substring(0, all.length() - 2).split("\r\n", -1));
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).length() > 998) {
                throw new AssertionError("line " + (i + 1) + " is longer than 998 characters");
            }
        }
        return entity(lines, 0, lines.size());
    }

    private static void checkBytes(byte[] raw) {
        int line = 1;
        for (int i = 0; i < raw.length; i++) {
            int b = raw[i] & 0xFF;
            if (b == '\r') {
                if (i + 1 >= raw.length || raw[i + 1] != '\n') {
                    throw new AssertionError("line " + line + ": CR outside CRLF");
                }
            } else if (b == '\n') {
                if (i == 0 || raw[i - 1] != '\r') {
                    throw new AssertionError("line " + line + ": LF outside CRLF");
                }
                line++;
            } else if (b > 0x7E || b < 0x20 && b != '\t') {
                throw new AssertionError("line " + line + ": byte 0x" + Integer.toHexString(b) + " is not allowed");
            }
        }
    }

    /** Parses the lines from (inclusive) to (exclusive) as headers, a blank line and a body. */
    private static Part entity(List<String> lines, int from, int to) {
        List<Map.Entry<String, String>> headers = new ArrayList<>();
        int i = from;
        while (i < to && !lines.get(i).isEmpty()) {
            String line = lines.get(i);
            if (line.charAt(0) == ' ' || line.charAt(0) == '\t') {
                if (headers.isEmpty()) {
                    throw new AssertionError("line " + (i + 1) + ": continuation line before any header");
                }
                if (line.isBlank()) {
                    throw new AssertionError("line " + (i + 1) + ": folded line holds only white space");
                }
                Map.Entry<String, String> last = headers.remove(headers.size() - 1);
                headers.add(Map.entry(last.getKey(), last.getValue() + line));
            } else {
                int colon = line.indexOf(':');
                if (colon < 1 || !HEADER_NAME.matcher(line.substring(0, colon)).matches()) {
                    throw new AssertionError("line " + (i + 1) + ": not a header line");
                }
                headers.add(Map.entry(line.substring(0, colon), line.substring(colon + 1)));
            }
            if (line.contains("=?") && line.length() > 76) {
                throw new AssertionError("line " + (i + 1) + ": a header line with an encoded-word is over 76 characters");
            }
            i++;
        }
        List<Map.Entry<String, String>> trimmed = new ArrayList<>();
        for (Map.Entry<String, String> header : headers) {
            trimmed.add(Map.entry(header.getKey(), header.getValue().strip()));
        }
        int bodyStart = Math.min(i + 1, to);
        String contentTypeValue = "text/plain";
        String disposition = null;
        String encoding = "7bit";
        for (Map.Entry<String, String> header : trimmed) {
            switch (header.getKey().toLowerCase(Locale.ROOT)) {
                case "content-type" -> contentTypeValue = header.getValue();
                case "content-disposition" -> disposition = header.getValue();
                case "content-transfer-encoding" -> encoding = header.getValue().toLowerCase(Locale.ROOT);
                default -> { }
            }
        }
        int semicolon = contentTypeValue.indexOf(';');
        String contentType = (semicolon < 0 ? contentTypeValue : contentTypeValue.substring(0, semicolon))
                .trim().toLowerCase(Locale.ROOT);
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters(contentTypeValue, parameters);
        if (disposition != null) {
            parameters(disposition, parameters);
        }
        if (contentType.startsWith("multipart/")) {
            String boundary = parameters.get("boundary");
            if (boundary == null) {
                throw new AssertionError("multipart without a boundary parameter");
            }
            return new Part(trimmed, contentType, parameters, new byte[0],
                    children(lines, bodyStart, to, boundary));
        }
        List<String> body = lines.subList(bodyStart, to);
        byte[] content;
        if (encoding.equals("base64")) {
            content = base64(lines, bodyStart, to);
        } else {
            content = String.join("\r\n", body).getBytes(StandardCharsets.US_ASCII);
        }
        return new Part(trimmed, contentType, parameters, content, List.of());
    }

    private static byte[] base64(List<String> lines, int from, int to) {
        if (to - from == 1 && lines.get(from).isEmpty()) {
            return new byte[0];
        }
        StringBuilder joined = new StringBuilder();
        for (int i = from; i < to; i++) {
            String line = lines.get(i);
            if (line.isEmpty()) {
                throw new AssertionError("line " + (i + 1) + ": empty line inside a base64 body");
            }
            if (line.length() > 76) {
                throw new AssertionError("line " + (i + 1) + ": base64 line longer than 76 characters");
            }
            joined.append(line);
        }
        try {
            return Base64.getDecoder().decode(joined.toString());
        } catch (IllegalArgumentException e) {
            throw new AssertionError("base64 body is not valid base64: " + e.getMessage());
        }
    }

    /** Splits a multipart body at its delimiter lines; the closing delimiter is required. */
    private static List<Part> children(List<String> lines, int from, int to, String boundary) {
        String delimiter = "--" + boundary;
        String close = delimiter + "--";
        List<Part> children = new ArrayList<>();
        int start = -1;
        boolean closed = false;
        for (int i = from; i < to && !closed; i++) {
            String line = lines.get(i);
            if (line.equals(delimiter) || line.equals(close)) {
                if (start >= 0) {
                    children.add(entity(lines, start, i));
                }
                start = i + 1;
                closed = line.equals(close);
            }
        }
        if (!closed) {
            throw new AssertionError("multipart without the closing delimiter " + close);
        }
        return children;
    }

    /** Reads the parameters after the first semicolon of a header value into the map. */
    private static void parameters(String value, Map<String, String> into) {
        int semicolon = value.indexOf(';');
        if (semicolon < 0) {
            return;
        }
        int i = semicolon + 1;
        int n = value.length();
        while (true) {
            while (i < n && Character.isWhitespace(value.charAt(i))) {
                i++;
            }
            if (i >= n) {
                return;
            }
            int equals = value.indexOf('=', i);
            if (equals <= i) {
                throw new AssertionError("a parameter without a name or an equals sign in: " + value);
            }
            String name = value.substring(i, equals).toLowerCase(Locale.ROOT);
            if (!Pattern.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]+", name)) {
                throw new AssertionError("a parameter name that is not a token: " + name);
            }
            i = equals + 1;
            StringBuilder parameter = new StringBuilder();
            if (i < n && value.charAt(i) == '"') {
                i++;
                boolean closed = false;
                while (i < n && !closed) {
                    char c = value.charAt(i++);
                    if (c == '\\') {
                        if (i >= n) {
                            throw new AssertionError("a quoted string ends in a backslash");
                        }
                        parameter.append(value.charAt(i++));
                    } else if (c == '"') {
                        closed = true;
                    } else {
                        parameter.append(c);
                    }
                }
                if (!closed) {
                    throw new AssertionError("an unterminated quoted string in: " + value);
                }
            } else {
                while (i < n && value.charAt(i) != ';' && !Character.isWhitespace(value.charAt(i))) {
                    parameter.append(value.charAt(i++));
                }
            }
            while (i < n && Character.isWhitespace(value.charAt(i))) {
                i++;
            }
            if (i < n) {
                if (value.charAt(i) != ';') {
                    throw new AssertionError("parameters are not separated by a semicolon in: " + value);
                }
                i++;
            }
            String text = parameter.toString();
            if (name.endsWith("*")) {
                name = name.substring(0, name.length() - 1);
                text = rfc8187(text);
            }
            if (into.put(name, text) != null) {
                throw new AssertionError("the parameter " + name + " appears twice");
            }
        }
    }

    /** Decodes {@code UTF-8''} followed by percent-encoded bytes (RFC 8187). */
    private static String rfc8187(String value) {
        if (!value.startsWith("UTF-8''")) {
            throw new AssertionError("an extended parameter value does not start with UTF-8'': " + value);
        }
        String encoded = value.substring("UTF-8''".length());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int i = 0; i < encoded.length(); i++) {
            char c = encoded.charAt(i);
            if (c == '%') {
                if (i + 3 > encoded.length()) {
                    throw new AssertionError("a truncated percent escape in: " + value);
                }
                String hex = encoded.substring(i + 1, i + 3);
                if (!hex.matches("[0-9A-F]{2}")) {
                    throw new AssertionError("a percent escape that is not two upper-case hex digits: " + value);
                }
                bytes.write(Integer.parseInt(hex, 16));
                i += 2;
            } else if (Character.isLetterOrDigit(c) && c < 0x80 || "!#$&+-.^_`|~".indexOf(c) >= 0) {
                bytes.write(c);
            } else {
                throw new AssertionError("a character that is not an RFC 8187 attr-char: " + c);
            }
        }
        return strictUtf8(bytes.toByteArray());
    }

    private static String strictUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new AssertionError("not valid UTF-8", e);
        }
    }

    /** Decodes B encoded-words; white space between two adjacent words is dropped (RFC 2047 section 6.2). */
    static String decodeWords(String value) {
        Matcher matcher = WORD.matcher(value);
        StringBuilder out = new StringBuilder();
        int last = 0;
        boolean afterWord = false;
        while (matcher.find()) {
            String gap = value.substring(last, matcher.start());
            if (!(afterWord && gap.isBlank())) {
                out.append(gap);
            }
            if (matcher.group().length() > 75) {
                throw new AssertionError("an encoded-word longer than 75 characters");
            }
            out.append(strictUtf8(Base64.getDecoder().decode(matcher.group(1))));
            last = matcher.end();
            afterWord = true;
        }
        return out.append(value.substring(last)).toString();
    }
}
