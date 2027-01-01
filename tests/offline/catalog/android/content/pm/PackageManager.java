package android.content.pm;
import android.content.Intent;
import java.util.*;
public class PackageManager {
 public Map<String,List<ResolveInfo>> byCategory=new HashMap<>();
 public List<ResolveInfo> queryIntentActivities(Intent i,int f){
   assert i.action.equals("main");return byCategory.getOrDefault(i.category,Collections.emptyList());
 }
 public Intent getLeanbackLaunchIntentForPackage(String pkg){return find("tv",pkg);}
 public Intent getLaunchIntentForPackage(String pkg){return find("ordinary",pkg);}
 Intent find(String c,String pkg){for(ResolveInfo r:byCategory.getOrDefault(c,Collections.emptyList())){
  if(r!=null&&r.activityInfo!=null&&r.activityInfo.exported&&pkg.equals(r.activityInfo.packageName))return new Intent(c);
 }return null;}
}
