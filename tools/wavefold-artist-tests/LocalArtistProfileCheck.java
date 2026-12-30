import java.util.*;
import app.wavefold.player.data.LocalArtistProfile;
import app.wavefold.player.data.model.*;
public class LocalArtistProfileCheck {
    static int count;
    static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        count++;
    }
    static BrowseItem artist(String id, String name) {
        return new BrowseItem(id, name, "", null, BrowseType.ARTIST, null);
    }
    static ArtistPage page(String name, String thumb, String description, String subscribers, String listeners) {
        return new ArtistPage(List.of(), null, List.of(), thumb, name, description, subscribers, listeners, null, null, null);
    }
    public static void main(String[] args) {
        check("UC1".equals(ArtistCreditsKt.uniqueArtistBrowseId("Beyoncé", List.of(artist("UC1", "BEYONCE")))), "accent/case");
        check("UC1".equals(ArtistCreditsKt.uniqueArtistBrowseId("Beyoncé", List.of(artist("UC1", "Beyoncé"), artist("UC1", "Beyoncé")))), "duplicate result");
        check(ArtistCreditsKt.uniqueArtistBrowseId("Mate", List.of(artist("UC1", "Mate"), artist("UC2", "Mate"))) == null, "ambiguous homonyms");
        check(ArtistCreditsKt.uniqueArtistBrowseId("2115", List.of(artist("UC1", "White 2115"))) == null, "similar name");
        check(ArtistCreditsKt.uniqueArtistBrowseId("", List.of(artist("UC1", ""))) == null, "blank");
        check(ArtistCreditsKt.uniqueArtistBrowseId("A", List.of(new BrowseItem("AL1","A","",null,BrowseType.ALBUM, null))) == null, "not artist");
        check("UC1".equals(ArtistCreditsKt.uniqueArtistBrowseId("中島美嘉", List.of(artist("UC2","中島美雪"), artist("UC1","中島美嘉")))), "CJK");
        var p = LocalArtistProfile.fromLanding("Beyoncé", page("BEYONCE", "https://example.invalid/img", "Bio", "1M", "2M"));
        check(p != null, "metadata accepted");
        check("https://example.invalid/img".equals(p.getThumbnailUrl()), "portrait");
        check("Bio".equals(p.getDescription()), "bio");
        check("1M".equals(p.getSubscriberCountText()) && "2M".equals(p.getMonthlyListenerCount()), "stats");
        check(LocalArtistProfile.fromLanding("A", page("B", "https://example.invalid/img", "Bio", null, null)) == null, "mismatched landing");
        check(LocalArtistProfile.fromLanding("A", page(null, "https://example.invalid/img", "Bio", null, null)) == null, "unknown landing");
        check(LocalArtistProfile.fromLanding("A", page("A", " ", " ", "", " ")) == null, "all empty");
        var partial = LocalArtistProfile.fromLanding("A", page("A", "file:///wrong", "Bio", null, ""));
        check(partial != null && partial.getThumbnailUrl() == null && "Bio".equals(partial.getDescription()) && partial.getMonthlyListenerCount() == null, "partial safe fallback");
        System.out.println(count + " artist metadata checks passed");
    }
}
