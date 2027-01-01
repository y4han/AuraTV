from pathlib import Path
import subprocess,tempfile
src=Path('app/src/io/github/aura/tvlauncher')
base=Path(__file__).resolve().parent
service=(src/'AuraBootAccessibilityService.java').read_text()
def method(sig):
 i=service.index(sig)
 return service[i:service.index('\n    }',i)+6]
events='\n'.join(method(sig) for sig in ['public void onAccessibilityEvent','private boolean trackWindow','public boolean onKeyEvent'])
sfx=(src/'Sfx.java').read_text()
sfx='\n'.join(line for line in sfx.splitlines() if not line.startswith(('package ','import ')))
test="""import android.content.*;
import java.util.*;
class Log {static void i(String tag,String s){}}
class R {static class raw {static final int sfx_hs_focus=1,sfx_hs_select=2,sfx_hs_dismiss=3;}}
class AudioAttributes {
 static final int USAGE_ASSISTANCE_SONIFICATION=1,CONTENT_TYPE_SONIFICATION=1;
 static class Builder{Builder setUsage(int x){return this;} Builder setContentType(int x){return this;}
 AudioAttributes build(){return new AudioAttributes();}}
}
class SoundPool {
 static int played,stops;
 static class Builder {Builder setMaxStreams(int m){return this;} Builder setAudioAttributes(AudioAttributes a){return this;} SoundPool build(){return new SoundPool();}}
 int load(Context c,int id,int p){return id;}void stop(int s){stops++;}void release(){}
 int play(int id,float l,float r,int p,int loop,float rate){return ++played;}
}
class SystemClock {static long time=100000;static long elapsedRealtime(){return time;}}
class AccessibilityEvent {
 static final int TYPE_WINDOW_STATE_CHANGED=1,TYPE_VIEW_CLICKED=2,TYPE_VIEW_FOCUSED=3,TYPE_VIEW_SELECTED=4;
 String name;int type;
 AccessibilityEvent(String s,int t){name=s;type=t;}
 String getPackageName(){return "app";}String getClassName(){return name;}int getEventType(){return type;}
}
class KeyEvent {
 static final int ACTION_DOWN=0,KEYCODE_BACK=1,KEYCODE_DPAD_UP=2,KEYCODE_DPAD_DOWN=3,KEYCODE_DPAD_LEFT=4,KEYCODE_DPAD_RIGHT=5,KEYCODE_MENU=6,KEYCODE_DPAD_CENTER=7,KEYCODE_ENTER=8,KEYCODE_NUMPAD_ENTER=9;
 int getAction(){return 0;}int getRepeatCount(){return 0;}int getKeyCode(){return KEYCODE_BACK;}
}
"""+sfx+"""
class SoundCheck {
 final String TAG="test"; Sfx sfx;String ownPkg="self",foregroundPkg="";boolean done;
 final long BOOT_WINDOW_MS=90000; long lastSound,keyEventUntil,quietUntil;
 ArrayList<String> windowStack=new ArrayList<>();
 int handoffs;void stopHandoff(){handoffs++;}
"""+events+"""
 void test(){
  Context context=new Context();
  Sfx home=new Sfx(context);sfx=new Sfx(context);
  assert home.isEnabled()&&sfx.isEnabled();
  home.playSwitch();sfx.playConfirm();assert SoundPool.played==2;
  home.setEnabled(false);
  assert !sfx.isEnabled()&&!home.isEnabled()&&SoundPool.stops==2;
  SystemClock.time=4000;
  onAccessibilityEvent(new AccessibilityEvent("a",2));assert handoffs==1;
  assert !onKeyEvent(new KeyEvent());sfx.playBack();assert SoundPool.played==2;
  sfx.release();sfx=new Sfx(context);assert !sfx.isEnabled();
  SystemClock.time=100000;
  home.setEnabled(true);assert sfx.isEnabled();
  onAccessibilityEvent(new AccessibilityEvent("a",1));onAccessibilityEvent(new AccessibilityEvent("b",1));
  SystemClock.time+=400;
  assert !onKeyEvent(new KeyEvent());SystemClock.time+=30;
  onAccessibilityEvent(new AccessibilityEvent("a",1));assert SoundPool.played==3;
  onAccessibilityEvent(new AccessibilityEvent("b",1));SystemClock.time+=500;
  onAccessibilityEvent(new AccessibilityEvent("a",1));assert !onKeyEvent(new KeyEvent())&&SoundPool.played==4;
  sfx.release();home.release();assert context.prefs.listeners.isEmpty();
  System.out.println("PASS shared mute, stop, reconnect, handoff cancellation, both back-event orders, key pass-through and listener release");
 }
 public static void main(String[] args){new SoundCheck().test();}
}"""
with tempfile.TemporaryDirectory() as d:
 Path(d,'SoundCheck.java').write_text(test)
 subprocess.run(['javac','-encoding','UTF-8','-d',d,'SoundCheck.java',*map(str,(base/'weather/android/content').glob('*.java'))],cwd=d,check=True)
 subprocess.run(['java','-ea','SoundCheck'],cwd=d,check=True)
