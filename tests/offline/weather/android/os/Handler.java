package android.os;
import java.util.concurrent.*;
public class Handler {
 public static BlockingQueue<Runnable> q=new LinkedBlockingQueue<>();
 public Handler(Looper l){}
 public boolean post(Runnable r){return q.offer(r);}
 public static Runnable next() throws Exception {
  Runnable r=q.poll(4,TimeUnit.SECONDS);
  if(r==null)throw new AssertionError("missing callback");
  return r;
 }
}
