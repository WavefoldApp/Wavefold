import app.wavefold.player.ui.screens.LocalHomePlaybackKt;

public final class LocalHomePlaybackCheck {
    static int checks;
    static void expect(boolean expected, String id, String uri, String current, String currentUri, boolean playing) {
        boolean actual = LocalHomePlaybackKt.localHomeTrackIsPlaying(id, uri, current, currentUri, playing);
        if (expected != actual) throw new AssertionError("expected " + expected + ": " + id + " / " + current);
        checks++;
    }
    public static void main(String[] args) {
        String a = "content://media/external/audio/media/1";
        String b = "content://media/external/audio/media/2";
        expect(true, "a", a, "a", a, true);
        expect(false, "b", b, "a", a, true);
        expect(false, "a", a, "a", a, false);
        expect(false, "a", a, null, null, true);
        expect(false, "a", a, "", a, true);
        expect(true, "a", a, "b", a, true); // catalogue ID changed, same local file
        expect(false, "a", a, "a", b, true); // same catalogue ID, different local file
        expect(true, "a", a, "a", null, true);
        expect(false, "a", a, "b", null, true);
        expect(true, "a", null, "a", a, true);
        expect(false, "a", a, "b", b, false);
        expect(false, "a", a, null, null, false);
        System.out.println(checks + " local Home playback identity checks passed");
    }
}
