package org.schabi.newpipe.extractor.utils;

import org.schabi.newpipe.extractor.exceptions.ParsingException;

import java.io.UnsupportedEncodingException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.regex.Pattern;

import javax.annotation.Nonnull;

/**
 * Android API 26+ compatible replacement for NewPipeExtractor v0.26.3's {@code Utils}.
 *
 * <p>Upstream {@code encodeUrlUtf8}/{@code decodeUrlUtf8} call the Java 10
 * {@code URLEncoder.encode(String, Charset)} and {@code URLDecoder.decode(String, Charset)}
 * overloads, which only exist on Android 13 (API 33+). On Android 8–12 (API 26–32),
 * calling them throws {@link NoSuchMethodError} on every YouTube extraction. Using the
 * {@code (String, String)} overloads keeps behavior identical across all Android API levels.</p>
 */
public final class Utils {
    public static final String HTTP = "http://";
    public static final String HTTPS = "https://";

    private static final String UTF8_NAME = StandardCharsets.UTF_8.name();
    private static final Pattern M_PATTERN = Pattern.compile("(https?)?://m\\.");
    private static final Pattern WWW_PATTERN = Pattern.compile("(https?)?://www\\.");

    private Utils() {
    }

    public static String encodeUrlUtf8(final String string) {
        try {
            return URLEncoder.encode(string, UTF8_NAME);
        } catch (final UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 is not supported", e);
        }
    }

    public static String decodeUrlUtf8(final String url) {
        try {
            return URLDecoder.decode(url, UTF8_NAME);
        } catch (final UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 is not supported", e);
        }
    }

    @Nonnull
    public static String removeNonDigitCharacters(@Nonnull final String toRemove) {
        return toRemove.replaceAll("\\D+", "");
    }

    public static long mixedNumberWordToLong(final String numberWord)
            throws NumberFormatException, ParsingException {
        String multiplier = "";
        try {
            multiplier = Parser.matchGroup("[\\d]+([\\.,][\\d]+)?([KMBkmb])+", numberWord, 2);
        } catch (final ParsingException ignored) {
        }
        final double count = Double.parseDouble(
                Parser.matchGroup1("([\\d]+([\\.,][\\d]+)?)", numberWord).replace(",", ".")
        );
        switch (multiplier.toUpperCase()) {
            case "K":
                return (long) (count * 1_000d);
            case "M":
                return (long) (count * 1_000_000d);
            case "B":
                return (long) (count * 1_000_000_000d);
            default:
                return (long) count;
        }
    }

    public static void checkUrl(final String regex, final String url) throws ParsingException {
        checkUrl(Pattern.compile(regex), url);
    }

    public static void checkUrl(final Pattern pattern, final String url) throws ParsingException {
        if (isNullOrEmpty(url)) {
            throw new IllegalArgumentException("Url can't be null or empty");
        }
        if (!Parser.isMatch(pattern, url.toLowerCase())) {
            throw new ParsingException("Url doesn't match the pattern");
        }
    }

    public static String replaceHttpWithHttps(final String url) {
        if (url == null) {
            return null;
        }
        if (url.startsWith(HTTP)) {
            return HTTPS + url.substring(HTTP.length());
        }
        return url;
    }

    public static String getQueryValue(@Nonnull final URL url, final String query) {
        final String urlQuery = url.getQuery();
        if (urlQuery != null) {
            for (final String param : urlQuery.split("&")) {
                final String[] pair = param.split("=", 2);
                final String key = decodeUrlUtf8(pair[0]);
                if (key.equals(query)) {
                    return decodeUrlUtf8(pair[1]);
                }
            }
        }
        return null;
    }

    @Nonnull
    public static URL stringToURL(final String url) throws MalformedURLException {
        try {
            return new URL(url);
        } catch (final MalformedURLException e) {
            if (("no protocol: " + url).equals(e.getMessage())) {
                return new URL(HTTPS + url);
            }
            throw e;
        }
    }

    public static boolean isHTTP(@Nonnull final URL url) {
        final String protocol = url.getProtocol();
        if (!protocol.equals("http") && !protocol.equals("https")) {
            return false;
        }
        final boolean usesDefaultPort = url.getPort() == url.getDefaultPort();
        final boolean omitsPort = url.getPort() == -1;
        return omitsPort || usesDefaultPort;
    }

    public static String removeMAndWWWFromUrl(final String url) {
        if (M_PATTERN.matcher(url).find()) {
            return url.replace("m.", "");
        }
        if (WWW_PATTERN.matcher(url).find()) {
            return url.replace("www.", "");
        }
        return url;
    }

    public static String removeUTF8BOM(@Nonnull final String input) {
        String result = input;
        if (result.startsWith("\uFEFF")) {
            result = result.substring(1);
        }
        if (result.endsWith("\uFEFF")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    public static String getBaseUrl(final String url) throws ParsingException {
        try {
            final URL uri = stringToURL(url);
            return uri.getProtocol() + "://" + uri.getAuthority();
        } catch (final MalformedURLException e) {
            final String msg = e.getMessage();
            if (msg != null && msg.startsWith("unknown protocol: ")) {
                return msg.substring("unknown protocol: ".length());
            }
            throw new ParsingException("Malformed url: " + url, e);
        }
    }

    public static String followGoogleRedirectIfNeeded(final String url) {
        try {
            final URL decoded = stringToURL(url);
            if (decoded.getHost().contains("google") && decoded.getPath().equals("/url")) {
                return decodeUrlUtf8(Parser.matchGroup1("&url=([^&]+)(?:&|$)", url));
            }
        } catch (final Exception ignored) {
        }
        return url;
    }

    public static boolean isNullOrEmpty(final String string) {
        return string == null || string.isEmpty();
    }

    public static boolean isNullOrEmpty(final Collection<?> collection) {
        return collection == null || collection.isEmpty();
    }

    public static <K, V> boolean isNullOrEmpty(final Map<K, V> map) {
        return map == null || map.isEmpty();
    }

    public static boolean isBlank(final String string) {
        if (string == null || string.isEmpty()) {
            return true;
        }
        for (int i = 0; i < string.length(); i++) {
            if (!Character.isWhitespace(string.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    @Nonnull
    public static String join(
            final String delimiter,
            final String mapJoin,
            @Nonnull final Map<? extends CharSequence, ? extends CharSequence> elements) {
        final StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (final Map.Entry<? extends CharSequence, ? extends CharSequence> entry : elements.entrySet()) {
            if (!first) {
                sb.append(delimiter);
            }
            sb.append(entry.getKey()).append(mapJoin).append(entry.getValue());
            first = false;
        }
        return sb.toString();
    }

    @Nonnull
    public static String nonEmptyAndNullJoin(final CharSequence delimiter, final String... elements) {
        final StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (final String element : elements) {
            if (!isNullOrEmpty(element) && !element.equals("null")) {
                if (!first) {
                    sb.append(delimiter);
                }
                sb.append(element);
                first = false;
            }
        }
        return sb.toString();
    }

    @Nonnull
    public static String getStringResultFromRegexArray(
            @Nonnull final String input,
            @Nonnull final String[] regexes) throws Parser.RegexException {
        return getStringResultFromRegexArray(input, regexes, 0);
    }

    @Nonnull
    public static String getStringResultFromRegexArray(
            @Nonnull final String input,
            @Nonnull final Pattern[] regexes) throws Parser.RegexException {
        return getStringResultFromRegexArray(input, regexes, 0);
    }

    @Nonnull
    public static String getStringResultFromRegexArray(
            @Nonnull final String input,
            @Nonnull final String[] regexes,
            final int group) throws Parser.RegexException {
        int count = 0;
        for (final String regex : regexes) {
            if (regex != null) {
                count++;
            }
        }
        final Pattern[] patterns = new Pattern[count];
        int idx = 0;
        for (final String regex : regexes) {
            if (regex != null) {
                patterns[idx++] = Pattern.compile(regex);
            }
        }
        return getStringResultFromRegexArray(input, patterns, group);
    }

    @Nonnull
    public static String getStringResultFromRegexArray(
            @Nonnull final String input,
            @Nonnull final Pattern[] regexes,
            final int group) throws Parser.RegexException {
        for (final Pattern regex : regexes) {
            try {
                final String result = Parser.matchGroup(regex, input, group);
                if (result != null) {
                    return result;
                }
            } catch (final Parser.RegexException ignored) {
            }
        }
        throw new Parser.RegexException("No regex matched the input on group " + group);
    }
}
