import java.util.*;
import app.wavefold.player.ui.replay.*;
public final class PosterLayoutCheck {
  static int n;
  static void check(boolean ok,String msg){n++;if(!ok)throw new AssertionError(msg);}
  public static void main(String[] args){
    for(int[] size:new int[][]{{1080,1920},{1080,1350},{1080,1080},{1920,1080}}){
      for(int count=1;count<=4;count++){
        List<PosterPanel> panels=AdaptivePosterLayout.INSTANCE.plan(size[0],size[1],count);
        check(panels.size()==count,"panel count");
        for(PosterPanel p:panels) {
          check(p.getLeft()>0&&p.getRight()<size[0],"horizontal safe area");
          check(p.getTop()>0&&p.getBottom()<size[1],"vertical safe area");
          check(p.getRight()-p.getLeft()>300,"readable panel width");
          check(p.getBottom()-p.getTop()>270,"readable panel height");
          float shortSide=Math.min(size[0],size[1]);
          float pad=shortSide*.022f, start=p.getTop()+pad+shortSide*.06f;
          for(int entries:new int[]{1,2,3,5,7,12}) {
            float rowHeight=(p.getBottom()-pad-start)/entries;
            for(int row=0;row<entries;row++) {
              float y=start+row*rowHeight;
              for(boolean hasArt:new boolean[]{false,true}) for(boolean hasSub:new boolean[]{false,true}) {
                float art=hasArt?Math.min(rowHeight*.84f,Math.min((p.getRight()-p.getLeft()-2*pad)*(entries==1?.27f:.16f),shortSide*.20f)):0;
                float title=rowHeight*.45f, sub=hasSub?rowHeight*.26f:0, gap=Math.min(shortSide*.006f,rowHeight*.06f);
                PosterRowPlacement r=AdaptivePosterLayout.INSTANCE.placeRow(y,rowHeight,art,title,sub,gap);
                check(Math.abs(r.getArtTop()+art/2-y-rowHeight/2)<.01,"art centered");
                check(Math.abs((r.getTitleTop()+r.getTextBottom())/2-y-rowHeight/2)<.01,"text stack centered with artwork");
                check(r.getTitleTop()>=y-.01&&r.getTextBottom()<=y+rowHeight+.01,"text fits row");
                check(r.getArtTop()>=y-.01&&r.getArtTop()+art<=y+rowHeight+.01,"image fits row");
                check(r.getSubtitleTop()>=r.getTitleTop()+title-.01,"subtitle cannot overlap title");
              }
            }
          }
          for(PosterPanel q:panels) if(q!=p)
            check(p.getRight()<=q.getLeft()+.1||q.getRight()<=p.getLeft()+.1||p.getBottom()<=q.getTop()+.1||q.getBottom()<=p.getTop()+.1,"no overlaps");
        }
      }
    }
    List<PosterPanel> wide=AdaptivePosterLayout.INSTANCE.plan(1920,1080,2);
    check(wide.get(1).getLeft()>wide.get(0).getRight()-1,"side by side");
    System.out.println(n+" aspect-specific poster geometry checks passed");
  }
}
