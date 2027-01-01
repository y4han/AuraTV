from pathlib import Path
import subprocess,tempfile
s=Path('app/src/io/github/aura/tvlauncher/MainActivity.java').read_text()
def method(sig):
    i=s.index(sig)
    return s[i:s.index('\n    }',i)+6]
actions=s[s.index('    private final Runnable clockTick'):s.index('    /** Idle rotation:')]
test="""import java.util.*;
class BootPolicy {static void finish(Object c) {}}
class Base {
 void onResume(){} void onPause(){} void onStop(){}
 void onTrimMemory(int l){} void onLowMemory(){}
}
class Lifecycle extends Base {
 static final int TRIM_MEMORY_UI_HIDDEN=20,TRIM_MEMORY_RUNNING_LOW=10;
 static final int MODE_HOME=0,MODE_GRID=1,AUTO_ROTATE_MS=15000,WEATHER_INTERVAL_MS=1800000;
 boolean resumed,launching,introActive,autoRotateEnabled=true,autoRotateActive,settingsVisible;
 int mode=0,weatherCalls,ticks,moves;
 List<Object> dockItems=new ArrayList<>();
 static class Timers {
  List<Runnable> tasks=new ArrayList<>();
  void removeCallbacks(Runnable r){tasks.removeIf(t->t==r);}
  void postDelayed(Runnable r,long d){tasks.add(r);}
 }
 static class Fake {
  int size=4;boolean enabled=true;boolean trimmed=false;
  void trimToSize(int n){size=Math.min(size,n);}void evictAll(){size=0;}
  void trimHidden(){trimmed=true;}void pause(){} void resume(){} void pauseAutomaticRefresh(){}
  boolean isEnabled(){return enabled;}
 }
 Fake weatherRepo=new Fake(),tileLoader=new Fake(),previews=new Fake(),aurora=new Fake();
 Timers handler=new Timers();
 Runnable refreshApps=()->{};
 void autoAdvance(){moves++;}void updateClock(){ticks++;}
 void refreshWeather(boolean f){if(weatherRepo.enabled)weatherCalls++;}
 void exitToHome(boolean a){mode=0;}void hideSettings(){settingsVisible=false;scheduleAutoRotate();}
 void cancelBootIntro(){introActive=false;}void updateVisibleTiles(){}
"""+actions+'\n'.join(method(x) for x in ['private boolean canRotate','private void scheduleAutoRotate','private void stopAutoRotateAndReschedule','private void scheduleWeather','protected void onResume','protected void onPause','protected void onStop','public void onTrimMemory','public void onLowMemory'])+"""
 void runTest(){
  dockItems.add("all");onResume();assert handler.tasks.size()==2;
  dockItems.add("first");scheduleAutoRotate();assert handler.tasks.size()==2;
  dockItems.add("second");scheduleAutoRotate();scheduleAutoRotate();assert handler.tasks.size()==3;
  for(int i=0;i<100;i++){
   settingsVisible=true;onPause();assert handler.tasks.isEmpty();
   int n=ticks,w=weatherCalls;
   clockTick.run();autoRotateTick.run();weatherTick.run();
   assert handler.tasks.isEmpty()&&ticks==n&&weatherCalls==w&&moves==0;
   onResume();assert handler.tasks.size()==3;
  }
  mode=MODE_GRID;assert !canRotate();mode=MODE_HOME;
  introActive=true;assert !canRotate();introActive=false;
  weatherRepo.enabled=false;scheduleWeather();assert handler.tasks.size()==2;
  onTrimMemory(10);assert previews.size==0&&!tileLoader.trimmed;
  previews.size=4;onPause();onStop();assert previews.size==1;
  onTrimMemory(20);assert previews.size==1&&!tileLoader.trimmed;
  onTrimMemory(40);assert previews.size==0&&tileLoader.trimmed;
  onResume();assert handler.tasks.size()==2;
  System.out.println("PASS 100 pause/resume cycles, empty and single Dock, timer deduplication, disabled weather and cache trimming");
 }
 public static void main(String[] args){new Lifecycle().runTest();}
}"""
with tempfile.TemporaryDirectory() as d:
    Path(d,"Lifecycle.java").write_text(test)
    subprocess.run(["javac","Lifecycle.java"],cwd=d,check=True)
    subprocess.run(["java","-ea","Lifecycle"],cwd=d,check=True)
