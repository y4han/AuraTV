package android.os;
import java.util.concurrent.*;
public class Handler {
 public static BlockingQueue<Runnable> q=new LinkedBlockingQueue<>();
 public Handler(Looper l){}
 public boolean post(Runnable r){return q.offer(r);}
 public void removeCallbacksAndMessages(Object token){q.clear();}
 public static Runnable next() throws Exception {
  Runnable r=q.poll(3,TimeUnit.SECONDS);
  if(r==null) throw new AssertionError("callback missing");
  return r;
 }
}
