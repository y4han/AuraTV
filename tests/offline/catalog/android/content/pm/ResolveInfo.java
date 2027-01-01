package android.content.pm;
public class ResolveInfo {
 public static class Info {public String packageName;public boolean exported;}
 public Info activityInfo;
 public ResolveInfo(String name,boolean exp){activityInfo=new Info();activityInfo.packageName=name;activityInfo.exported=exp;}
}
