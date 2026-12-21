package cn.afterair.desk;
import android.os.*;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.app.ActivityManager.RecentTaskInfo;
import java.util.*;
import java.lang.reflect.*;
public class Tasks extends Binder {
 final Live live=new Live();
 static Object service()throws Exception{return Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);}
 static Object call(String name,Object...args)throws Exception{
 Class<?> api=Class.forName("android.app.IActivityTaskManager");
 for(Method m:api.getMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length)return m.invoke(service(),args);
 throw new NoSuchMethodException(name);}
 static int task(String pkg)throws Exception{
 try{for(Object obj:(List<?>)call("getTasks",100,false,false,-1)){
 android.app.ActivityManager.RunningTaskInfo t=(android.app.ActivityManager.RunningTaskInfo)obj;
 if(t.baseActivity!=null&&pkg.equals(t.baseActivity.getPackageName())&&t.id>=0)return t.id;
 }}catch(Exception ignored){}
 return -1;}
 static LinkedHashMap<Integer,String> recent(){
 LinkedHashMap<Integer,String> map=new LinkedHashMap<>();
 try{Object slice=call("getRecentTasks",50,0,0);
 List<?> items=slice instanceof List?(List<?>)slice:(List<?>)slice.getClass().getMethod("getList").invoke(slice);
 for(Object o:items){RecentTaskInfo t=(RecentTaskInfo)o;
 android.content.ComponentName c=t.baseActivity!=null?t.baseActivity:t.baseIntent==null?null:t.baseIntent.getComponent();
 if(c!=null&&t.persistentId>=0)map.put(t.persistentId,c.getPackageName());}
 }catch(Throwable ignored){}
 try{for(Object o:(List<?>)call("getTasks",50,false,false,-1)){
 android.app.ActivityManager.RunningTaskInfo t=(android.app.ActivityManager.RunningTaskInfo)o;
 if(t.baseActivity!=null&&t.id>=0)map.putIfAbsent(t.id,t.baseActivity.getPackageName());
 }}catch(Throwable ignored){}
 return map;
 }
 public boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
 if(code==41){out.writeString(Monitor.sample(in.readInt()));return true;}
 if(code>=30&&code<=46){try{live.handle(code,in,out);}catch(Throwable e){android.util.Log.e("DeskLive","op "+code,e);while(e.getCause()!=null)e=e.getCause();if(out!=null){out.writeInt(0);out.writeString(e.getClass().getSimpleName()+" "+String.valueOf(e.getMessage()));}}return true;}
 if(code==16777115){live.release();System.exit(0);return true;}
 if(code==4){LinkedHashMap<Integer,String> map=recent();out.writeInt(map.size());for(Map.Entry<Integer,String> e:map.entrySet()){out.writeInt(e.getKey());out.writeString(e.getValue());}return true;}
 return super.onTransact(code,in,out,flags);
 }
}
