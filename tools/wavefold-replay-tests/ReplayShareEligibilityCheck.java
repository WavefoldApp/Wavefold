import app.wavefold.player.data.model.*;
import app.wavefold.player.data.stats.*;
import app.wavefold.player.ui.replay.*;
import app.wavefold.player.ui.replay.year.*;
import java.time.YearMonth;
import java.util.*;

public final class ReplayShareEligibilityCheck {
    static int checks;
    static void check(boolean actual, boolean expected, String name) {
        checks++;
        if (actual != expected) throw new AssertionError(name + ": " + actual + " expected " + expected);
    }
    static RankedSong track(String id) {
        return new RankedSong(new Song(id, "Track "+id, "Artist "+id, null, null, null, List.of(), null,
            "Album "+id, false, false, false, null, QueueTier.CONTEXT, null, null, null,
            null, null, null, null, null, null, false, null, null, null, null, null, null, null), 180000, 1);
    }
    static ReplaySummary summary(int size, long total, boolean details) {
        List<RankedSong> songs = new ArrayList<>();
        List<RankedEntry> charts = new ArrayList<>();
        for(int i=0;i<size;i++) {
            songs.add(track(""+i));
            if(details) charts.add(new RankedEntry("Artist "+i, null, null, null, 180000, 1));
        }
        return new ReplaySummary(ReplayPeriod.THIS_YEAR,"2026",total,size,songs,charts,charts,
            details ? List.of(new RankedEntry("Genre",null,null,null,total,size)) : List.of(),
            details ? List.of(total) : List.of(), details ? "2026-12-23" : null, details ? total : 0,
            size, details ? size : 0, details ? size : 0, null, Map.of());
    }
    static void run(ReplaySummary s, Set<ReplayStoryPage> ordinary, Set<YearSlide> annual, boolean overall, boolean months) {
        for (ReplayStoryPage p : ReplayStoryPage.values())
            check(ReplayModelKt.canShareReplayPage(s,p),ordinary.contains(p),"ordinary "+s.getTotalMs()+" "+p);
        check(ReplayModelKt.canShareReplayPage(s,null),overall,"whole poster");
        List<ReplayMonthTop> tops = months ? List.of(new ReplayMonthTop(YearMonth.of(2026,11),s.getSongs().get(0)),
            new ReplayMonthTop(YearMonth.of(2026,12),s.getSongs().get(1))) : List.of();
        ReplayYear y = new ReplayYear(new ReplayYearData(2026,s,Map.of(),tops,null));
        for (YearSlide p : YearSlide.values())
            check(y.canShare(p),annual.contains(p),"annual "+s.getTotalMs()+" "+p);
    }
    public static void main(String[] args) {
        run(summary(0,0,false),Set.of(),Set.of(),false,false);
        run(summary(1,30000,false), Set.of(ReplayStoryPage.SONGS, ReplayStoryPage.HABITS, ReplayStoryPage.SUMMARY),
            Set.of(YearSlide.SONG_REVEAL,YearSlide.DISCOVERY,YearSlide.SUMMARY),true,false);
        run(summary(1,180000,false), Set.of(ReplayStoryPage.MINUTES,ReplayStoryPage.SONGS,ReplayStoryPage.HABITS,ReplayStoryPage.SUMMARY),
            Set.of(YearSlide.MINUTES,YearSlide.SONG_REVEAL,YearSlide.DISCOVERY,YearSlide.SUMMARY),true,false);
        EnumSet<ReplayStoryPage> ordinary=EnumSet.allOf(ReplayStoryPage.class); ordinary.remove(ReplayStoryPage.INTRO);
        EnumSet<YearSlide> annual=EnumSet.allOf(YearSlide.class); annual.remove(YearSlide.OPENER);
        run(summary(3,540000,true),ordinary,annual,true,true);
        System.out.println(checks+" share eligibility checks passed");
    }
}
