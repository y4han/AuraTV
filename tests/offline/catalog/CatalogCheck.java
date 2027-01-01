package io.github.aura.tvlauncher;
import android.content.pm.*;
import java.util.*;
public class CatalogCheck {
 static ResolveInfo app(String s){return new ResolveInfo(s,true);}
 public static void main(String[] args) {
  PackageManager pm=new PackageManager();
  assert AppCatalog.query(pm,"self").isEmpty();
  pm.byCategory.put("ordinary",Arrays.asList(app("self"),app("phone"),app("both"),app("phone"),app("com.android.settings"),app("com.dangbei.tvlauncher"),app("tool"),null,new ResolveInfo("private",false)));
  assert new ArrayList<>(AppCatalog.query(pm,"self")).equals(Arrays.asList("phone","both","tool"));
  pm.byCategory.put("tv",Arrays.asList(app("both"),app("tvonly"),app("both"),app("self"),app(null)));
  assert new ArrayList<>(AppCatalog.query(pm,"self")).equals(Arrays.asList("both","tvonly","phone","tool"));
  assert AppCatalog.launchIntent(pm,"both").action.equals("tv");
  assert AppCatalog.launchIntent(pm,"phone").action.equals("ordinary");
  assert AppCatalog.launchIntent(pm,"missing")==null;
  pm.byCategory.remove("ordinary");
  assert AppCatalog.query(pm,"self").size()==2;
  System.out.println("PASS mixed categories, TV-first launch, deduplication, exclusions, missing packages, empty catalog");
 }
}
