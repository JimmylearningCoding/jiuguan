package online.shangshui.starriver.tv;

import java.net.URI;
import java.util.regex.Pattern;

final class TableLink {
    static final String HOST = "manager.shangshui.online";
    static final String PATH = "/tv-clock.html";
    static final String BASE = "https://" + HOST + PATH;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");

    private TableLink() {}

    static String normalize(String input) {
        if (input == null) return null;
        String value = input.trim();
        if (value.startsWith("#")) value = value.substring(1);
        if (TOKEN.matcher(value).matches()) return BASE + "#" + value;

        try {
            URI uri = URI.create(value);
            String token = uri.getRawFragment();
            if ("https".equalsIgnoreCase(uri.getScheme())
                    && HOST.equalsIgnoreCase(uri.getHost())
                    && uri.getRawUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && PATH.equals(uri.getRawPath())
                    && uri.getRawQuery() == null
                    && token != null && TOKEN.matcher(token).matches()) {
                return BASE + "#" + token;
            }
        } catch (IllegalArgumentException ignored) {
            // The settings screen shows a validation error for malformed input.
        }
        return null;
    }
}
