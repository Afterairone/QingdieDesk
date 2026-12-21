package cn.afterair.desk;
import android.os.*;
import android.view.*;
import android.content.*;
import android.app.*;
import android.hardware.display.*;
import java.lang.reflect.*;
final class Live {
 VirtualDisplay vd;
 // Each parked VD stays attached to its original client texture.
 Surface front;
 String active="";
 long inputEpoch;
 long earliestTapUp;
 int width,height,density;
 float hz;
 boolean poolEnabled=true,phoneIme; int limit=3;
 static final class Parked {
   final VirtualDisplay display;

   final boolean trusted; boolean sleeping;
   Parked(VirtualDisplay display,boolean trusted){this.trusted=trusted;this.display=display;}
   void release(){display.release();}
 }
 final java.util.LinkedHashMap<String,Parked> parked=new java.util.LinkedHashMap<>();
 void clearParked(){
   for(Parked entry:parked.values())entry.release();
   parked.clear();
 }
 boolean pauseVideo;String splitVideo="";
 java.util.List<android.media.session.MediaController> players()throws Exception{
   Context ctx=shell();
   try{return ctx.getSystemService(android.media.session.MediaSessionManager.class).getActiveSessions(null);}
   catch(RuntimeException unavailable){
     IBinder token=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"media_session");
     Class<?> api=Class.forName("android.media.session.ISessionManager");
     Object service=Class.forName(api.getName()+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,token);
     Object result=api.getMethod("getSessions",ComponentName.class,int.class).invoke(service,null,android.os.Process.myUid()/100000);
     java.util.ArrayList<android.media.session.MediaController> list=new java.util.ArrayList<>();
     for(Object item:(java.util.List<?>)result)if(item instanceof android.media.session.MediaSession.Token)
         list.add(new android.media.session.MediaController(ctx,(android.media.session.MediaSession.Token)item));
     return list;
   }
 }
 void pausePlayer(){
   if(pauseVideo&&!active.isEmpty())pauseSessions(active,false);
 }
 void pauseSessions(String pkg,boolean retry){
   long identity=Binder.clearCallingIdentity();
   try{
     for(android.media.session.MediaController controller:players()){
       if(!pkg.equals(controller.getPackageName()))continue;
       try{
         android.media.session.PlaybackState state=controller.getPlaybackState();
         if(state!=null&&(state.getState()==android.media.session.PlaybackState.STATE_PAUSED||
             state.getState()==android.media.session.PlaybackState.STATE_STOPPED))continue;
         if(!retry)controller.getTransportControls().pause();
         else{
           long now=SystemClock.uptimeMillis();
           for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})
             controller.dispatchMediaButtonEvent(new KeyEvent(now,now,action,KeyEvent.KEYCODE_MEDIA_PAUSE,0));
         }
       }catch(RuntimeException e){android.util.Log.w("DeskMedia","session unavailable",e);}
     }
   }catch(Exception e){android.util.Log.w("DeskMedia","pause unavailable",e);}
   finally{Binder.restoreCallingIdentity(identity);}
 }
 // Finish the outgoing animation first. Never sleep a display that has been reused.
 void sleepVideo(String pkg,Parked previous){
   if(previous==null)return;
   new Handler(Looper.getMainLooper()).postDelayed(()->{
     synchronized(Live.this){
       if(parked.get(pkg)!=previous||pkg.equals(active))return;
       try{
         previous.display.setSurface(null);previous.sleeping=true;
         android.util.Log.i("DeskMedia","sleep display "+previous.display.getDisplay().getDisplayId());
       }catch(RuntimeException e){android.util.Log.w("DeskMedia","display unavailable",e);}
       pauseSessions(pkg,true);
     }
   },380);
 }
 void resetSession(){
   pausePlayer();pauseVideo=false;
   if(!splitVideo.isEmpty()){pauseSessions(splitVideo,false);splitVideo="";}
   clearParked();
   active="";
   if(front!=null){front.release();front=null;}
 }
 void replaceFront(Surface next){
   Surface old=front;front=next;
   if(old!=null)old.release();
 }
 void select(VirtualDisplay next){
   vd=next;display=next.getDisplay().getDisplayId();
 }
 boolean swapDisplay(String pkg){
   if(!poolEnabled||active.equals(pkg)||front==null||!front.isValid())return false;
   Parked target=parked.remove(pkg);
   if(target!=null&&!target.display.getDisplay().isValid()){target.release();target=null;}
   if(active.isEmpty()&&target==null)return false;
   VirtualDisplay previous=vd;
   boolean wasTrusted=trusted;
   try{
     if(target!=null){
       select(target.display);
       if(target.sleeping)target.display.setSurface(front);
       trusted=target.trusted;
     }else{
       if(parked.size()>=limit-1)parked.remove(parked.keySet().iterator().next()).release();
       vd=null;
       create(shell().getSystemService(DisplayManager.class),width,height,density,front,hz);
     }
     if(active.isEmpty())previous.release();
     else parked.put(active,new Parked(previous,wasTrusted));
     android.util.Log.i("DeskLive","display="+display+" warm="+(target!=null)+" parked="+parked.size());
     return target!=null;
   }catch(Exception failure){
     android.util.Log.w("DeskLive","single-display fallback",failure);
     if(vd!=null&&vd!=previous)vd.release();
     select(previous);trusted=wasTrusted;
     poolEnabled=false;
     clearParked();
     return false;
   }
 }
 int topTask(String pkg)throws Exception{
   for(Object obj:(java.util.List<?>)Tasks.call("getTasks",10,false,false,display)){
     ActivityManager.RunningTaskInfo t=(ActivityManager.RunningTaskInfo)obj;
     if(obj.getClass().getField("displayId").getInt(obj)!=display)continue;
     return t.baseActivity!=null&&pkg.equals(t.baseActivity.getPackageName())?t.id:-1;
   }
   return -1;
 }

 volatile IBinder reporter;
 boolean warned;
 void warnInput(){
   if(warned||reporter==null)return;
   warned=true;Parcel q=Parcel.obtain();
   try{reporter.transact(1,q,null,IBinder.FLAG_ONEWAY);}catch(Exception ignored){}finally{q.recycle();}
 }
 int display=-1;
 volatile Object observer;
 volatile Handler callbacks;
 final Runnable verifyFocus=()->checkOverview();
 void checkOverview(){
   IBinder peer=reporter;
   if(peer==null||observer==null)return;
   try{
     Object info=Tasks.call("getFocusedRootTaskInfo");
     if(info==null||info.getClass().getField("displayId").getInt(info)!=0)return;
     int type=(Integer)info.getClass().getMethod("getActivityType").invoke(info);
     if(type!=2&&type!=3)return;
     Parcel data=Parcel.obtain();
     try{peer.transact(2,data,null,IBinder.FLAG_ONEWAY);}finally{data.recycle();}
   }catch(Exception e){android.util.Log.w("DeskFocus","focus check",e);}
 }
 int transaction(Class<?> iface,String name){
   try{
     Field f=Class.forName(iface.getName()+"$Stub").getDeclaredField("TRANSACTION_"+name);
     f.setAccessible(true);return f.getInt(null);
   }catch(Exception ignored){return -1;}
 }
 synchronized void orientation(int task,int value){
   if(reporter==null||task<0||vd==null)return;
   try{
     for(Object item:(java.util.List<?>)Tasks.call("getTasks",40,false,false,-1)){
       ActivityManager.RunningTaskInfo t=(ActivityManager.RunningTaskInfo)item;
       if(t.id!=task)continue;
       int id=item.getClass().getField("displayId").getInt(item);
       String pkg=id==display?active:null;
       if(pkg==null)for(String key:parked.keySet())if(parked.get(key).display.getDisplay().getDisplayId()==id)pkg=key;
       if(pkg==null||pkg.isEmpty())return;
       Parcel q=Parcel.obtain();
       try{q.writeString(pkg);q.writeInt(value);reporter.transact(4,q,null,IBinder.FLAG_ONEWAY);}
       finally{q.recycle();}
       return;
     }
   }catch(Exception e){android.util.Log.w("DeskRotate","orientation unavailable",e);}
 }
 void watch(){
   try{
     callbacks=new Handler(Looper.getMainLooper());
     Class<?> iface=Class.forName("android.app.ITaskStackListener");
     int activityChange=transaction(iface,"onActivityRequestedOrientationChanged");
     int taskChange=transaction(iface,"onTaskRequestedOrientationChanged");
     Binder listener=new Binder(){
       protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
         if(code==INTERFACE_TRANSACTION)return super.onTransact(code,data,reply,flags);
         if(code>=FIRST_CALL_TRANSACTION&&code<=LAST_CALL_TRANSACTION){
           Handler h=callbacks;
           if(h!=null&&(code==activityChange||code==taskChange)){
             try{
               data.enforceInterface(iface.getName());
               int task=data.readInt(),value=data.readInt();
               h.post(()->orientation(task,value));
             }catch(RuntimeException ignored){}
           }
           if(h!=null&&!h.hasCallbacks(verifyFocus))h.postDelayed(verifyFocus,65);
           return true;
         }
         return false;
       }
     };
     observer=Proxy.newProxyInstance(iface.getClassLoader(),new Class[]{iface},(o,m,a)->m.getName().equals("asBinder")?listener:null);
     Tasks.call("registerTaskStackListener",observer);
   }catch(Throwable t){observer=null;android.util.Log.w("DeskFocus","register",t);}
 }
 void unwatch(){
   if(observer!=null)try{Tasks.call("unregisterTaskStackListener",observer);}catch(Exception ignored){}
   observer=null;
   if(callbacks!=null)callbacks.removeCallbacks(verifyFocus);
   callbacks=null;
 }
 synchronized void release(){
   unwatch();resetSession();
   if(vd!=null){
     try{java.util.List<?> tasks=(java.util.List<?>)Tasks.call("getTasks",50,false,false,display);
     for(int index=tasks.size()-1;index>=0;index--){
       Object item=tasks.get(index);
       ActivityManager.RunningTaskInfo t=(ActivityManager.RunningTaskInfo)item;
       int d=t.getClass().getField("displayId").getInt(t);
       if(d==display&&display>0)try{Tasks.call("moveRootTaskToDisplay",t.id,0);}catch(Exception ignored){}
     }}catch(Exception ignored){}
     vd.release();vd=null;
   }display=-1;
 }
 Context shell()throws Exception{
   Class<?> type=Class.forName("android.app.ActivityThread");
   Object thread=type.getMethod("currentActivityThread").invoke(null);
   if(thread==null)thread=type.getMethod("systemMain").invoke(null);
   Context sys=(Context)type.getMethod("getSystemContext").invoke(thread);
   return sys.createPackageContext("com.android.shell",0);
 }
 Object input;
 Method target,inject;
 void route(InputEvent e)throws Exception{route(e,display);}
 void route(InputEvent e,int destination)throws Exception{
   if(input==null){
     Class<?> k;
     try{k=Class.forName("android.hardware.input.InputManagerGlobal");}
     catch(ClassNotFoundException old){k=Class.forName("android.hardware.input.InputManager");}
     target=InputEvent.class.getMethod("setDisplayId",int.class);
     inject=k.getMethod("injectInputEvent",InputEvent.class,int.class);
     input=k.getMethod("getInstance").invoke(null);
   }
   target.invoke(e,destination);
   if(!Boolean.TRUE.equals(inject.invoke(input,e,0)))warnInput();
 }
 boolean trusted;
 void create(DisplayManager dm,int w,int h,int dpi,Surface s,float rate){
   trusted=false;
   for(int flags:new int[]{1|8|1024|64,1|8|1024,1|8|64,1|8}){
     try{
       if(Build.VERSION.SDK_INT>=34){
         VirtualDisplayConfig.Builder builder=new VirtualDisplayConfig.Builder("轻叠",w,h,dpi);
         builder.setSurface(s).setFlags(flags).setRequestedRefreshRate(rate);
         vd=dm.createVirtualDisplay(builder.build());
       }else vd=dm.createVirtualDisplay("轻叠",w,h,dpi,s,flags);
       if(vd!=null){trusted=(flags&1024)!=0;break;}
     }catch(RuntimeException ignored){}
   }
   if(vd==null)vd=dm.createVirtualDisplay("轻叠",w,h,dpi,s,9);
   if(vd==null)throw new IllegalStateException("display");
   display=vd.getDisplay().getDisplayId();
   android.util.Log.i("DeskRate","requested="+rate+" mode="+vd.getDisplay().getRefreshRate()+" trusted="+trusted);
 }
 // Trust and IME policy belong to a display, not to the last app that was opened.
 boolean warnedIme;
 void configureKeyboard(){
   boolean local=false;
   try{
     Object wm=Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null);
     Class<?> api=Class.forName("android.view.IWindowManager");
     if(trusted)api.getMethod("setDisplayImePolicy",int.class,int.class).invoke(wm,display,phoneIme?1:0);
     local=((Integer)api.getMethod("getDisplayImePolicy",int.class).invoke(wm,display))==0;
   }catch(Exception ex){android.util.Log.w("DeskRate","IME policy unavailable",ex);}
   android.util.Log.i("DeskRate","display="+display+" localIme="+local);
   if(phoneIme||local||warnedIme||reporter==null)return;
   warnedIme=true;
   Parcel notice=Parcel.obtain();
   try{reporter.transact(3,notice,null,IBinder.FLAG_ONEWAY);}catch(Exception ignored){}finally{notice.recycle();}
 }
 void focus(int id){
   if(Build.VERSION.SDK_INT>=37&&"Xiaomi".equalsIgnoreCase(Build.MANUFACTURER)){
     try{
       for(Object t:(java.util.List<?>)Tasks.call("getTasks",20,false,false,display)){
         ActivityManager.RunningTaskInfo info=(ActivityManager.RunningTaskInfo)t;
         if(info.id!=id||t.getClass().getField("displayId").getInt(t)!=display)continue;
         Object token=t.getClass().getField("token").get(t);
         Class<?> type=Class.forName("android.window.WindowContainerTransaction");
         Object tx=type.getConstructor().newInstance();
         type.getMethod("setFocusable",Class.forName("android.window.WindowContainerToken"),boolean.class).invoke(tx,token,true);
         Class<?> org=Class.forName("android.window.WindowOrganizer");
         org.getMethod("applyTransaction",type).invoke(org.getConstructor().newInstance(),tx);
         break;
       }
     }catch(Exception ignored){}
   }
   try{Tasks.call("setFocusedTask",id);}catch(Exception no){try{Tasks.call("focusTopTask",display);}catch(Exception ignored){}}
 }
 synchronized void handle(int code,Parcel in,Parcel out)throws Exception{
   if(code==38){
     reporter=null;unwatch();resetSession();
     VirtualDisplay current=vd;vd=null;display=-1;
     if(current!=null)current.release();
     return;
   }
   if(code==37){
     // Check again after the launcher animation. Never bring a task to the front.
     Object current=Tasks.call("getFocusedRootTaskInfo");
     boolean outside=false;
     if(current!=null&&current.getClass().getField("displayId").getInt(current)==0){
       int type=(Integer)current.getClass().getMethod("getActivityType").invoke(current);
       outside=type==2||type==3;
     }
     if(out!=null)out.writeInt(outside?1:0);
     return;
   }
   if(code==33){reporter=null;release();return;}
   if(code==30){
     Surface s=Surface.CREATOR.createFromParcel(in);
     int w=in.readInt(),h=in.readInt(),dpi=in.readInt();reporter=in.readStrongBinder();warned=false;
     try{
       release();
       DisplayManager dm=shell().getSystemService(DisplayManager.class);
       warnedIme=false;trusted=false;poolEnabled=true;width=w;height=h;density=dpi;hz=in.readFloat();
       create(dm,w,h,dpi,s,hz);front=s;s=null;if(Build.VERSION.SDK_INT>=29)watch();
     }finally{if(s!=null)s.release();}
   }
   if(display<=0||vd==null||!vd.getDisplay().isValid())throw new IllegalStateException("inactive");
   if(code>=43&&code<=46){
     String pkg=in.readString();
     Parked entry=parked.get(pkg);
     VirtualDisplay dst=pkg.equals(active)?vd:entry==null?null:entry.display;
     if(dst==null)throw new IllegalStateException("window gone");
     int id=dst.getDisplay().getDisplayId();
     if(code==43){
       int w=in.readInt(),h=in.readInt(),dpi=in.readInt();
       if(w<1||h<1||dpi<1)throw new IllegalArgumentException();
       Surface surface=in.readInt()==0?null:Surface.CREATOR.createFromParcel(in);
       try{
         dst.resize(w,h,dpi);
         if(surface!=null){
           dst.setSurface(surface);
           if(dst==vd){replaceFront(surface);surface=null;}
         }
         if(dst==vd){width=w;height=h;density=dpi;}
       }finally{if(surface!=null)surface.release();}
     }else if(code==44){
       MotionEvent e=MotionEvent.CREATOR.createFromParcel(in);
       try{e.setSource(InputDevice.SOURCE_TOUCHSCREEN);route(e,id);}finally{e.recycle();}
     }else if(code==45){
       long now=SystemClock.uptimeMillis();
       for(int action:new int[]{0,1})route(new KeyEvent(now,now,action,KeyEvent.KEYCODE_BACK,0),id);
     }else if(entry!=null){splitVideo="";pauseSessions(pkg,false);sleepVideo(pkg,entry);}
     if(out!=null)out.writeInt(1);
     return;
   }
   if(code==42){
     String pkg=in.readString();
     Parked target=parked.get(pkg);
     if(target!=null){
       int id=target.display.getDisplay().getDisplayId();
       for(Object item:(java.util.List<?>)Tasks.call("getTasks",50,false,false,id)){
         ActivityManager.RunningTaskInfo task=(ActivityManager.RunningTaskInfo)item;
         if(task.baseActivity!=null&&pkg.equals(task.baseActivity.getPackageName())&&item.getClass().getField("displayId").getInt(item)==id)
           Tasks.call("removeTask",task.id);
       }
       parked.remove(pkg).release();
     }
   }
   if(code==40){
     String removed=in.readString();
     if(removed.equals(active)){pausePlayer();active="";}
     Parked old=parked.remove(removed);
     if(old!=null)old.release();
   }
   if(code==39){
     String pkg=in.readString();
     boolean switchingSurface=in.readInt()!=0;
     Surface fresh=Surface.CREATOR.createFromParcel(in);
     try{
       if(!fresh.isValid())throw new IllegalStateException("surface");
       for(Object item:(java.util.List<?>)Tasks.call("getTasks",10,false,false,display)){
         ActivityManager.RunningTaskInfo t=(ActivityManager.RunningTaskInfo)item;
         if(t.getClass().getField("displayId").getInt(t)!=display)continue;
         if(t.baseActivity==null||!pkg.equals(t.baseActivity.getPackageName()))break;
         vd.setSurface(null);
         try{Thread.sleep(switchingSurface?48:160);}finally{vd.setSurface(fresh);}
         focus(t.id);
         android.util.Log.i("DeskFrame","rebound display "+display);
         break;
       }
     }finally{fresh.release();}
   }
   if(code==36){
     String pkg=in.readString();
     for(Object o:(java.util.List<?>)Tasks.call("getTasks",50,false,false,display)){
       ActivityManager.RunningTaskInfo t=(ActivityManager.RunningTaskInfo)o;
       if(t.baseActivity!=null&&pkg.equals(t.baseActivity.getPackageName())&&t.getClass().getField("displayId").getInt(t)==display){
         if(!Boolean.TRUE.equals(Tasks.call("removeTask",t.id)))throw new IllegalStateException("系统拒绝关闭");
         active="";
         break;
       }
     }
   }
   if(code==35){
     long now=SystemClock.uptimeMillis();
     for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}){
       KeyEvent event=new KeyEvent(now,SystemClock.uptimeMillis(),action,KeyEvent.KEYCODE_BACK,0,0,
          KeyCharacterMap.VIRTUAL_KEYBOARD,0,KeyEvent.FLAG_FROM_SYSTEM,InputDevice.SOURCE_KEYBOARD);
       route(event);
     }
   }
   if(code==34){
     Surface next=Surface.CREATOR.createFromParcel(in);
     try{
       int w=in.readInt(),h=in.readInt(),dpi=in.readInt();
       
       vd.resize(w,h,dpi);width=w;height=h;density=dpi;
       vd.setSurface(next);replaceFront(next);next=null;
     }finally{if(next!=null)next.release();}
   }
   if(code==31){
     String pkg=in.readString();
     String entry=in.readString();
     inputEpoch=in.readLong();earliestTapUp=0;
     boolean fresh=in.readInt()!=0;
     boolean split=in.readInt()!=0;
     splitVideo=split&&pauseVideo?active:"";
     String outgoing=!split&&pauseVideo&&!pkg.equals(active)?active:"";
     if(!outgoing.isEmpty())pausePlayer();
     pauseVideo=in.readInt()!=0;
     int w=in.readInt(),h=in.readInt(),dpi=in.readInt();
     phoneIme=in.readInt()!=0;limit=Math.max(2,Math.min(4,in.readInt()));
     boolean changed=w!=width||h!=height||density!=dpi;
     width=w;height=h;density=dpi;
     VirtualDisplay old=vd;
     if(fresh){
       replaceFront(Surface.CREATOR.createFromParcel(in));
       
     }
     boolean warm=swapDisplay(pkg);
     if(!outgoing.isEmpty())sleepVideo(outgoing,parked.get(outgoing));
     if(changed&&vd==old)vd.resize(w,h,dpi);
     if(fresh&&vd==old)vd.setSurface(front);
     configureKeyboard();
     active=pkg;
     int existing=warm?topTask(pkg):-1;
     if(existing>=0){
       focus(existing);
       if(out!=null)out.writeInt(1);
       return;
     }
     int id=-1;try{id=Tasks.task(pkg);}catch(Exception ignored){}
     ActivityOptions opts;
     try{opts=ActivityOptions.makeCustomAnimation(shell(),0,0);}catch(Exception unsupported){opts=ActivityOptions.makeBasic();}
     opts.setLaunchDisplayId(display);
     try{opts.getClass().getMethod("setLaunchWindowingMode",int.class).invoke(opts,1);}catch(Exception ignored){}
     boolean started=false;
     if(id>=0)try{started=(Integer)Tasks.call("startActivityFromRecents",id,opts.toBundle())>=0;}catch(Exception ignored){}
     if(!started){
       if(entry==null)throw new IllegalStateException("找不到启动入口");
       ProcessBuilder command=new ProcessBuilder("/system/bin/am","start","--activity-no-animation","--display",String.valueOf(display),
         "-a",Intent.ACTION_MAIN,"-c",Intent.CATEGORY_LAUNCHER,"-n",new ComponentName(pkg,entry).flattenToString());
       java.lang.Process child=command.redirectErrorStream(true).start();
       if(!child.waitFor(3,java.util.concurrent.TimeUnit.SECONDS)){child.destroy();throw new IllegalStateException("启动超时");}
       if(child.exitValue()!=0)throw new IllegalStateException("系统拒绝启动");
       for(int k=0;k<15&&!contains(pkg);k++)Thread.sleep(40);
       id=Tasks.task(pkg);
       if(id<0)throw new IllegalStateException("应用未启动");
     }
     Thread.sleep(30);
     if(!contains(pkg)){
       Tasks.call("moveRootTaskToDisplay",id,display);
       Thread.sleep(80);
       if(!contains(pkg))throw new IllegalStateException("placement");
     }
     focus(id);
   }
   if(code==32){
     if(in.readLong()!=inputEpoch)return;
     boolean restore=in.readInt()!=0;
     MotionEvent e=MotionEvent.CREATOR.createFromParcel(in);
     try{
       if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
         try{
           Object current=Tasks.call("getFocusedRootTaskInfo");
           if(current==null||current.getClass().getField("displayId").getInt(current)!=display||
              (restore&&current.getClass().getField("taskId").getInt(current)!=topTask(active))){
             int id=topTask(active);
             if(id>=0)focus(id);
           }
         }catch(Exception ignored){}
       }
       int action=e.getActionMasked();
       if(action==MotionEvent.ACTION_UP){
         long wait=earliestTapUp-SystemClock.uptimeMillis();
         if(wait>0&&wait<=55)Thread.sleep(wait);
       }
       earliestTapUp=0;
       e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
       route(e);
       // Give the newly focused editor a traversal before a buffered UP requests IME.
       if(restore&&action==MotionEvent.ACTION_DOWN)earliestTapUp=SystemClock.uptimeMillis()+50;
     }catch(Exception error){warnInput();throw error;
     }finally{e.recycle();}
   }
   if(out!=null)out.writeInt(1);
 }
 boolean contains(String pkg)throws Exception{
   for(Object t:(java.util.List<?>)Tasks.call("getTasks",20,false,false,display)){
     ActivityManager.RunningTaskInfo r=(ActivityManager.RunningTaskInfo)t;
     if(r.baseActivity!=null&&pkg.equals(r.baseActivity.getPackageName()))return true;
   }
   return false;
 }
}

