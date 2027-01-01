package io.github.aura.tvlauncher;
import android.content.*;
import android.os.Handler;
import java.net.*;
import java.io.*;
import java.util.concurrent.*;
public class WeatherCheck {
 static CountDownLatch started=new CountDownLatch(1), release=new CountDownLatch(1);
 static volatile boolean failWeather,failIp;
 static int ip, forecast, callbacks;
 static volatile int connections;
 static volatile boolean blockSearch;
 static CountDownLatch searching=new CountDownLatch(1), disconnected=new CountDownLatch(1);
 static volatile boolean badProtocol;
 static long latestSearch; static int searches;
 static WeatherRepository.WeatherData last;
 static String status;
 static WeatherRepository.Callback cb=(data,s)->{last=data;status=s;callbacks++;};
 static WeatherRepository.Callback reject=(d,s)->{throw new AssertionError("stale callback");};
 static class Reply extends HttpURLConnection {
  Reply(URL url){super(url);}
  public void connect(){}
  public void disconnect(){if(blockSearch&&url.getHost().contains("nominatim"))disconnected.countDown();}
  public boolean usingProxy(){return false;}
  public int getResponseCode()throws IOException{
   String host=url.getHost();
   connections++;
   if(!url.getProtocol().equals("https") || getInstanceFollowRedirects()
       || !java.util.Arrays.asList("ipwho.is","nominatim.openstreetmap.org","geocoding-api.open-meteo.com","api.open-meteo.com").contains(host))badProtocol=true;
   if(host.contains("nominatim")){
     long now=System.nanoTime();
     if(latestSearch!=0 && now-latestSearch<950_000_000L)badProtocol=true;
     if(!getRequestProperty("User-Agent").contains("github.com/y4han/AuraTV"))badProtocol=true;
     latestSearch=now;searches++;
   }
   if(host.contains("nominatim")&&blockSearch){
     searching.countDown();
     try{if(!disconnected.await(3,TimeUnit.SECONDS))throw new IOException();}catch(InterruptedException e){throw new IOException(e);}
     return 503;
   }
   if(host.equals("ipwho.is")){
    ip++;started.countDown();
    try{if(!release.await(4,TimeUnit.SECONDS))throw new IOException();}catch(InterruptedException e){throw new IOException(e);}
   }
   if(host.equals("api.open-meteo.com")){forecast++;if(failWeather)return 503;}
   if(failIp && (host.equals("ipwho.is")||host.equals("ip-api.com")))return 503;
   return 200;
  }
  public InputStream getInputStream(){return new ByteArrayInputStream(url.toString().getBytes());}
 }
 static void drain() throws Exception { Handler.next().run(); }
 public static void main(String[] args)throws Exception {
  URL.setURLStreamHandlerFactory(proto->new URLStreamHandler(){
   protected URLConnection openConnection(URL url){return new Reply(url);}
  });
  Context ctx=new Context(); WeatherRepository repo=new WeatherRepository(ctx);
  try {
   repo.refreshIfNeeded(false,reject);
   assert started.await(4,TimeUnit.SECONDS);
   repo.setManualCity("Beta",reject);repo.setManualCity(" Alpha ",cb);
   repo.refreshIfNeeded(true,reject);release.countDown();drain();
   assert callbacks==1 && forecast==1 && repo.manualCity().equals("Alpha") && last.label.equals("Alpha");
   repo.setManualCity("Beta",reject);
   Runnable stale=Handler.next();
   int prior=searches;repo.setManualCity("Alpha",cb);
   stale.run();assert repo.manualCity().equals("Alpha");
   drain();assert searches==prior;assert callbacks==2 && repo.manualCity().equals("Alpha");
   repo.setManualCity("Missing",cb);drain();assert repo.manualCity().equals("Alpha")&&status.contains("未找到");
   System.out.println("PASS blocked refresh, rapid choices, pending post, missing city");
   if(args.length>0) cache(repo,ctx.prefs);
   privacy(repo,ctx);
   repo.refreshIfNeeded(true,reject);
   Runnable auto=Handler.next();
   repo.pauseAutomaticRefresh();auto.run();
   repo.setManualCity("Beta",cb);
   Runnable manual=Handler.next();
   repo.pauseAutomaticRefresh();manual.run();
   assert last.label.equals("Beta")&&repo.manualCity().equals("Beta");
   System.out.println("PASS background cancels automatic refresh but commits explicit city");
   repo.setManualCity("Alpha",reject);
   Runnable pending=Handler.next();repo.shutdown();pending.run();
   assert Handler.q.isEmpty();
   System.out.println("PASS destroyed repository ignores pending result");
  } finally {repo.shutdown();}
 }
 static void privacy(WeatherRepository repo, Context ctx)throws Exception {
   String label=repo.cached().label;
   int startIp=ip;
   repo.setManualCity("Beta",reject);
   Runnable late=Handler.next();
   repo.disable();late.run();
   assert !repo.isEnabled()&&repo.cached()==null&&repo.manualCity().equals("Alpha");
   assert ctx.prefs.getString("weather_label","").equals(label);
   int n=connections;
   WeatherRepository restarted=new WeatherRepository(ctx);
   try{
     assert !restarted.isEnabled()&&restarted.cached()==null;
     restarted.refreshIfNeeded(true,reject);restarted.refreshIfNeeded(false,reject);
     assert connections==n&&Handler.q.isEmpty();
   }finally{restarted.shutdown();}
   repo.setManualCity("Missing",cb);drain();
   assert !repo.isEnabled()&&last==null;
   repo.setManualCity("Beta",cb);drain();
   assert repo.isEnabled()&&repo.manualCity().equals("Beta")&&ip==startIp;
   ctx.prefs.edit().remove("loc_lat").apply();
   repo.refreshIfNeeded(true,cb);drain();
   assert ip==startIp&&last.label.equals("Beta");
   blockSearch=true;repo.setManualCity("Alpha",reject);
   assert searching.await(2,TimeUnit.SECONDS);
   int whenOff=connections;
   repo.disable();
   assert disconnected.await(2,TimeUnit.SECONDS);
   blockSearch=false;
   repo.refreshIfNeeded(true,reject);
   repo.setManualCity("",cb);drain();
   assert connections==whenOff+2&&repo.isEnabled()&&repo.manualCity().isEmpty();
   assert ip==startIp+1&&!badProtocol;
   System.out.println("PASS HTTPS only, opt-out, retained cache, restart, late callback, no manual IP lookup, active disconnect, no fallback after disable, re-enable");
 }
 static void cache(WeatherRepository repo,SharedPreferences prefs)throws Exception {
   assert last.label.equals("Alpha") && last.temperatureC==11;
   long oldTime=last.updatedAt;
   // Upgrade a consistent legacy snapshot. Change location while the forecast is down.
   prefs.edit().remove("weather_label").apply();
   assert repo.cached().label.equals("Alpha");
   failWeather=true;
   repo.setManualCity("Beta",cb);drain();
   assert repo.manualCity().equals("Beta") && prefs.getString("loc_label","").equals("Beta");
   assert repo.cached().label.equals("Alpha") && repo.cached().temperatureC==11;
   assert last.label.equals("Alpha") && last.updatedAt==oldTime && status.contains("保留");
   long betaTime=prefs.getLong("loc_updated",0);
   int before=forecast;
   failWeather=false;
   repo.refreshIfNeeded(false,cb);drain();
   assert forecast==before+1 && last.label.equals("Beta") && last.temperatureC==25;
   assert prefs.getLong("loc_updated",0)==betaTime;
   repo.refreshIfNeeded(false,cb);assert forecast==before+1;
   System.out.println("PASS valid legacy snapshot, failed switch and early retry, warm cache");
   int ipBefore=ip;
   failIp=true;repo.setManualCity("",cb);drain();
   assert repo.manualCity().isEmpty() && !prefs.contains("loc_lat") && last.label.equals("Beta");
   failIp=false;repo.refreshIfNeeded(false,cb);drain();
   assert last.label.equals("Auto") && ip==ipBefore+2;
   long t=System.currentTimeMillis()-23*3600_000L;
   prefs.edit().putLong("loc_updated",t).putLong("weather_updated",System.currentTimeMillis()-1800_100).apply();
   repo.refreshIfNeeded(false,cb);drain();
   assert ip==ipBefore+2 && prefs.getLong("loc_updated",0)==t;
   t-=3600_100;
   prefs.edit().putLong("loc_updated",t).apply();
   failIp=true;repo.refreshIfNeeded(false,cb);drain();
   assert ip==ipBefore+3 && prefs.getLong("loc_updated",0)==t;
   failIp=false;repo.refreshIfNeeded(false,cb);drain();
   assert ip==ipBefore+4 && prefs.getLong("loc_updated",0)>t;
   System.out.println("PASS automatic reset failure, 30 min weather, 24 h location, expired IP retry");
   prefs.edit().remove("weather_label").putLong("loc_updated",last.updatedAt+1).apply();
   assert repo.cached()==null;
   failWeather=true;repo.setManualCity("Alpha",cb);drain();
   assert last==null && repo.cached()==null;
   failWeather=false;repo.refreshIfNeeded(false,cb);drain();
   assert last.label.equals("Alpha") && last.temperatureC==11;
   System.out.println("PASS ambiguous legacy cache withheld until successful update");
 }
}
