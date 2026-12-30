import java.util.*;
import app.wavefold.player.data.stats.*;
import app.wavefold.player.data.model.Song;
import app.wavefold.player.data.OfflinePlaylists;
import app.wavefold.player.data.OfflinePlaylist;
public class RecapCheck {
  static int n;
  static void check(boolean ok, String key) { n++; if(!ok) throw new AssertionError(key); }
  static TrackEntry entry(String id, String title, long ms, int plays, long last, boolean podcast){
    return new TrackEntry(id,title,"Artist",null,null,null,null,ms,plays,last,new HashMap<>(),podcast);
  }
  public static void main(String[] args){
    List<LocalHomeScore> scores = List.of(
      new LocalHomeScore("old",1,50,0,0),
      new LocalHomeScore("repeat",4,5,4,5),
      new LocalHomeScore("month",3,8,0,8),
      new LocalHomeScore("once",6,1,1,1),
      new LocalHomeScore("preview",8,0,0,0));
    Map<String,List<String>> mix=LocalHomeRankingKt.automaticMixRanking(scores,50);
    check(mix.get("repeat").equals(List.of("repeat")),"repeat threshold");
    check(mix.get("replay").equals(List.of("month","repeat","once")),"30-day replay");
    check(LocalHomeRankingKt.automaticMixRanking(List.of(),50).isEmpty(),"empty history");
    check(LocalHomeRankingKt.automaticMixRanking(scores,1).get("replay").equals(List.of("month")),"bounded mixes");
    List<TrackEntry> raw=new ArrayList<>(List.of(
      entry("content://a","t",100,1,1,false),
      entry("content://a","updated",200,1,2,false),
      entry("content://b","t",10,1,1,false),
      entry("online","x",20,1,1,false),
      entry("pod","episode",20000,2,1,true),
      entry("zero","not heard",0,0,1,false)));
    for(int i=0;i<701;i++)raw.add(entry("file://"+i,"song",1,1,1,false));
    List<Song> recap=RecapPlaylistTracksKt.recapPlaylistTracks(raw);
    check(recap.size()==704,"all tracks beyond old cap, unique exact IDs");
    check(recap.get(0).getVideoId().equals("content://a"),"sum by identity");
    check(recap.get(0).getTitle().equals("updated"),"latest metadata");
    check(recap.get(0).getLocalUri().equals("content://a"),"local URI");
    check(recap.stream().anyMatch(s->s.getVideoId().equals("content://b")),"same title different file");
    check(recap.stream().anyMatch(s->s.getVideoId().equals("online") && s.getLocalUri()==null),"online reference, not a downloaded audio");
    check(recap.stream().noneMatch(s->s.getVideoId().equals("pod")||s.getVideoId().equals("zero")),"omit podcast and zero listening");
    OfflinePlaylists store = OfflinePlaylists.INSTANCE;
    check(Objects.equals(store.recapYear("local:offline:recap:2026"),2026),"recap year from stable id");
    check(Objects.equals(store.recapYear("local:offline:recap:2027"),2027),"different year description");
    check(store.recapYear("local:offline:mix:replay")==null,"mix is not an annual recap");
    check(store.recapYear("local:offline:recap:bad")==null,"malformed recap id");
    check(store.getPlaylists().getValue().stream().noneMatch(OfflinePlaylist::isRecap),"section starts empty");
    check(!store.saveRecap(2026,"Recap 2026",List.of(),null),"no empty recap");
    check(store.saveRecap(2026,"Recap 2026",recap,null),"save year");
    check(store.getPlaylists().getValue().stream().filter(OfflinePlaylist::isRecap).count()==1,"singular");
    store.saveRecap(2026,"Recap 2026",recap.subList(0,2),null);
    check(store.getPlaylists().getValue().stream().filter(OfflinePlaylist::isRecap).count()==1,"no duplicate annual playlist");
    check(store.get("local:offline:recap:2026").getSongs().size()==recap.size(),"second save cannot update");
    store.remove("local:offline:recap:2026",recap.get(0));
    store.rename("local:offline:recap:2026","wrong");
    check(!store.updateDetails("local:offline:recap:2026","wrong","wrong",null),"details immutable");
    check(store.get("local:offline:recap:2026").getTitle().equals("Recap 2026"),"rename rejected");
    check(store.get("local:offline:recap:2026").getSongs().size()==recap.size(),"remove rejected");
    check(store.add(List.of("recap:2026"),List.of(recap.get(0))).getAdded()==0,"add rejected");
    store.saveRecap(2027,"Recap 2027",recap,null);
    check(store.getPlaylists().getValue().stream().filter(OfflinePlaylist::isRecap).count()==2,"plural");
    store.delete("local:offline:recap:2026");
    store.delete("local:offline:recap:2027");
    check(store.getPlaylists().getValue().stream().filter(OfflinePlaylist::isRecap).count()==2,"protected deletion rejected");
    check(store.getPlaylists().getValue().get(0).isLiked(),"liked preserved");
    System.out.println(n+" mix/Recap assertions passed");
  }
}
