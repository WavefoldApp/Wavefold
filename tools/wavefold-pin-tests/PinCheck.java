import java.util.*;
import app.wavefold.player.data.model.*;
import app.wavefold.player.ui.screens.LibraryPinOrderingKt;
public final class PinCheck {
  static int n;
  static ShelfItem card(String id,String name) {return new ShelfItem(name,"",null,null,id,false);}
  static HomeShelf shelf(String title,ShelfItem...items){return new HomeShelf(title,List.of(items),"",null,null,ShelfLayout.CARDS);}
  static void check(boolean b,String msg) {n++;if(!b)throw new AssertionError(msg);}
  public static void main(String[] args){
    ShelfItem local=card("local:all","Música local"),liked=card("local:offline:liked","Curtidas"),own=card("local:offline:p1","Playlist A"),remote=card("VL1","Playlist B");
    HomeShelf main=shelf("Playlists",local,liked,own,remote);
    List<String> pins=List.of(own.getBrowseId(),remote.getBrowseId());
    check(LibraryPinOrderingKt.pinnedFirst(main,pins).getItems().equals(List.of(own,remote,local,liked)),"local and online pins");
    check(LibraryPinOrderingKt.pinnedFirst(main,List.of()).getItems().equals(main.getItems()),"unpin restores order");
    check(LibraryPinOrderingKt.pinnedFirst(main,List.of(liked.getBrowseId(),local.getBrowseId())).getItems().equals(List.of(liked,local,own,remote)),"built-ins");
    ShelfItem first=card("local:offline:recap:2027","Recap 2027"),second=card("local:offline:recap:2026","Recap 2026");
    HomeShelf recap=shelf("Recaps",first,second);
    check(LibraryPinOrderingKt.pinnedFirst(recap,List.of(second.getBrowseId(),own.getBrowseId())).getItems().equals(List.of(second,first)),"pin Recap stays in its shelf");
    ShelfItem loop=card("local:offline:mix:repeat","Em loop"), replay=card("local:offline:mix:replay","Replay");
    check(LibraryPinOrderingKt.pinnedFirst(shelf("Seus mixes",loop,replay),List.of(replay.getBrowseId())).getItems().equals(List.of(replay,loop)),"mix pin");
    check(LibraryPinOrderingKt.pinnedFirst(main,List.of("deleted")).getItems().equals(main.getItems()),"unavailable playlist ignored");
    System.out.println(n+" playlist pin ordering checks passed");
  }
}
