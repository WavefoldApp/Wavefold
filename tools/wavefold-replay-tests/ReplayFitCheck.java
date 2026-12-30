import app.wavefold.player.ui.replay.ReplayImageAspect;
class ReplayFitCheck {
  public static void main(String... args) {
    int cases = 0;
    for (ReplayImageAspect a : ReplayImageAspect.values()) {
      for (int w : new int[]{320, 405, 720, 1080, 1920, 2160}) {
        for (int h : new int[]{320, 720, 1080, 1350, 1920, 3840}) {
          float[] r = a.fit(w,h);
          if (r[0] < -0.01 || r[1] < -0.01 || r[2] > a.getWidth()+0.01 || r[3] > a.getHeight()+0.01)
            throw new AssertionError("cropped "+a+" "+w+" x "+h);
          if(Math.abs((r[2]-r[0])/(r[3]-r[1])-((float)w/h))>0.001)
            throw new AssertionError("stretched "+a);
          if(Math.abs(r[0]+r[2]-a.getWidth())>0.01 || Math.abs(r[1]+r[3]-a.getHeight())>0.01)
            throw new AssertionError("not centered "+a);
          cases++;
        }
      }
    }
    System.out.println("PASS: "+cases+" actual compiled Kotlin aspect fit cases; no crop, stretch or off-center placement.");
  }
}
