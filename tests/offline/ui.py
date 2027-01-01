from pathlib import Path
import subprocess, tempfile
root=Path("app/src/io/github/aura/tvlauncher")
s=(root/"MainActivity.java").read_text()
def method(sig):
    start=s.index(sig)
    return s[start:s.index('\n    }',start)+6]
picker=(root/"DockPicker.java").read_text()
assert picker.index('row.setId(View.generateViewId())') < picker.index('b.setNextFocusDownId(firstRow.getId())')
assert 'onBackPressed();' in method('public boolean dispatchKeyEvent')
assert 'launchEntry(gridEntry())' in method('public boolean dispatchKeyEvent')
for m in ['protected void onPause','protected void onNewIntent']:
    assert 'hideSettings();' in method(m)
src="""package io.github.aura.tvlauncher;
import java.util.*;
class IconArt {}
public class UiCheck {
 static final int MODE_GRID=1;
 int recentIndex=-1; int selectedDock,selectedGrid,lastGrid,mode,pageStart=-1;
 boolean settingsVisible=true,allAppsLoaded,autoRotateActive;
 static class FrameLayout {
  static final int FOCUS_BEFORE_DESCENDANTS=0;
  void setDescendantFocusability(int x){} void setImportantForAccessibility(int x){}
  boolean focused;void requestFocus(){focused=true;} int removed;
  void removeView(FrameLayout v){if(v==null)throw new AssertionError();removed++;}
  void wake(){} void playBack(){} void playSwitch(){} int index;
  List<AppTile> items=new ArrayList<>();void setApps(List<AppTile> l){items=new ArrayList<>(l);}
  void setSelected(int x,boolean a){index=x;}
  String text;void setText(String t){text=t;}
  void highlightRecent(int index){}
  void setRecents(Object l){} void removeCallbacks(Object r){}
 }
 static class View{static final int IMPORTANT_FOR_ACCESSIBILITY_AUTO=0;}
 FrameLayout dockPickerOverlay=new FrameLayout(), settingsOverlay=new FrameLayout(),
 dockEditView=new FrameLayout(),rootView=new FrameLayout(),aurora=new FrameLayout(),gridSubView=new FrameLayout(),
 sfx=new FrameLayout(),dockView=new FrameLayout(),allAppsView=new FrameLayout(),handler=new FrameLayout();
 Object settingsEdit,settingsStatus,soundToggleView,autoRotateToggleView,bootIntroToggleView,autoRotateTick;
 Runnable refreshApps=()->{};void scheduleAutoRotate(){} List<AppTile> recent=new ArrayList<>(); List<AppTile> buildRecents(){return recent;}
 void updateVisibleTiles(){}
 static class AppEntry {String pkg;AppEntry(String p){pkg=p;}}
 List<AppTile> dockItems=new ArrayList<>(),allApps=new ArrayList<>();
 String[] next;String preview;
 AppEntry details(AppTile t){return new AppEntry(t.pkg);}
 void showPreview(AppEntry e,boolean grid,boolean animate){preview=e.pkg;}
 void loadApps(){for(String pkg:next){AppTile t=new AppTile(pkg,null,false);dockItems.add(t);allApps.add(t);}
  dockItems.add(new AppTile("virtual",null,true));allAppsLoaded=!allApps.isEmpty();
  selectedGrid=selectedDock=lastGrid=0;pageStart=-1;}
 void exitToHome(boolean a){mode=0;applyHomeSelection(a);}
 void applyHomeSelection(boolean a){preview=currentHomeEntry().pkg;}
 void aligned(){
  assert mode==1 && selectedGrid==lastGrid;
  assert allAppsView.items.size()<=12 && allAppsView.index==selectedGrid%12;
  assert allAppsView.items.get(allAppsView.index).pkg.equals(preview);
  assert allApps.get(selectedGrid).pkg.equals(preview);
 }
""" + '\n'.join(method(n) for n in ['private void hideSettings','private void dismissDockPicker','public void onBackPressed','private void reloadApps','private AppEntry currentHomeEntry','private int indexOfPackage','private void applyGridSelection','private void selectGrid','private void moveGrid','private AppEntry gridEntry'])+method('private void enterAllApps').split('allAppsView.animate()')[0]+"""}
 public static void main(String[] args){
  UiCheck u=new UiCheck();
  u.onBackPressed();assert u.dockPickerOverlay==null&&u.settingsVisible&&u.dockEditView.focused;
  u.onBackPressed();assert u.rootView.removed==2&&!u.settingsVisible;
  u=new UiCheck();u.hideSettings();u.hideSettings();assert u.rootView.removed==2&&u.dockPickerOverlay==null;
  u.next=new String[29];for(int i=0;i<29;i++)u.next[i]="p"+i;u.loadApps();
  u.selectedDock=12;u.enterAllApps();u.aligned();assert u.pageStart==12 && u.preview.equals("p12");
  u.moveGrid(0,-1);u.aligned();assert u.pageStart==0&&u.selectedGrid==8;
  u.moveGrid(0,1);u.aligned();assert u.selectedGrid==12;
  u.selectGrid(23);u.moveGrid(0,1);u.aligned();assert u.selectedGrid==27;
  u.moveGrid(0,1);u.aligned();assert u.selectedGrid==28;
  u.exitToHome(false);u.selectedDock=29;u.enterAllApps();u.aligned();assert u.selectedGrid==28;
  u.next=new String[]{"p28","p5","p4"};u.reloadApps();u.aligned();assert u.preview.equals("p28")&&u.selectedDock==3;
  u.next=new String[]{"p4","p5"};u.reloadApps();u.aligned();assert u.preview.equals("p4");
  u.selectGrid(0);u.moveGrid(0,-1);assert u.recentIndex==-1;
  u.recent.add(u.allApps.get(1));u.recent.add(u.allApps.get(0));
  u.moveGrid(0,-1);assert u.preview.equals("p5") && u.gridEntry().pkg.equals("p5");
  u.moveGrid(1,0);assert u.preview.equals("p4") && u.recentIndex==1;
  u.moveGrid(1,0);assert u.recentIndex==1;
  u.moveGrid(0,1);assert u.recentIndex==-1;u.aligned();
  u.moveGrid(0,-1);
  u.next=new String[0];u.reloadApps();assert u.mode==0&&u.preview.equals("virtual");
  System.out.println("PASS back, long Dock to page 2, grid bounds, focus/preview/launch, reordering, removal, empty");
 }
}"""
with tempfile.TemporaryDirectory() as d:
    Path(d,'UiCheck.java').write_text(src)
    for n in ['AppTile','AppPages']:
        Path(d,n+'.java').write_text((root/(n+'.java')).read_text())
    subprocess.run(['javac','-d','.', 'UiCheck.java','AppTile.java','AppPages.java'],cwd=d,check=True)
    subprocess.run(['java','-ea','io.github.aura.tvlauncher.UiCheck'],cwd=d,check=True)
