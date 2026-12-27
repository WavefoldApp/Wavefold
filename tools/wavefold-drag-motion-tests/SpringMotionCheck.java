import androidx.compose.animation.core.FloatSpringSpec;
public class SpringMotionCheck {
    static int n;
    static void check(boolean b,String label){n++;if(!b)throw new AssertionError(label);}
    public static void main(String[] args){
        double maxMillis=0;
        // Actual Compose spring implementation, matching both translation specs
        // and 30/60/90/120 Hz. Pixel distances cover phone rows, tiles and grids.
        for(float stiffness:new float[]{560f,650f}) {
          FloatSpringSpec spring=new FloatSpringSpec(1f,stiffness,0.5f);
          for(float d:new float[]{32,56,112,200,350,600,1000}) for(int sign:new int[]{-1,1}) {
            float end=d*sign;
            long duration=spring.getDurationNanos(0,end,0);
            maxMillis=Math.max(maxMillis,duration/1e6);
            check(duration>0 && duration<600_000_000L,"bounded settling duration");
            for(int hz:new int[]{30,60,90,120}){
              float before=0;
              for(long t=0;t<=duration;t+=1_000_000_000L/hz){
                float v=spring.getValueFromNanos(t,0,end,0);
                check(Float.isFinite(v),"finite position");
                check((v-before)*sign>=-0.001f,"no oscillation on stationary target");
                check(v*sign>=-0.001f&&v*sign<=d+0.001f,"no overshoot on stationary target");
                before=v;
              }
            }
            for(long t:new long[]{16_000_000L,34_000_000L,70_000_000L,130_000_000L}){
              float v=spring.getValueFromNanos(t,0,end,0),speed=spring.getVelocityFromNanos(t,0,end,0);
              float next=-end;
              check(Math.abs(spring.getValueFromNanos(0,v,next,speed)-v)<0.001f,"retarget position continuous");
              check(Math.abs(spring.getVelocityFromNanos(0,v,next,speed)-speed)<0.01f,"retarget velocity continuous");
              long settle=spring.getDurationNanos(v,next,speed);
              check(Math.abs(spring.getValueFromNanos(settle,v,next,speed)-next)<=1.0f,"retarget settles");
            }
          }
        }
        System.out.printf("PASS: %d Compose spring checks at 30/60/90/120 Hz; longest sampled rest-to-rest settlement %.0f ms%n",n,maxMillis);
    }
}
