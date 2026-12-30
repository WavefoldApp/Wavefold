import java.util.*;
import app.wavefold.player.data.LocalCollectionEntry;
import app.wavefold.player.data.LocalCollectionFacts;
import app.wavefold.player.data.model.ArtistRef;

public class LocalCollectionFactsCheck {
    static int checks;
    static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++;
    }
    static LocalCollectionEntry entry(String credit, String id, String title, long duration, ArtistRef... refs) {
        return new LocalCollectionEntry(List.of(refs), credit, id, title, duration);
    }
    static LocalCollectionFacts facts(LocalCollectionEntry... entries) { return LocalCollectionFacts.fromEntries(List.of(entries)); }
    public static void main(String[] args) {
        var empty = facts();
        check(empty.getTracks() == 0 && empty.getArtists() == 0 && empty.getAlbums() == 0 && empty.getDurationMs() == 0, "empty");
        var compilation = facts(entry("A","comp1","Compilation",60000,new ArtistRef("A","a")), entry("B","comp1","Compilation",120000,new ArtistRef("B","b")));
        check(compilation.getAlbums() == 1, "compilation ID");
        check(compilation.getArtists() == 2, "compilation artists");
        check(compilation.getTracks() == 2 && compilation.getDurationMs() == 180000L, "tracks and duration");
        var names = facts(entry("Mate","x","Hits",10,new ArtistRef("Mate","one")),entry("Mate","y","Hits",20,new ArtistRef("Mate","two")));
        check(names.getArtists() == 2 && names.getAlbums() == 2, "homonyms distinct");
        var collaboration = facts(entry("A & B",null,"Album",30,new ArtistRef("A","one"),new ArtistRef("B","two")));
        check(collaboration.getArtists() == 2, "explicit credit identities");
        check(facts(entry("AC/DC",null,"Highway",300)).getArtists() == 1, "do not split band name");
        check(facts(entry(" <unknown> ",null,null,-20)).getArtists() == 0, "unknown");
        check(facts(entry("A",null,"Greatest Hits",50),entry("B",null,"Greatest Hits",60)).getAlbums() == 2, "tag-only separate artists");
        check(facts(entry("A",null,"Album",5),entry("a",null,"ALBUM",10)).getAlbums() == 1, "name normalization");
        check(facts(entry("Beyoncé",null,"Album",10),entry("BEYONCE",null,"Album",10,new ArtistRef("Beyonce","b"))).getArtists() == 1, "unlinked name meets unique ID");
        check(facts(entry("B",null,"",0)).getAlbums() == 0, "omit missing album");
        System.out.println(checks + " indexed collection summary checks passed");
    }
}
