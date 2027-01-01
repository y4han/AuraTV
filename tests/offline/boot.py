"""Compile the actual boot policy against a deterministic clock and boot counter."""
from pathlib import Path
import subprocess, tempfile
src = Path("app/src/io/github/aura/tvlauncher")
policy = (src / "BootPolicy.java").read_text()
policy = policy.replace("import android.os.SystemClock;", "").replace("import android.provider.Settings;", "")
code = """
class SystemClock {static long now; static long elapsedRealtime(){return now;}}
class Settings {static class Global {
 static int count=1;
 static int getInt(Object resolver,String key,int d){return count;}
}}
class BootCheck {
 public static void main(String[] args) {
  Context c = new Context();
  assert BootPolicy.enabled(c);
  switch(args[0]) {
   case "limit":
    assert BootPolicy.claim(c); assert !BootPolicy.claim(c);
    SystemClock.now=1500; assert BootPolicy.claim(c);
    SystemClock.now=3000; assert BootPolicy.claim(c);
    SystemClock.now=5000; assert !BootPolicy.claim(c); break;
   case "off":
    BootPolicy.setEnabled(c,false);
    assert !BootPolicy.enabled(c) && !BootPolicy.claim(c);
    BootPolicy.setEnabled(c,true); assert !BootPolicy.claim(c); break;
   case "stored":
    c.prefs.edit().putBoolean("auto_start",false).apply();
    assert !BootPolicy.claim(c); break;
   case "finish":
    Settings.Global.count=-1; BootPolicy.finish(c); assert !BootPolicy.claim(c); break;
   case "restart":
    c.prefs.edit().putInt("finished_boot",1).apply(); assert !BootPolicy.claim(c); break;
   case "new":
    c.prefs.edit().putInt("finished_boot",0).apply(); assert BootPolicy.claim(c); break;
   case "late": SystemClock.now=90000; assert !BootPolicy.claim(c); break;
   default: throw new AssertionError();
  }
 }
}
"""
with tempfile.TemporaryDirectory() as d:
    folder = Path(d)
    (folder/"BootPolicy.java").write_text(policy + code)
    stubs = Path("tests/offline/weather/android/content")
    (folder/"Context.java").write_text((stubs/"Context.java").read_text().replace(
        "public class Context {", "public class Context {public Object getContentResolver(){return this;}"))
    subprocess.run(["javac","-d",d, folder/"BootPolicy.java",folder/"Context.java",stubs/"SharedPreferences.java"],check=True)
    for case in ("limit","off","stored","finish","restart","new","late"):
        subprocess.run(["java","-ea","-cp",d,"io.github.aura.tvlauncher.BootCheck",case],check=True)
print("PASS boot defaults, opt-out, duplicate signals, attempts, timeout, restart and next boot")
