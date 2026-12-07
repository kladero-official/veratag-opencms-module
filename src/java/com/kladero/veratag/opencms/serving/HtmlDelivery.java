package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.json.JsonCodec;
import com.kladero.veratag.opencms.model.ModelFailure;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.Pattern;

public final class HtmlDelivery {
    private static final int LIMIT = 16 * 1024 * 1024;
    private static final Set<String> RAW =
            Set.of("script", "style", "title", "textarea", "xmp", "iframe", "noembed", "noframes");
    private static final Pattern ATTRIBUTE =
            Pattern.compile("([^\\s=/<>]+)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+)))?");
    private final JsonCodec codec;

    public HtmlDelivery(JsonCodec codec) {
        this.codec = codec;
    }

    public byte[] inject(
            byte[] html, Charset charset, PageDisclosure disclosure, List<URI> rendererUrls) {
        if (disclosure.payload().isEmpty()) return html.clone();
        if (html.length > LIMIT)
            throw new ModelFailure(
                    "html_size", 500, "Published HTML exceeds the 16 MiB delivery limit.");
        try {
            String document =
                    charset.newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(html))
                            .toString();
            var positions = positions(document);
            String payload =
                    "<script type=\"application/json\" id=\"disclosure-data\">"
                            + codec.encodeHtmlSafe(disclosure.payload().orElseThrow())
                            + "</script>";
            StringBuilder scripts = new StringBuilder();
            for (URI uri : rendererUrls)
                scripts.append("<script src=\"")
                        .append(
                                uri.toASCIIString()
                                        .replace("&", "&amp;")
                                        .replace("\"", "&quot;")
                                        .replace("<", "&lt;"))
                        .append("\"></script>");
            String result =
                    document.substring(0, positions.head())
                            + payload
                            + document.substring(positions.head(), positions.body())
                            + scripts
                            + document.substring(positions.body());
            ByteBuffer bytes =
                    charset.newEncoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .encode(CharBuffer.wrap(result));
            byte[] output = new byte[bytes.remaining()];
            bytes.get(output);
            return output;
        } catch (CharacterCodingException e) {
            throw new ModelFailure(
                    "html_charset", 500, "Unsupported or invalid published HTML encoding.", e);
        }
    }

    private record Positions(int head, int body) {}

    private static ModelFailure invalid() {
        return new ModelFailure(
                "html_markup", 500, "Published HTML lacks unique genuine closing head/body tags.");
    }

    private Positions positions(String html) {
        int i = 0, head = -1, body = -1, templateDepth = 0;
        String raw = "";
        while (i < html.length()) {
            int start = html.indexOf('<', i);
            if (start < 0) break;
            if (!raw.isEmpty()) {
                if (!html.regionMatches(true, start + 1, "/" + raw, 0, raw.length() + 1)
                        || !boundary(html, start + 2 + raw.length())) {
                    i = start + 1;
                    continue;
                }
                raw = "";
            }
            if (html.startsWith("<!--", start)) {
                int end = html.indexOf("-->", start + 4);
                if (end < 0) throw invalid();
                i = end + 3;
                continue;
            }
            int nameStart = start + 1;
            boolean closing = nameStart < html.length() && html.charAt(nameStart) == '/';
            if (closing) nameStart++;
            if (nameStart >= html.length()) break;
            char first = html.charAt(nameStart);
            if (first == '!' || first == '?') {
                i = endTag(html, nameStart) + 1;
                continue;
            }
            if (!Character.isLetter(first)) {
                i = start + 1;
                continue;
            }
            int nameEnd = nameStart;
            while (nameEnd < html.length()
                    && (Character.isLetterOrDigit(html.charAt(nameEnd))
                            || html.charAt(nameEnd) == '-'
                            || html.charAt(nameEnd) == ':')) nameEnd++;
            String name = html.substring(nameStart, nameEnd).toLowerCase(Locale.ROOT);
            int end = endTag(html, nameEnd);
            if (!closing) {
                var attributes = ATTRIBUTE.matcher(html.substring(nameEnd, end));
                while (attributes.find())
                    if (attributes.group(1).equalsIgnoreCase("id")) {
                        String value =
                                attributes.group(2) != null
                                        ? attributes.group(2)
                                        : attributes.group(3) != null
                                                ? attributes.group(3)
                                                : attributes.group(4);
                        if ("disclosure-data".equals(value))
                            throw new ModelFailure(
                                    "html_conflict",
                                    500,
                                    "Published HTML already contains disclosure-data.");
                    }
            }
            if (name.equals("template")) {
                if (closing) templateDepth = Math.max(0, templateDepth - 1);
                else templateDepth++;
            }
            if (!closing && RAW.contains(name)) raw = name;
            if (closing && templateDepth == 0) {
                if (name.equals("head")) {
                    if (head >= 0) throw invalid();
                    head = start;
                } else if (name.equals("body")) {
                    if (body >= 0) throw invalid();
                    body = start;
                }
            }
            i = end + 1;
        }
        if (head < 0 || body <= head) throw invalid();
        return new Positions(head, body);
    }

    private static boolean boundary(String s, int i) {
        return i >= s.length()
                || Character.isWhitespace(s.charAt(i))
                || s.charAt(i) == '>'
                || s.charAt(i) == '/';
    }

    private static int endTag(String html, int start) {
        char quote = 0;
        for (int i = start; i < html.length(); i++) {
            char c = html.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '\'' || c == '"') quote = c;
            else if (c == '>') return i;
        }
        throw invalid();
    }
}
