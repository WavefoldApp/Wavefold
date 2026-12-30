import java.util.*;
import app.wavefold.player.data.*;
import kotlinx.serialization.json.Json;
public final class OrganizationCheck {
  static int n;
  static void check(boolean b,String msg){n++;if(!b)throw new AssertionError(msg);}
  public static void main(String[] args) {
    LibraryOrganizationState original = new LibraryOrganizationState(List.of(),Map.of(),Set.of(),Map.of());
    PlaylistFolder blue = new PlaylistFolder("blue","Rock","blue"), rose = new PlaylistFolder("rose","Pop","rose");
    LibraryOrganizationState s = original.putFolder(blue).putFolder(rose);
    check(s.getFolders().size()==2,"creates separate folder IDs");
    check(s.putFolder(new PlaylistFolder("third","rock","slate"))==null,"duplicate case-insensitive names rejected");
    check(s.root("local:offline:p1"),"new playlist lives at root");
    LibraryOrganizationState moved=s.move("local:offline:p1","blue");
    check(!moved.root("local:offline:p1")&&moved.inFolder("local:offline:p1","blue"),"move not duplicate");
    check(s.root("local:offline:p1"),"original immutable");
    moved=moved.move("local:offline:p1","rose");
    check(!moved.inFolder("local:offline:p1","blue")&&moved.inFolder("local:offline:p1","rose"),"move between folders");
    moved=moved.move("VLremote","blue").move("local:offline:recap:2026","rose");
    check(moved.inFolder("VLremote","blue")&&moved.inFolder("local:offline:recap:2026","rose"),"remote and recaps supported as IDs");
    LibraryOrganizationState archived=moved.archive("local:offline:p1");
    check(!archived.root("local:offline:p1")&&!archived.inFolder("local:offline:p1","rose")&&archived.getArchived().contains("local:offline:p1"),"archive hides from root and folder");
    check(archived.restore("local:offline:p1").inFolder("local:offline:p1","rose"),"restore former folder");
    check(archived.move("local:offline:p1",null).root("local:offline:p1"),"move to root restores");
    check(archived.move("local:offline:p1","missing")==archived,"invalid destination is harmless");
    LibraryOrganizationState deleted=archived.removeFolder("rose");
    check(deleted.root("local:offline:recap:2026"),"folder delete preserves playlist at root");
    check(deleted.getArchived().contains("local:offline:p1"),"deleting folder preserves archive");
    check(deleted.restore("local:offline:p1").root("local:offline:p1"),"restore after folder deletion");
    check(deleted.forgetPlaylist("local:offline:p1").getArchived().isEmpty(),"deletion cleans only organization metadata");
    LibraryOrganizationState renamed=archived.putFolder(new PlaylistFolder("rose","Favorites","amber"));
    check(renamed.getFolders().get(1).getTitle().equals("Favorites")&&renamed.getFolders().get(1).getColor().equals("amber"),"rename/recolor");
    FolderColors.Companion colors=FolderColors.Companion;
    check(colors.getSolids().size()==16 && colors.getGradients().size()==16,"32 presets");
    for(FolderColors palette: colors.getSolids()) check(colors.parse(palette.token()).equals(palette),"solid round trip");
    for(FolderColors palette: colors.getGradients()) check(colors.parse(palette.token()).equals(palette),"gradient round trip");
    for(String legacy: colors.getLegacy().keySet()) check(colors.normalized(legacy).equals(legacy),"legacy key preserved");
    for(String direction: colors.getDirections()) check(colors.parse("gradient:00AAFF:FF11CC:"+direction).getDirection().equals(direction),"direction saved");
    check(colors.normalized("solid:ff99aa").equals("solid:FF99AA"),"canonical RGB");
    check(colors.normalized("gradient:foo:000000:diagonal").equals("blue"),"invalid fallback");
    check(colors.normalized("../../bad").equals("blue"),"path-like tokens rejected");
    check(colors.parseHex("#00aabb")==0x00AABB && colors.parseHex("FFFFFF")==0xFFFFFF,"hex input");
    check(colors.parseHex("1234567")==null && colors.parseHex("123")==null,"invalid hex");
    LibraryOrganizationState colored=archived.putFolder(new PlaylistFolder("rose","Favorites","gradient:11aa22:BBCCDD:vertical"));
    check(colored.getFolders().get(1).getColor().equals("gradient:11AA22:BBCCDD:vertical"),"custom gradient persisted");
    check(colored.getPlacements().equals(archived.getPlacements()) && colored.getArchived().equals(archived.getArchived()),"color change preserves membership");
    check(Json.Default.decodeFromString(LibraryOrganizationState.Companion.serializer(),Json.Default.encodeToString(LibraryOrganizationState.Companion.serializer(),colored)).equals(colored),"custom serialization");
    check(archived.visiblePins(List.of("local:offline:p1","VLremote","local:offline:recap:2026","missing","VLremote"), Set.of("local:offline:p1","VLremote","local:offline:recap:2026")).equals(List.of("VLremote","local:offline:recap:2026")),"pinned top includes folders but excludes archived, missing or duplicates");
    check(archived.restore("local:offline:p1").visiblePins(List.of("local:offline:p1"),Set.of("local:offline:p1")).size()==1,"restored pin available");
    check(archived.visiblePins(List.of(),Set.of("VLremote")).isEmpty(),"no empty shelf");
    LibraryOrganizationState ordered=archived.moveFolder("rose",-1);
    check(ordered.getFolders().get(0).getId().equals("rose"),"manual ordering");
    check(ordered.moveFolder("rose",1).getFolders().equals(archived.getFolders()),"move down restores order");
    check(ordered.moveFolder("rose",-1)==ordered && ordered.moveFolder("unknown",1)==ordered,"invalid move harmless");
    check(ordered.getArchived().equals(archived.getArchived()) && ordered.getPlacements().equals(archived.getPlacements()),"folder ordering preserves contents");
    check(ordered.visiblePins(List.of("wavefold:folder:rose","VLremote"),Set.of("wavefold:folder:rose","VLremote")).equals(List.of("wavefold:folder:rose","VLremote")),"pinned folder and playlist");
    for(boolean active: new boolean[]{false,true})
      for(boolean lightweight: new boolean[]{false,true})
        for(boolean reduced: new boolean[]{false,true})
          for(boolean lowCost: new boolean[]{false,true})
            for(boolean progressive: new boolean[]{false,true})
              for(boolean compact: new boolean[]{false,true}) {
                var glass=new app.wavefold.player.ui.components.GlassChromePolicy(active,lightweight,reduced,lowCost,progressive,compact);
                boolean capture=active&&!lightweight&&!reduced;
                check(glass.getCapturePage()==capture && glass.getStaticChrome()==(lowCost&&!capture) &&
                    glass.getProgressiveEdge()==(capture&&progressive) && glass.getFoldOnScroll()==compact &&
                    glass.getUseAdaptiveBar()==(active||compact),"glass policy across device and option combinations");
              }
    LibraryOrganizationState triple=s.putFolder(new PlaylistFolder("third","Jazz","lilac"));
    List<String> pinnedFolder=List.of("wavefold:folder:rose");
    check(triple.visibleFolders(pinnedFolder).stream().map(PlaylistFolder::getId).toList().equals(List.of("blue","third")),"pinned folder hidden only from folder shelf");
    check(triple.visibleFolders(List.of()).equals(triple.getFolders()),"unpin restores original slot");
    LibraryOrganizationState swapped=triple.moveVisibleFolder("third",-1,pinnedFolder);
    check(swapped.getFolders().stream().map(PlaylistFolder::getId).toList().equals(List.of("third","rose","blue")),"manual reorder skips hidden pin and preserves its original position");
    check(triple.moveVisibleFolder("rose",1,pinnedFolder)==triple,"pinned folder cannot be reordered in hidden shelf");
    List<String> pinTrack=List.of("local:offline:p1","local:offline:recap:2026","local:offline:mix:repeat");
    check(!moved.visibleInFolder("local:offline:p1","rose",pinTrack),"pinned playlist hidden from its folder");
    check(moved.visibleInFolder("local:offline:p1","rose",List.of()),"unpin restores folder placement");
    check(!moved.visibleAtRoot("local:offline:mix:repeat",pinTrack),"pinned mix hidden from normal shelf");
    check(moved.visibleAtRoot("local:offline:mix:repeat",List.of()),"unpin restores mix");
    check(!moved.visibleInFolder("local:offline:recap:2026","rose",pinTrack),"pinned recap hidden in folder");
    check(moved.visibleInFolder("local:offline:recap:2026","rose",List.of()),"recap returns to original folder");
    check(!archived.visibleInFolder("local:offline:p1","rose",List.of()),"archive remains hidden when unpinned");
    check(!archived.visiblePins(pinTrack, Set.of("local:offline:p1")).contains("local:offline:p1"),"archive never shown in pins");
    List<String> shelf = List.of("a","b","c","d");
    var dragged = original.reorderCards("playlists", shelf, shelf, "a","d");
    check(dragged.orderedCards("playlists",shelf).equals(List.of("b","c","d","a")),"drag right inserts rather than swapping");
    dragged = dragged.reorderCards("playlists",List.of("b","d","a"),shelf,"a","b");
    check(dragged.orderedCards("playlists",shelf).equals(List.of("a","c","b","d")),"hidden pin stays in same slot during drag");
    check(dragged.orderedCards("playlists",List.of("b","d","a","new")).equals(List.of("a","b","d","new")),"new card appended without duplicate");
    check(dragged.orderedCards("mixes",shelf).equals(shelf),"independent section order");
    check(dragged.reorderCards("playlists",shelf,shelf,"missing","a")==dragged,"invalid source ignored");
    check(dragged.reorderCards("playlists",shelf,shelf,"a","a")==dragged,"same target ignored");
    check(dragged.reorderCards("playlists",List.of("a","a","b"),shelf,"a","b")==dragged,"duplicate input ignored");
    check(dragged.getPlacements().isEmpty() && dragged.getArchived().isEmpty(),"drag never mutates membership or archives");
    check(Json.Default.decodeFromString(LibraryOrganizationState.Companion.serializer(),Json.Default.encodeToString(LibraryOrganizationState.Companion.serializer(),dragged)).equals(dragged),"manual order persists");
    // Every source and destination slot in rows/lists of up to 12 cards.
    // The preview shift must be the exact insertion that will be committed.
    for(int count=2;count<=12;count++) for(int from=0;from<count;from++) for(int to=0;to<count;to++) {
      List<Integer> expected=new ArrayList<>(); for(int i=0;i<count;i++) expected.add(i);
      expected.add(to,expected.remove(from));
      for(int index=0;index<count;index++) {
        int slot=app.wavefold.player.ui.screens.LibraryDragSlots.INSTANCE.destination(index,from,to);
        check(slot==expected.indexOf(index),"animated insertion matches final committed slot");
      }
    }
    var dragSlots=app.wavefold.player.ui.screens.LibraryDragSlots.INSTANCE;
    // A 10% hysteresis band is symmetric for either direction. Slow jitter
    // cannot keep changing the destination; a decisive crossing does.
    for(float span:new float[]{28,56,100,184,350,800}) {
      for(float axisSign:new float[]{-1,1}) {
        check(!dragSlots.shouldSwitch(span*0.53f,span*0.47f,span),"target stays in jitter band");
        check(dragSlots.shouldSwitch(span*0.58f,span*0.42f,span),"decisive crossing");
        check(!dragSlots.shouldSwitch(span*0.42f,span*0.58f,span),"no early reversal");
        check(dragSlots.shouldSwitch(span,0,span),"exact target always selected");
        float lo=-span,hi=span;
        float at=dragSlots.advance(0,axisSign*10*span,lo,hi);
        check(at==axisSign*span,"edge clamps");
        float reversed=dragSlots.advance(at,-axisSign*span/4,lo,hi);
        check(Math.abs(reversed-axisSign*span*.75f)<0.001f,"edge reverses immediately without dead zone");
      }
    }
    String roundtrip=Json.Default.encodeToString(LibraryOrganizationState.Companion.serializer(),renamed);
    check(Json.Default.decodeFromString(LibraryOrganizationState.Companion.serializer(),roundtrip).equals(renamed),"persistent serialization");
    System.out.println(n+" folder/archive checks passed");
  }
}
