package io.github.aura.tvlauncher;
import java.util.*;
import android.content.SharedPreferences;
public class OrderCheck {
 public static void main(String[] args) {
  SharedPreferences p=new SharedPreferences();
  List<String> defaults=Arrays.asList("x","y");
  List<String> rows=Arrays.asList("b","a","c");
  assert DockPreferences.read(p,defaults).equals(defaults)&&p.data.isEmpty();
  p.edit().putStringSet("dock_pkgs",new LinkedHashSet<>(rows)).apply();
  assert DockPreferences.read(p,defaults).equals(rows);
  assert p.getString("dock_order_v1","").equals("b,a,c");
  p.edit().putStringSet("dock_pkgs",new LinkedHashSet<>(Arrays.asList("c","b","a"))).apply();
  assert DockPreferences.read(p,defaults).equals(rows);
  DockPreferences.save(p,rows,new LinkedHashSet<>(Arrays.asList("c","b")));
  assert DockPreferences.read(p,defaults).equals(Arrays.asList("b","c"));
  assert p.getStringSet("dock_pkgs",null).equals(new HashSet<>(Arrays.asList("c","b")));
  p.edit().putStringSet("dock_pkgs",new HashSet<>(Arrays.asList("c","d"))).apply();
  assert DockPreferences.read(p,defaults).equals(Arrays.asList("c","d"));
  DockPreferences.save(p,rows,Collections.emptySet());
  assert DockPreferences.read(p,defaults).isEmpty();
  DockPreferences.reset(p);
  assert p.data.isEmpty()&&DockPreferences.read(p,defaults).equals(defaults);
  System.out.println("PASS Dock defaults, legacy snapshot, reordered sets, panel order, downgraded membership, empty selection and reset");
 }
}
