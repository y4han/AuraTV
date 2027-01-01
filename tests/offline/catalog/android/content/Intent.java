package android.content;
public class Intent {
 public static final String ACTION_MAIN="main",CATEGORY_LEANBACK_LAUNCHER="tv",CATEGORY_LAUNCHER="ordinary";
 public String category, action;
 public Intent(String a){action=a;}
 public Intent addCategory(String c){category=c;return this;}
}
