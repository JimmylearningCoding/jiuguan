package online.shangshui.starriver.tv;

public final class TableLinkTest {
    public static void main(String[] args) {
        String token = "1234567890123456789012345678901234567890123";
        String valid = TableLink.BASE + "#" + token;
        expect(valid, valid);
        expect("  " + valid + "  ", valid);
        expect(token, valid);
        expect("#" + token, valid);
        expect("https://MANAGER.SHANGSHUI.ONLINE:443/tv-clock.html#" + token, valid);
        expect(null, null);
        expect("http://manager.shangshui.online/tv-clock.html#" + token, null);
        expect("https://manager.shangshui.online.evil.invalid/tv-clock.html#" + token, null);
        expect("https://evil.invalid@manager.shangshui.online/tv-clock.html#" + token, null);
        expect("https://manager.shangshui.online:8443/tv-clock.html#" + token, null);
        expect("https://manager.shangshui.online/tv-clock.html?key=x#" + token, null);
        expect("https://manager.shangshui.online/#" + token, null);
        expect(TableLink.BASE + "#" + token.substring(1), null);
        expect("file:///tv-clock.html#" + token, null);
        System.out.println("PASS: 14 table link validation cases");
    }

    private static void expect(String input, String expected) {
        String actual = TableLink.normalize(input);
        if (!java.util.Objects.equals(actual, expected)) {
            throw new AssertionError("Unexpected result for " + input + ": " + actual);
        }
    }
}
