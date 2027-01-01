from pathlib import Path
import tempfile, subprocess
s=Path('app/src/io/github/aura/tvlauncher/MainActivity.java').read_text()
for action in ['ADDED','CHANGED','REMOVED','REPLACED']:
    assert 'changes.addAction(Intent.ACTION_PACKAGE_'+action+')' in s
assert 'unregisterReceiver(packageChanges);' in s and 'changes.addDataScheme("package")' in s
assert 'resumed = false;' in s and 'resumed = true;' in s
callbacks=s[s.index('    private boolean resumed;'):s.index('    private void loadApps()')]
body=s[s.index('        appsDirty = false;'):s.index('        handler.removeCallbacks(refreshApps);',s.index('        appsDirty = false;'))+len('        handler.removeCallbacks(refreshApps);')]
src="""import java.util.*;
class RefreshCheck {
 static class Context {}
 static class Intent {
  static final String ACTION_PACKAGE_REMOVED="remove",EXTRA_REPLACING="replace";
  String pkg,action;boolean replacing;
  Intent(String p,String a,boolean b){pkg=p;action=a;replacing=b;}
  Intent getData(){return this;} String getSchemeSpecificPart(){return pkg;}
  String getAction(){return action;} boolean getBooleanExtra(String k,boolean d){return replacing;}
 }
 abstract class BroadcastReceiver {abstract void onReceive(Context c,Intent i);}
 static class Handler {
  List<Runnable> pending=new ArrayList<>();
  void removeCallbacks(Runnable r){pending.remove(r);}
  void postDelayed(Runnable r,long d){pending.add(r);}
  void fire(){pending.remove(0).run();}
 }
 final Handler handler=new Handler();
 boolean settingsVisible; int count;
 void scheduleAutoRotate(){}
 String getPackageName(){return "self";}
 void reloadApps(){count++;"""+body+"""}
"""+callbacks+"""
 void send(String pkg,String type,boolean replacing){packageChanges.onReceive(null,new Intent(pkg,type,replacing));}
 void test(){
  resumed=true;send("self","changed",false);send("pkg","remove",true);
  assert !appsDirty&&handler.pending.isEmpty();
  send("pkg","add",true);send("pkg","replace",true);send("pkg","changed",false);
  assert handler.pending.size()==1;handler.fire();assert count==1&&!appsDirty;
  resumed=false;send("pkg","remove",false);assert appsDirty&&handler.pending.isEmpty();
  refreshApps.run();assert count==1;resumed=true;refreshApps.run();assert count==2;
  send("pkg","add",false);settingsVisible=true;handler.fire();assert count==2&&appsDirty;
  settingsVisible=false;refreshApps.run();assert count==3&&!appsDirty;
  refreshApps.run();assert count==3;
  System.out.println("PASS broadcast coalescing, replacement, self, background, editor and resume");
 }
 public static void main(String[] args){new RefreshCheck().test();}
}"""
with tempfile.TemporaryDirectory() as d:
    Path(d,'RefreshCheck.java').write_text(src)
    subprocess.run(['javac','RefreshCheck.java'],cwd=d,check=True)
    subprocess.run(['java','-ea','RefreshCheck'],cwd=d,check=True)
