import app.wavefold.player.data.stats.*;
import app.wavefold.player.data.model.Song;
import java.time.*;
import java.util.*;
import kotlinx.serialization.json.Json;

public final class RecapCycleCheck {
  static int n;
  static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
  static List<Long> hours(int slot,long ms) {
    List<Long> list=new ArrayList<>(Collections.nCopies(24,0L)); list.set(slot,ms); return list;
  }
  static TrackEntry track(String id,Map<String,DayStats> d) {
    return new TrackEntry(id,id,"Artist","Album",null,null,null,d.values().stream().mapToLong(DayStats::getMs).sum(),
      d.values().stream().mapToInt(DayStats::getPlays).sum(),1796688000000L,new HashMap<>(d),false);
  }
  static StoredBucket bucket(Map<Integer,List<Long>> h) {
    Map<String,DayStats> days=Map.of("2026-12-07",new DayStats(5000,1),"2026-12-08",new DayStats(8000,2));
    NameEntry name=new NameEntry("Artist",null,null,null,13000,3,null,new HashMap<>(days));
    return new StoredBucket(1,"2026-12",List.of(track("content://same",days),
        track("content://after",Map.of("2026-12-08",new DayStats(9000,1)))),
        List.of(name),List.of(name),hours(5,13000),Map.of(7,5000L,8,8000L),days,days,days,h);
  }
  public static void main(String[] args) {
    RecapCycle cycle=RecapCycle.INSTANCE;
    check(cycle.start(2026).equals(LocalDate.of(2025,12,8)),"previous December opens");
    check(cycle.end(2026).equals(LocalDate.of(2026,12,7)),"December 7 inclusive");
    check(cycle.months(2026).size()==13,"13 partial/full calendar months");
    for(LocalDate d=LocalDate.of(2023,1,1);d.isBefore(LocalDate.of(2032,1,1));d=d.plusDays(1)) {
      int y=cycle.yearFor(d);
      check(!d.isBefore(cycle.start(y))&&!d.isAfter(cycle.end(y)),"day belongs to its window "+d);
      check(d.isBefore(cycle.start(y+1))&&d.isAfter(cycle.end(y-1)),"no overlap "+d);
    }
    StoredBucket source=bucket(Map.of(7,hours(5,5000),8,hours(9,8000)));
    RecapCycle.Slice closed=cycle.slice(source,2026), next=cycle.slice(source,2027);
    check(closed.getBucket().getTracks().size()==1,"after-cutoff track not in old recital");
    check(closed.getBucket().getTracks().get(0).getMs()==5000,"split same song");
    check(closed.getBucket().getTracks().get(0).getPlays()==1,"split play counts");
    check(next.getBucket().getTracks().size()==2,"late December belongs to next year");
    check(next.getBucket().getTracks().get(0).getMs()==8000,"no double counting");
    check(closed.getBucket().getArtists().get(0).getMs()==5000,"artist cutoff");
    check(next.getBucket().getAlbums().get(0).getMs()==8000,"album rollover");
    check(closed.getClockComplete()&&closed.getBucket().getHours().get(5)==5000,"exact clock first cycle");
    check(next.getClockComplete()&&next.getBucket().getHours().get(9)==8000,"exact clock next cycle");
    check(!cycle.slice(bucket(null),2026).getClockComplete(),"legacy clock not estimated");
    check(source.getTracks().get(0).getMs()==13000,"original monthly data unchanged");
    check(BucketMath.INSTANCE.plus(source,source).getHoursByDay().get(7).get(5)==10000,"peer merge daily hours");
    check(BucketMath.INSTANCE.minus(BucketMath.INSTANCE.plus(source,source),source).getHoursByDay().get(8).get(9)==8000,"peer subtraction daily hours");
    List<Song> tracks=RecapPlaylistTracksKt.recapPlaylistTracks(closed.getBucket().getTracks());
    ReplaySummary summary=new ReplaySummary(ReplayPeriod.THIS_YEAR,"2026",5000,1,
        List.of(new RankedSong(tracks.get(0),5000,1)),List.of(),List.of(),List.of(),hours(5,5000),"2026-12-07",5000,1,0,0,"2026-12",Map.of("2026-12-07",5000L));
    FrozenRecap frozen=FrozenRecap.Companion.of(new ReplayYearData(2026,summary,summary.getDailyListening(),List.of(),tracks.get(0)),tracks);
    String encoded=Json.Default.encodeToString(FrozenRecap.Companion.serializer(),frozen);
    source.getTracks().get(0).setMs(990000);
    FrozenRecap restored=Json.Default.decodeFromString(FrozenRecap.Companion.serializer(),encoded);
    check(restored.story().getSummary().getTotalMs()==5000,"frozen totals persist");
    check(restored.playlistTracks().size()==1&&"content://same".equals(restored.playlistTracks().get(0).getLocalUri()),"frozen playlist and URI");
    check(restored.story().getSummary().getSongs().get(0).getSong().getLocalUri()!=null,"local clip reference survives");
    check(restored.story().getDayMs().equals(Map.of("2026-12-07",5000L)),"frozen chart");
    System.out.println(n+" annual Recap cycle and snapshot checks passed");
  }
}
