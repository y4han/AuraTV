package io.github.aura.tvlauncher;
import java.util.*;
import android.os.Handler;
import android.view.View;
import android.content.Context;
class IconArt {
 String pkg;
 static IconArt create(Context c,String app){IconArt art=new IconArt();art.pkg=app;return art;}
}
class AppEntry {
 static class Launchable {String icon,name;}
 static Launchable resolve(Object pm,String pkg,String display){
  Launchable result=new Launchable();
  result.name=display==null?pkg+"-label":display;
  result.icon=pkg;
  return result;
 }
}
public class TileCheck {
 static void pages(){
  assert AppPages.move(0,0,1,0)==-1 && AppPages.turn(0,0,-1)==-1;
  for(int n=1;n<=256;n++){
   Set<Integer> seen=new HashSet<>();
   ArrayDeque<Integer> q=new ArrayDeque<>();
   q.add(0);seen.add(0);
   while(!q.isEmpty()){
    int i=q.removeFirst();
    assert AppPages.start(i)<=i && i<AppPages.start(i)+12;
    for(int step:new int[]{-1,1}){
     int page=AppPages.turn(i,n,step);
     assert page>=0 && page<n;
     if(page!=i)assert AppPages.start(page)==AppPages.start(i)+step*12;
     for(int next:new int[]{AppPages.move(i,n,step,0),AppPages.move(i,n,0,step)}){
      assert next>=0&&next<n;
      if(seen.add(next))q.add(next);
     }
    }
    for(int slots=1;slots<=Math.min(n,40);slots++){
     int start=AppPages.dockStart(i,n,slots);
     assert start>=0&&start<=i&&i<start+slots&&start+slots<=n;
    }
   }
   assert seen.size()==n;
  }
  System.out.println("PASS 0..256 apps, all reachable using D-pad alone, page keys, Dock windows up to 40 slots");
 }
 public static void main(String[] args)throws Exception{
  pages();
  View dock=new View(),grid=new View();
  TileLoader loader=new TileLoader(new Context(),dock,grid);
  try {
   AppTile old=new AppTile("old",null,false), now=new AppTile("current","preset",false);
   loader.show(Arrays.asList(old,old));
   Runnable stale=Handler.next();
   loader.show(Arrays.asList(now));
   Handler.next().run();stale.run();
   assert now.name.equals("preset") && now.iconArt.pkg.equals("current") && old.iconArt==null && dock.calls==1;
   List<AppTile> tiles=new ArrayList<>();
   for(int i=0;i<96;i++)tiles.add(new AppTile("item"+i,null,false));
   for(int i=0;i<96;i+=12){
    loader.show(tiles.subList(i,i+12));
    for(int k=0;k<12;k++)Handler.next().run();
    int loaded=0;
    for(AppTile t:tiles)if(t.iconArt!=null){assert t.name.equals(t.pkg+"-label");loaded++;}
    assert loaded==12&&now.iconArt==null;
   }
   loader.show(Arrays.asList(old));
   Runnable paused=Handler.next();loader.pause();paused.run();
   assert old.iconArt==null;
   loader.show(Arrays.asList(old));Handler.next().run();
   assert old.iconArt!=null;
   loader.pause();loader.trimHidden();assert old.iconArt==null;
   loader.show(Arrays.asList(old));Handler.next().run();
   assert old.iconArt!=null;
   System.out.println("PASS pause stale tile, resume same window, memory trim, reload");
   loader.show(Arrays.asList(now));
   Runnable late=Handler.next();loader.shutdown();late.run();
   assert now.iconArt==null;
   assert old.iconArt==null;
   System.out.println("PASS stale posts discarded, overlapping tile deduplication, old pages released and shutdown safe");
  }finally{loader.shutdown();}
 }
}
