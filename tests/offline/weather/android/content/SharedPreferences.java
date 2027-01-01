package android.content;
import java.util.*;
public class SharedPreferences {
 public interface OnSharedPreferenceChangeListener {void onSharedPreferenceChanged(SharedPreferences p,String key);}
 public final Set<OnSharedPreferenceChangeListener> listeners=new HashSet<>();
 public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){listeners.add(l);}
 public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){listeners.remove(l);}
 public boolean getBoolean(String key,boolean d){return (boolean)data.getOrDefault(key,d);}
 public final Map<String,Object> data = new HashMap<>();
 public boolean contains(String key){return data.containsKey(key);}
 @SuppressWarnings("unchecked")
 public Set<String> getStringSet(String k,Set<String> d){return (Set<String>)data.getOrDefault(k,d);}
 public String getString(String key,String d){return (String)data.getOrDefault(key,d);}
 public long getLong(String key,long d){return (long)data.getOrDefault(key,d);}
 public int getInt(String key,int d){return (int)data.getOrDefault(key,d);}
 public float getFloat(String key,float d){return (float)data.getOrDefault(key,d);}
 public Editor edit(){return new Editor();}
 public class Editor {
   final Map<String,Object> changes = new HashMap<>();
   public Editor putBoolean(String k,boolean v){changes.put(k,v);return this;}
   public Editor putStringSet(String k,Set<String> v){changes.put(k,v);return this;}
   public Editor putString(String key,String value){changes.put(key,value);return this;}
   public Editor putLong(String key,long value){changes.put(key,value);return this;}
   public Editor putInt(String key,int value){changes.put(key,value);return this;}
   public Editor putFloat(String key,float value){changes.put(key,value);return this;}
   public Editor remove(String key){changes.put(key,null);return this;}
   public void apply(){
    if(!Thread.currentThread().getName().equals("main")) throw new AssertionError("worker wrote to preferences");
    for(String key:changes.keySet()){
     Object v=changes.get(key);if(v==null)data.remove(key);else data.put(key,v);
     for(OnSharedPreferenceChangeListener l:listeners)l.onSharedPreferenceChanged(SharedPreferences.this,key);
    }
   }
 }
}
