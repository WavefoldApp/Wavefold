import app.wavefold.player.ui.components.CollectionPlaybackIdentityKt;
import app.wavefold.player.data.model.PlaybackSourceType;
public class PlayingCollectionCheck {
    static int n;
    static void check(boolean value,String label) {
        if (!value) throw new AssertionError(label);
        n++;
    }
    static String active(boolean playing,PlaybackSourceType type,String id) {
        return CollectionPlaybackIdentityKt.playingCollectionId(playing,type,id);
    }
    static boolean match(String id,String current) { return CollectionPlaybackIdentityKt.collectionIsPlaying(id,current); }
    public static void main(String[] args) {
        String liked="local:offline:liked", all="local:all", mine="local:offline:p1";
        check(match(liked,active(true,PlaybackSourceType.BROWSE,liked)),"liked");
        check(match(all,active(true,PlaybackSourceType.BROWSE,all)),"automatic all");
        check(match(mine,active(true,PlaybackSourceType.BROWSE,mine)),"local playlist");
        check(match("VLPL123",active(true,PlaybackSourceType.BROWSE,"VLPL123")),"online");
        check(!match(liked,active(true,PlaybackSourceType.BROWSE,mine)),"same song in multiple playlists");
        check(!match(mine,active(false,PlaybackSourceType.BROWSE,mine)),"pause");
        check(!match(mine,active(true,PlaybackSourceType.HOME,mine)),"home");
        check(!match(mine,active(true,PlaybackSourceType.QUEUE,mine)),"queue");
        check(!match(mine,active(true,null,mine)),"unknown source");
        check(!match(null,active(true,PlaybackSourceType.BROWSE,null)),"missing identities");
        check(active(true,PlaybackSourceType.BROWSE," ")==null,"blank");
        check(!match("VLPL123",active(true,PlaybackSourceType.BROWSE,"VLPL124")),"switch playlist");
        System.out.println(n+" playlist animation source checks passed");
    }
}
