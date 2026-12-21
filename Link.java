package cn.afterair.desk;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.database.Cursor;
public class Link extends ContentProvider {
 static volatile IBinder service;
 static final Binder owner=new Binder();
 static boolean alive(){IBinder b=service;return b!=null&&b.isBinderAlive();}
 public Bundle call(String method,String arg,Bundle in){
   if(Binder.getCallingUid()!=2000||!"attach".equals(method)||in==null)throw new SecurityException();
   IBinder b=in.getBinder("service");if(b==null||alive())return null;
   try{b.linkToDeath(()->{if(service==b){service=null;new Handler(Looper.getMainLooper()).post(()->{
     Bar bar=Bar.running;if(bar!=null&&bar.bridge==b){bar.bridge=null;bar.stopLive();if(!bar.small)bar.show();}
   });}},0);}catch(Exception e){return null;}
   service=b;
   new Handler(Looper.getMainLooper()).post(()->{Bar bar=Bar.running;if(bar!=null&&!bar.bound){bar.bridge=b;if(!bar.small)bar.show();}});
   Bundle out=new Bundle();out.putBinder("owner",owner);return out;
 }
 public boolean onCreate(){return true;}
 public String getType(Uri u){return null;}
 public Uri insert(Uri u,ContentValues v){return null;}
 public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
 public int delete(Uri u,String s,String[] a){return 0;}
 public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 public static void main(String[] args)throws Exception{
   if(android.os.Process.myUid()!=2000)throw new SecurityException();
   Looper.prepareMainLooper();
   Tasks tasks=new Tasks();
   Context ctx=tasks.live.shell();
   Bundle in=new Bundle();in.putBinder("service",tasks);
   String authority="cn.afterair.desk.local";
   Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
   Class<?> api=Class.forName("android.app.IActivityManager");
   Binder token=new Binder();
   Object holder=api.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class,String.class)
     .invoke(am,authority,0,token,"AfterairDesk");
   if(holder==null)return;
   Bundle out;
   try{
     Object provider=holder.getClass().getField("provider").get(holder);
     Class<?> iface=Class.forName("android.content.IContentProvider");
     if(Build.VERSION.SDK_INT>=31){
       AttributionSource source=new AttributionSource.Builder(2000).setPackageName("com.android.shell").build();
       out=(Bundle)iface.getMethod("call",AttributionSource.class,String.class,String.class,String.class,Bundle.class)
         .invoke(provider,source,authority,"attach",null,in);
     }else{
       out=(Bundle)iface.getMethod("call",String.class,String.class,String.class,String.class,String.class,Bundle.class)
         .invoke(provider,"com.android.shell",null,authority,"attach",null,in);
     }
   }finally{api.getMethod("removeContentProviderExternal",String.class,IBinder.class).invoke(am,authority,token);}
   if(out==null)return;
   IBinder owner=out.getBinder("owner");
   owner.linkToDeath(()->{tasks.live.release();System.exit(0);},0);
   Looper.loop();
 }
}
