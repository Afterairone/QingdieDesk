package cn.afterair.desk;
import android.app.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.graphics.drawable.*;
import java.util.*;
public class Bar extends Service{
 static boolean allowed(){try{return rikka.shizuku.Shizuku.pingBinder()&&rikka.shizuku.Shizuku.checkSelfPermission()==0;}catch(Exception e){return false;}}

 rikka.shizuku.Shizuku.OnBinderReceivedListener ready=()->{if(!this.closed)connect();};
 rikka.shizuku.Shizuku.OnBinderDeadListener lost=()->{if(!Bar.this.bound)return;bound=false;bridge=null;stopLive();if(!Bar.this.closed&&!Bar.this.small)show();};
 volatile IBinder bridge;
 boolean bound,closed;
 rikka.shizuku.Shizuku.UserServiceArgs args;
 java.util.concurrent.ExecutorService jobs=java.util.concurrent.Executors.newSingleThreadExecutor();
 Handler ui=new Handler(Looper.getMainLooper());
 ServiceConnection link=new ServiceConnection(){
 public void onServiceConnected(ComponentName n,IBinder b){bridge=b;ui.post(()->{if(!Bar.this.closed&&!Bar.this.small)show();});}
 public void onServiceDisconnected(ComponentName n){bridge=null;bound=false;ui.post(()->{if(!closed&&bridge==null){stopLive();show();}});}};
 void connect(){if(!bound&&Link.alive()){bridge=Link.service;return;}if(bound&&bridge!=null&&!bridge.isBinderAlive()){bound=false;bridge=null;}if(!bound&&allowed())try{
 args=new rikka.shizuku.Shizuku.UserServiceArgs(new ComponentName(this,Tasks.class)).daemon(false).processNameSuffix("tasks").version(64);
 bound=true;rikka.shizuku.Shizuku.bindUserService(args,link);
 }catch(Exception e){bound=false;}}
 String active="";
 boolean switching,openingApp;
 final Workspace workspace=new Workspace(this);
 final InputRouter input=new InputRouter(this);
 final ArrayList<String> order=new ArrayList<>();
 FrameLayout liveFrame,host;
 PaneDeck.Pane screen;
 PaneDeck deck;
 TextView message;
 String showing="";
 boolean connected;
 volatile int generation;
 String send(IBinder b,int code,Parcel data){
 Parcel reply=Parcel.obtain();
 try{if(b!=null&&b.transact(code,data,reply,0)&&reply.readInt()==1)return null;
 return reply.dataAvail()>0?reply.readString():"Shizuku 未连接";}
 catch(Exception e){return e.getClass().getSimpleName();}
 finally{reply.recycle();data.recycle();}
 }
 static Bar running;
 boolean entering,leaving;
 boolean animating;
 String queuedApp;
 void clearTransition(){
   group.clear();
   animating=false;queuedApp=null;
 }
 final ArrayDeque<String> group=new ArrayDeque<>();
 void finishSwitch(){
   workspace.finish();
   animating=false;
   String next=queuedApp;
   if(next==null&&!group.isEmpty())next=group.removeFirst();
   queuedApp=null;
   if(next!=null&&!next.equals(showing)&&order.contains(next))launchStage(next);
 }
 void feedback(){
   if(panel!=null&&prefs.getBoolean("haptic",true))panel.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
 }
 final Monitor monitor=new Monitor(this);
 void freeViews(){workspace.clear();group.clear();ui.removeCallbacks(idle);
 monitor.stop();
 resetHeader();
 input.finishIme(false);input.imeVisible=input.restoreImeFocus=false;
 input.awaitingFrame=false;input.discardInput();

 frameTicket++;

 clearTransition();

 if(wall!=null&&!wall.isAttachedToWindow())wall=null;
 if(deck!=null)deck.clear();dockController.scroll=null;
 deck=null;screen=null;message=null;dockController.dock=null;
 }
 public void onTrimMemory(int level){
 super.onTrimMemory(level);
 if(deck!=null&&!animating&&!switching&&bridge!=null&&level>=TRIM_MEMORY_RUNNING_CRITICAL){
   for(String pkg:new ArrayList<>(deck.panes.keySet())){
     if(pkg.equals(showing)||deck.panes.get(pkg)==workspace.second)continue;
     deck.drop(pkg);
     IBinder b=bridge;
     Parcel parcel=Parcel.obtain();parcel.writeString(pkg);
     jobs.execute(()->send(b,40,parcel));
   }
 }

 if(level>=TRIM_MEMORY_RUNNING_LOW&&small){wallpaper=null;wallKey=null;}
 }
 boolean backgroundRelease;
 public void onTaskRemoved(Intent root){
 if(!closed&&!small)background();
 stopSelf();
 }
 void background(){
 if(closed||small||leaving)return;
 backgroundRelease=true;
 if(host!=null)host.animate().cancel();
 if(liveFrame!=null)liveFrame.animate().cancel();
 if(panel!=null)panel.animate().cancel();
 picking=false;small=true;
 stopLive();
 show();backgroundRelease=false;
 }
 void stopLive(){
 
 entering=leaving=false;
 generation++;connected=false;openingApp=false;switching=false;showing="";
 if(liveFrame!=null){
 if(panel!=null&&panel.getParent()==host){host.removeView(panel);panel=null;}detach(host);host=null;liveFrame=null;
 freeViews();if(bridge!=null){IBinder old=bridge;int op=(returning||backgroundRelease||closed)?38:33;jobs.execute(()->send(old,op,Parcel.obtain()));}
 }
 }
 static final float TARGET_HZ=120f;
 ImageView transitionIcon(FrameLayout parent){
 ImageView logo=new ImageView(this);
 try{logo.setImageDrawable(getPackageManager().getApplicationIcon(active));}catch(Exception ignored){}
 parent.addView(logo,new FrameLayout.LayoutParams(dp(60),dp(60),Gravity.CENTER));
 return logo;
 }
 final Runnable idle=()->adjustRate(0);
 void adjustRate(float hz){
   Main a=Main.owner;
   if(a==null||host==null||!host.isAttachedToWindow()||small||leaving)return;
   WindowManager.LayoutParams lp=(WindowManager.LayoutParams)host.getLayoutParams();
   if(lp.preferredRefreshRate==hz)return;
   a.rate(hz);a.applyRate(lp,hz);a.getWindowManager().updateViewLayout(host,lp);
 }
 void interaction(){
   ui.removeCallbacks(idle);adjustRate(TARGET_HZ);
   if(prefs.getBoolean("adaptive",true))ui.postDelayed(idle,4500);
 }
 void requestFrameRate(Surface surface){
   if(Build.VERSION.SDK_INT<30||!surface.isValid())return;
   try{
     surface.setFrameRate(TARGET_HZ,Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
   }catch(IllegalArgumentException ignored){}
 }
 ImageView wall;
 String wallKey;
 Bitmap wallpaper;
 void refreshWall(){wallKey=null;wallpaper=null;if(wall!=null&&wall.isAttachedToWindow())loadWall(wall);}
 void loadWall(ImageView target){
 String path=prefs.getString("wall","");
 target.setImageDrawable(null);
 if(path.isEmpty())return;
 if(path.equals(wallKey)&&wallpaper!=null){target.setImageBitmap(wallpaper);return;}
 jobs.execute(()->{try{
 Bitmap bmp=Build.VERSION.SDK_INT<28?BitmapFactory.decodeFile(Uri.parse(path).getPath()):ImageDecoder.decodeBitmap(ImageDecoder.createSource(new java.io.File(Uri.parse(path).getPath())),(decoder,info,src)->{
 int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1f,2160f/Math.max(w,h));
 decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
 });
 ui.post(()->{if(!closed&&wall==target&&path.equals(prefs.getString("wall",""))){wallKey=path;wallpaper=bmp;target.setImageBitmap(bmp);dockController.glass();}});
 }catch(Exception ignored){}});
 }
 void decorate(FrameLayout root){
 root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff243858,0xff14243e,0xff192232,0xff101622}));
 root.setClipToPadding(false);
 wall=new ImageView(this){
 final Paint tint=new Paint();
 protected void onDraw(Canvas canvas){
 super.onDraw(canvas);
 if(!(getParent() instanceof View))return;
 int h=((View)getParent()).getPaddingTop();
 if(h<=0)return;
 if(tint.getShader()==null)tint.setShader(new LinearGradient(0,0,0,h*1.6f,0x66000000,0,Shader.TileMode.CLAMP));
 canvas.drawRect(0,0,getWidth(),h*1.6f,tint);
 }
 };wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
 root.addView(wall,-1,-1);loadWall(wall);
 }
 int frameRadius(){
 int radius=0;
 if(Build.VERSION.SDK_INT>=31){
 try{
 WindowInsets in=wm.getCurrentWindowMetrics().getWindowInsets();
 for(int i=0;i<4;i++){RoundedCorner corner=in.getRoundedCorner(i);
 if(corner!=null)radius=Math.max(radius,corner.getRadius());}
 }catch(Exception ignored){}
 }
 boolean xiaomi="Xiaomi".equalsIgnoreCase(Build.MANUFACTURER);
 return Math.min(dp(39),Math.max(dp(xiaomi?33:24),radius-dp(8)));
 }
 int corner;
 void safeArea(View v,WindowInsets in){
 Insets safe=in.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
 int bottom=0,top=0;
 if(Build.VERSION.SDK_INT>=31){
 for(int i=0;i<4;i++){
 RoundedCorner c=in.getRoundedCorner(i);if(c==null)continue;
 if(i<2)top=Math.max(top,c.getRadius());else bottom=Math.max(bottom,c.getRadius());
 }
 }
 if("Xiaomi".equalsIgnoreCase(Build.MANUFACTURER))bottom=Math.max(bottom,dp(44));
 int lift=Math.max(dp(6),Math.min(dp(29),Math.round(bottom*.38f)));
 if(prefs.getBoolean("lift",false))lift+=dp(12);
 int left=safe.left,right=safe.right;
 if(getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
 left=Math.max(left,top/3);right=Math.max(right,top/3);
 }
 int padTop=Math.max(safe.top,top/2),padBottom=Math.max(lift,safe.bottom);

 v.setPadding(left,padTop,right,padBottom);
 if(wall!=null&&wall.getParent()==v){
 FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)wall.getLayoutParams();
 if(lp.topMargin!=-padTop||lp.bottomMargin!=-padBottom||lp.leftMargin!=-left||lp.rightMargin!=-right){
 lp.setMargins(-left,-padTop,-right,-padBottom);wall.setLayoutParams(lp);
 }
 }
 }
 // Give the IME a phone-width buffer even when the host window has side margins.
 // Keep the frame aspect ratio, then invert that same transform on incoming events.

 void startLive(){
 if(liveFrame!=null||bridge==null||active.isEmpty())return;
 int gen=++generation;
 android.util.DisplayMetrics m=getResources().getDisplayMetrics();
 int width=(int)(m.widthPixels*.957f),height=(int)(m.heightPixels*.8f);
 
 corner=frameRadius();liveFrame=new FrameLayout(this);GradientDrawable bg=new GradientDrawable();bg.setColor(0xff202638);bg.setCornerRadius(corner);liveFrame.setBackground(bg);liveFrame.setClipToOutline(true);
 deck=new PaneDeck(this,new PaneDeck.Listener(){
   public void restart(){if(gen==generation&&!closed&&!leaving){backgroundRelease=true;stopLive();backgroundRelease=false;show();}}
   public void onReady(PaneDeck.Pane pane){
     if(gen!=generation||pane!=screen)return;
     if(!connected)attachDisplay(pane,gen);
     else if(openingApp)startTask(pane.pkg,gen,bridge,true);
   }
   public void onResized(PaneDeck.Pane pane){
     if(gen==generation&&connected&&pane==screen)attachDisplay(pane,gen);
   }
 });
 liveFrame.addView(deck,-1,-1);
 screen=deck.acquire(active);
 message=Main.pill(this,"正在打开…",0xff202638,-1);liveFrame.addView(message,-1,-1);
 ImageView splash=transitionIcon(liveFrame);
 message.setText("");
 message.addTextChangedListener(new android.text.TextWatcher(){
 public void beforeTextChanged(CharSequence s,int a,int b,int c){}
 public void onTextChanged(CharSequence s,int a,int b,int c){if(s.length()>0)splash.setVisibility(View.GONE);}
 public void afterTextChanged(android.text.Editable e){}
 });
 message.setTag(splash);
 message.setOnClickListener(v->{if(((TextView)v).length()>0){stopLive();show();}});message.setOnLongClickListener(v->{fold();return true;});
 liveFrame.setOnTouchListener(input);
 host=new GestureFrame();
 input.trackKeyboard(host);
 if(Build.VERSION.SDK_INT>=30){


   host.setOnApplyWindowInsetsListener((v,insets)->{
     
     input.observeIme(insets);
     safeArea(v,insets);
     return insets;
   });
 }


 decorate(host);
 FrameLayout.LayoutParams liveBounds=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER_HORIZONTAL);liveBounds.leftMargin=liveBounds.rightMargin=(m.widthPixels-width)/2;liveBounds.topMargin=dp(29);liveBounds.bottomMargin=dockHeight();host.addView(liveFrame,liveBounds);
 entering=true;
 host.setAlpha(0f);liveFrame.setScaleX(.86f);liveFrame.setScaleY(.86f);
 liveFrame.setTranslationY(dp(32));
 Main.owner.attachLive(host);interaction();
 host.animate().alpha(1f).setDuration(155).setInterpolator(Workspace.SPRING).start();
 liveFrame.animate().scaleX(1).scaleY(1).translationY(0).setDuration(225)
 .setInterpolator(Workspace.SPRING).withEndAction(()->{
 if(gen!=generation||leaving)return;entering=false;
 if(Main.owner!=null&&!picking)Main.owner.inputToApp(true);
 
 if(connected)launchStage(active);
 }).start();
 }
 void attachDisplay(PaneDeck.Pane pane,int gen){
   requestFrameRate(pane.surface);
   Parcel data=Parcel.obtain();
   pane.surface.writeToParcel(data,0);
   data.writeInt(pane.bufferWidth);data.writeInt(pane.bufferHeight);
   data.writeInt(pane.density());
   if(connected){
     mapTouch(pane);
     IBinder link=bridge;
     jobs.execute(()->{if(gen==generation)send(link,34,data);else data.recycle();});
     return;
   }
 data.writeStrongBinder(new Binder(){
 protected boolean onTransact(int code,Parcel q,Parcel r,int flags){
  if(code==4){
    String pkg=q.readString();int value=q.readInt();
    ui.post(()->{if(gen==generation)workspace.orientation(pkg,value);});return true;
  }
  if(code==3){
    ui.post(()->{
      if(gen==generation&&!closed&&!small)Toast.makeText(Bar.this,
        "系统未确认窗口内键盘，输入法可能在手机底部显示",Toast.LENGTH_LONG).show();
    });
    return true;
  }
  if(code==2){
    ui.postDelayed(()->{
      if(closed||leaving||gen!=generation||small)return;
      IBinder service=bridge;
      jobs.execute(()->{
        if(gen!=generation||send(service,37,Parcel.obtain())!=null)return;
        ui.post(()->{if(!closed&&!leaving&&gen==generation&&!small)background();});
      });
    },400);
    return true;
  }
  if(code!=1)return false;
  ui.post(()->{if(closed||gen!=generation||message==null)return;
   message.setVisibility(View.VISIBLE);
   message.setText("触摸未送达应用\n\n"+("Xiaomi".equalsIgnoreCase(Build.MANUFACTURER)?"请检查开发者选项中的\nUSB 调试（安全设置）":"请检查 Shizuku 服务状态")+"\n\n轻点重试 · 长按收起");});
  return true;
 }
 });data.writeFloat(TARGET_HZ);
 IBinder b=bridge;
 jobs.execute(()->{String error=send(b,30,data);ui.post(()->{if(gen!=generation)return;
 if(error!=null){message.setText("无法创建窗口\n"+error+"\n点此重试");return;}connected=true;launchStage(active);});});
 }
 void mapTouch(PaneDeck.Pane pane){
   input.touchToBuffer.setTranslate(-pane.bounds.left,-pane.bounds.top);
   input.touchToBuffer.postScale(pane.bufferWidth/(float)pane.bounds.width(),pane.bufferHeight/(float)pane.bounds.height());
 }
 volatile int frameTicket;

 boolean frameCurrent(int ticket,String pkg){
   return ticket==frameTicket&&!closed&&!small&&!leaving&&connected&&!switching&&pkg.equals(showing)&&screen!=null;
 }
 void uncover(){
   if(message!=null&&message.getVisibility()==View.VISIBLE&&message.getText().length()==0){
     TextView cover=message;
     ((View)cover.getTag()).animate().alpha(0).setDuration(105).start();
     cover.animate().alpha(0).setDuration(110).withEndAction(()->{
       if(cover.getText().length()==0)cover.setVisibility(View.GONE);cover.setAlpha(1);
     }).start();
   }

 }
 void rebind(String pkg,int ticket){
   if(!frameCurrent(ticket,pkg)||picking||Main.visible==null)return;
   Surface surface=screen.surface;
   if(surface==null||!surface.isValid()){
     if(deck!=null)deck.restart();
     return;
   }
   IBinder b=bridge;
   Parcel q=Parcel.obtain();q.writeString(pkg);q.writeInt(input.awaitingFrame?1:0);surface.writeToParcel(q,0);
   jobs.execute(()->{if(ticket==frameTicket)send(b,39,q);else q.recycle();});
 }
 View repeatedHeader;

 final Runnable headerCheck=()->checkHeader();
 void resetHeader(){

   ui.removeCallbacks(headerCheck);
   if(repeatedHeader!=null&&repeatedHeader.getParent() instanceof ViewGroup)
     ((ViewGroup)repeatedHeader.getParent()).removeView(repeatedHeader);
   repeatedHeader=null;
 }
 void scheduleHeader(long delay){

   ui.removeCallbacks(headerCheck);
   ui.postDelayed(headerCheck,delay);
 }
 void checkHeader(){
   if(workspace.second!=null||!showing.equals("com.tencent.mm")||!prefs.getBoolean("header",true)||screen==null||liveFrame==null||picking||switching||small||closed||leaving||input.awaitingFrame)return;

   if(!screen.hasFrame||screen.surface==null||!screen.surface.isValid())return;
   int h=Math.round(Header.WIDTH*(float)screen.bounds.height()/Math.max(1,screen.bounds.width()));
   if(h<Header.HEIGHT||h>1500)return;
   PaneDeck.Pane current=screen;
   int currentTicket=frameTicket;
   screen.sample(Header.WIDTH,h,sample->{
   if(currentTicket!=frameTicket||screen!=current||leaving||small){if(sample!=null)sample.recycle();return;}
   if(sample==null)return;
   int[] pixels=new int[Header.WIDTH*Header.HEIGHT];
   sample.getPixels(pixels,0,Header.WIDTH,0,0,Header.WIDTH,Header.HEIGHT);
   sample.recycle();
   int gap=Header.duplicate(pixels);
   if(gap==0){resetHeader();return;}
   if(repeatedHeader==null){
     repeatedHeader=new View(this);
     repeatedHeader.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
     FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(screen.bounds.width(),Math.round(gap*screen.bounds.width()/(float)Header.WIDTH));
     lp.topMargin=screen.bounds.top;lp.leftMargin=screen.bounds.left;
     liveFrame.addView(repeatedHeader,1,lp);
   }
   repeatedHeader.setBackgroundColor(pixels[10*Header.WIDTH+90]);
   scheduleHeader(850);
   });
 }
 void revealPane(PaneDeck.Pane pane,int ticket){
   if(!frameCurrent(ticket,pane.pkg)||screen!=pane||!input.awaitingFrame)return;
   pane.firstFrame=null;
   mapTouch(pane);
   input.openInput();
   uncover();
   deck.showPane(pane,this::finishSwitch);
 if(queuedApp!=null&&deck!=null)deck.complete();
   scheduleHeader(315);
   long start=SystemClock.uptimeMillis();
   ui.postDelayed(()->checkBlank(pane,ticket,start,0),950);
 }
 void checkBlank(PaneDeck.Pane pane,int ticket,long start,int attempt){
   if(!frameCurrent(ticket,pane.pkg)||picking||screen!=pane||input.lastInput>start)return;
   pane.sample(48,80,sample->{
   if(!frameCurrent(ticket,pane.pkg)||screen!=pane){if(sample!=null)sample.recycle();return;}
   if(sample==null){
     // A producer reattached after display sleep can be visible but unreadable by PixelCopy.
     if(pane.surface==null||!pane.surface.isValid())deck.restart();
     else if(attempt==0)ui.postDelayed(()->checkBlank(pane,ticket,start,1),750);
     return;
   }
   int[] colors=new int[48*80];
   sample.getPixels(colors,0,48,0,0,48,80);
   sample.recycle();
   int dark=0;
   for(int color:colors)if(Color.red(color)<242||Color.green(color)<242||Color.blue(color)<242)dark++;
   if(dark>2)return;
   if(attempt>0)rebind(pane.pkg,ticket);
   if(attempt<2)ui.postDelayed(()->checkBlank(pane,ticket,start,attempt+1),attempt==0?240:1300);
   });
 }
 void switchFailure(String text){workspace.end();
   frameTicket++;
   if(screen!=null)screen.firstFrame=null;
   openingApp=switching=input.awaitingFrame=false;
   input.discardInput();clearTransition();
   message.animate().cancel();message.setAlpha(1);
   message.setText(text+"\n轻点重试");message.setVisibility(View.VISIBLE);
 }
 void launchStage(String pkg){
   if(entering||leaving||closed||small||picking||pkg.isEmpty()||!connected)return;
   if(switching||input.awaitingFrame){queuedApp=pkg;return;}if(animating)deck.complete();
   if(pkg.equals(showing))return;
   workspace.before(pkg);
   monitor.changed();input.finishIme(false);input.discardInput();resetHeader();
   input.inputEpoch=SystemClock.elapsedRealtimeNanos();
   int ticket=++frameTicket;
   openingApp=switching=animating=true;
   boolean initial=showing.isEmpty();
   screen=deck.acquire(pkg);
   if(screen.surface!=null)startTask(pkg,generation,bridge,!initial);
   ui.postDelayed(()->{
     if(ticket!=frameTicket||leaving||small||closed)return;
     if(input.awaitingFrame&&deck.direct!=null){deck.fallback();return;}
   if(switching||input.awaitingFrame)switchFailure("画面尚未就绪");
   },4200);
 }
 void startTask(String pkg,int gen,IBinder b,boolean fresh){
 int ticket=frameTicket;
 Parcel data=Parcel.obtain();data.writeString(pkg);
 Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
 data.writeString(launch==null||launch.getComponent()==null?null:launch.getComponent().getClassName());
 data.writeLong(input.inputEpoch);
 data.writeInt(fresh?1:0);data.writeInt(workspace.second!=null?1:0);
 data.writeInt(prefs.getBoolean("pause."+pkg,Options.video(this,pkg))?1:0);
 data.writeInt(screen.bufferWidth);data.writeInt(screen.bufferHeight);data.writeInt(screen.density());
 data.writeInt(prefs.getBoolean("phone."+pkg,false)?1:0);
 data.writeInt(deck.limit);
 if(fresh){
   requestFrameRate(screen.surface);
   screen.surface.writeToParcel(data,0);
 }
  jobs.execute(()->{
 String error=send(b,31,data);
 ui.post(()->{
 if(gen!=generation||ticket!=frameTicket)return;openingApp=switching=false;
 
 if(error!=null){switchFailure("无法移入应用\n"+error);return;}
 showing=pkg;input.restoreImeFocus=true;
 if(Main.owner!=null&&!picking)Main.owner.inputToApp(true);
 input.awaitingFrame=true;
 PaneDeck.Pane pane=screen;
 Runnable ready=()->revealPane(pane,ticket);
 if(pane.hasFrame)deck.postOnAnimation(ready);
 else{
   pane.waitForFrame(ready);
   ui.postDelayed(()->{
     if(frameCurrent(ticket,pkg)&&input.awaitingFrame&&pane==screen&&!pane.hasFrame)rebind(pkg,ticket);
   },500);
 }
 String previous=active;int a=order.indexOf(active),bPos=order.indexOf(pkg);
 if(a>=0&&bPos>=0)Collections.swap(order,a,bPos);
 active=pkg;saveSlots();prefs.edit().putString("current",pkg).putLong("use."+pkg,System.currentTimeMillis()).apply();

 dockController.swap(pkg,previous);
 });
 });
 }
 static boolean systemOnly(String pkg){return "com.android.settings".equals(pkg)||"com.android.documentsui".equals(pkg)||"com.google.android.documentsui".equals(pkg);}
 boolean external(String pkg){
 if(!systemOnly(pkg))return false;
 dismiss(false,getPackageManager().getLaunchIntentForPackage(pkg));Toast.makeText(this,"此系统应用会隐藏悬浮窗，已切回主屏",0).show();
 return true;
 }
 void choose(String pkg){group.clear();if(!picking){feedback();if(switching||input.awaitingFrame){queuedApp=pkg;return;}if(animating)deck.complete();}if(external(pkg))return;if(picking){picking=false;active=pkg;show();return;}if(bridge==null){Toast.makeText(this,diagnostic(),0).show();connect();return;}launchStage(pkg);}
 WindowManager wm;View panel;SharedPreferences prefs;boolean small;
 public IBinder onBind(Intent i){return null;}
 public void onCreate(){running=this;rikka.shizuku.Shizuku.addBinderReceivedListener(ready);rikka.shizuku.Shizuku.addBinderDeadListener(lost);wm=getSystemService(WindowManager.class);prefs=getSharedPreferences("desk",0);
 getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("desk","工作台",2));
 startForeground(1,new Notification.Builder(this,"desk").setContentTitle("轻叠工作台运行中").setContentText("点此管理或关闭").setSmallIcon(getApplicationInfo().icon).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class).putExtra("settings",true),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).build());}
 public int onStartCommand(Intent i,int f,int id){if(leaving||closed||(!small&&host!=null))return START_NOT_STICKY;hideGrip();active=prefs.getString("current","");
 ArrayList<String> apps=i==null?null:i.getStringArrayListExtra("group");
 if(apps!=null&&!apps.isEmpty()){
   group.clear();group.addAll(apps);active=group.removeFirst();
   LinkedHashSet<String> merged=new LinkedHashSet<>(apps);
   Collections.addAll(merged,prefs.getString("desk5","").split(","));merged.remove("");
   prefs.edit().putString("desk5",String.join(",",merged)).putString("current",active).apply();
 }
 small=false;picking=false;show();return START_NOT_STICKY;}
 void detach(View v){
 if(v==null)return;
 if(Main.owner!=null&&Main.owner.livePage==v){Main.owner.removeLive();return;}
 if(v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);
 else if(v.isAttachedToWindow())wm.removeViewImmediate(v);
 }
 View gripWindow;
 void hideGrip(){
   if(gripWindow==null)return;
   View old=gripWindow;gripWindow=null;
   old.setVisibility(View.GONE);
   if(old==panel)panel=null;
   detach(old);
 }
 void clear(){hideGrip();pickerBody=null;searchBox=null;if(panel!=null){if(host!=null&&panel.getParent()==host)host.removeView(panel);else detach(panel);panel=null;}}
 public void onDestroy(){if(Main.owner!=null)Main.owner.setDesk(false);Main.status(false);running=null;closed=true;stopLive();rikka.shizuku.Shizuku.removeBinderReceivedListener(ready);rikka.shizuku.Shizuku.removeBinderDeadListener(lost);clear();jobs.shutdown();if(bound)try{rikka.shizuku.Shizuku.unbindUserService(args,link,true);}catch(Exception ignored){}super.onDestroy();}
 public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);if(!closed&&small){show();return;}if(!closed&&liveFrame!=null&&liveFrame.getWidth()>0&&Math.abs(host.getWidth()-getResources().getDisplayMetrics().widthPixels)>dp(8)){stopLive();show();}}
 int dp(int x){return Main.dp(this,x);}
 void open(Intent i){try{if(i==null)throw new Exception();startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));small=true;show();}catch(Exception e){Toast.makeText(this,"无法打开应用，请检查权限",1).show();}}
 boolean picking;
 void saveSlots(){prefs.edit().putString("desk5",String.join(",",order)).apply();}
 void addTask(String pkg){if(external(pkg))return;
 if(pkg==null||pkg.equals(getPackageName())||getPackageManager().getLaunchIntentForPackage(pkg)==null){Toast.makeText(this,"找不到应用，请点 ＋ 重新选择",1).show();return;}
 if(!order.contains(pkg)){order.add(pkg);saveSlots();}
 picking=false;active=pkg;show();
 }
 void wirePlus(View plus){
 plus.setContentDescription("打开应用列表");
 plus.setOnClickListener(v->{if(switching||input.awaitingFrame)return;group.clear();if(animating)deck.complete();if(picking)hidePicker();else showPicker();});
 plus.setOnLongClickListener(v->{fold();return true;});
 plus.setOnDragListener((v,e)->{
 switch(e.getAction()){
 case DragEvent.ACTION_DRAG_STARTED:return e.getLocalState() instanceof String||e.getClipDescription()!=null&&(e.getClipDescription().hasMimeType("application/vnd.android.task")||e.getClipDescription().hasMimeType("text/vnd.android.intent")||e.getClipDescription().hasMimeType("application/vnd.android.activity"));
 case DragEvent.ACTION_DRAG_ENTERED:v.setAlpha(.55f);return true;
 case DragEvent.ACTION_DRAG_EXITED:case DragEvent.ACTION_DRAG_ENDED:v.setAlpha(1f);return true;
 case DragEvent.ACTION_DROP:
 String pkg=e.getLocalState() instanceof String?(String)e.getLocalState():null;
 if(pkg==null)try{
 Intent i=e.getClipData().getItemAt(0).getIntent();
 if(i!=null){
 int id=i.getIntExtra("android.intent.extra.TASK_ID",-1);
 if(id>=0){jobs.execute(()->{String match=recentList().get(id);ui.post(()->{if(!closed)addTask(match);});});return true;}
 if(i.getComponent()!=null)pkg=i.getComponent().getPackageName();
 }
 }catch(Exception ignored){}
 String key=pkg;ui.post(()->{if(!closed)addTask(key);});return true;
 default:return true;}
 });
 }
 LinkedHashMap<Integer,String> recentList(){
 LinkedHashMap<Integer,String> map=new LinkedHashMap<>();
 Parcel q=Parcel.obtain(),r=Parcel.obtain();
 try{if(bridge!=null&&bridge.transact(4,q,r,0)){
 int n=r.readInt();for(int k=0;k<n;k++)map.put(r.readInt(),r.readString());}}
 catch(Exception ignored){}finally{q.recycle();r.recycle();}return map;
 }
 String diagnostic(){
 if(!rikka.shizuku.Shizuku.pingBinder())return "请先启动内置服务或 Shizuku";
 if(!allowed())return "请先授权 Shizuku";
 if(bridge==null)return "正在连接任务服务";
 return "请重新连接任务服务";
 }
 int iconSize(){return Math.min(dp(prefs.getInt("size",56)),getResources().getDisplayMetrics().widthPixels/5);}
 int dockSlotSize(){return Math.min(dockDp(prefs.getInt("size",56)),Math.round(getResources().getDisplayMetrics().widthPixels*.23f));}
 int dockDp(int units){return Math.round(getResources().getDisplayMetrics().density*units*1.14f);}
 int dockHeight(){return dockSlotSize()+dockDp(20);}
 GradientDrawable rounded(int color,int r){
 GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
 }
 final DockController dockController=new DockController(this);
 void closeCurrent(){
 if(leaving||switching||input.awaitingFrame||bridge==null||active.isEmpty())return;
 workspace.end();clearTransition();frameTicket++;
 feedback();if(!connected||showing.isEmpty()){order.remove(active);saveSlots();active="";stopLive();show();return;}
 String pkg=active;int gen=generation;IBinder b=bridge;switching=true;
 jobs.execute(()->{
 Parcel q=Parcel.obtain();q.writeString(pkg);String err=send(b,36,q);
 ui.post(()->{if(gen!=generation)return;switching=false;
 if(err!=null){Toast.makeText(this,"无法关闭当前任务，"+err,0).show();return;}
 if(deck!=null)deck.drop(pkg);order.remove(pkg);saveSlots();active=order.isEmpty()?"":order.get(0);
 prefs.edit().putString("current",active).apply();show();
 });
 });
 }
 View controls(){
 FrameLayout layer=host==null?new GestureFrame():new FrameLayout(this);
 if(host==null){
 decorate(layer);
 if(bridge==null&&!allowed()&&!Link.alive()&&!picking){
 TextView setup=Main.pill(this,"点此设置无线 ADB 或 Shizuku",0xcc263754,-1);
 setup.setOnClickListener(v->dismiss(true,null));
 layer.addView(setup,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
 }
 }else if(!picking){
 FrameLayout hit=new FrameLayout(this);
 TextView close=Main.pill(this,"×",0,0xff691b18);close.setPadding(0,0,0,0);
 close.setTextSize(15);close.setIncludeFontPadding(false);close.setBackground(rounded(0xffff625b,12));
 hit.addView(close,new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.CENTER));
 hit.setContentDescription("关闭当前应用任务");hit.setOnClickListener(v->closeCurrent());hit.setOnLongClickListener(v->{rebind(showing,frameTicket);return true;});
 FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(dp(44),dp(32),Gravity.RIGHT|Gravity.TOP);
 pos.rightMargin=Math.max(dp(5),corner/3);layer.addView(hit,pos);workspace.mount(layer);
 }
 if(!picking){
   FrameLayout exit=new FrameLayout(this);
   View power=new View(this){
     final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
     protected void onDraw(Canvas canvas){
       float r=getWidth()/2f;
       paint.setColor(0xffffb449);paint.setStyle(Paint.Style.FILL);
       canvas.drawCircle(r,r,r,paint);
       paint.setColor(0xff623300);paint.setStyle(Paint.Style.STROKE);
       paint.setStrokeWidth(r*.15f);paint.setStrokeCap(Paint.Cap.ROUND);
       canvas.drawArc(r*.49f,r*.5f,r*1.51f,r*1.52f,-48,276,false,paint);
       canvas.drawLine(r,r*.36f,r,r*.96f,paint);
     }
   };
   exit.addView(power,new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.CENTER));
   exit.setContentDescription("关闭整个工作台");
   exit.setOnClickListener(v->shutDown());
   FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(dp(44),dp(32),Gravity.RIGHT|Gravity.TOP);
   pos.rightMargin=Math.max(dp(5),corner/3)+(host==null?0:dp(44));
   layer.addView(exit,pos);
 }
 dockController.addTo(layer);if(host!=null&&!picking)monitor.mount(layer);
 if(picking){
 picker(layer);
 }
 return layer;
 }
 LinearLayout pickerBody;
 EditText searchBox;
 void showPicker(){
 if(workspace.second!=null)workspace.end();
 group.clear();
 input.finishIme(false);
 if(!(panel instanceof FrameLayout)||small||leaving||picking)return;
 picking=true;
 if(Main.owner!=null)Main.owner.inputToApp(false);
 picker((FrameLayout)panel);
 pickerBody.setAlpha(0f);pickerBody.setTranslationY(dp(10));
 pickerBody.animate().alpha(1).translationY(0).setDuration(155)
 .setInterpolator(Workspace.SPRING).start();
 }
 void hidePicker(){
 scheduleHeader(310);
 if(!picking)return;
 picking=false;
 LinearLayout body=pickerBody;pickerBody=null;
 if(searchBox!=null&&searchBox.hasFocus()){
 getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(searchBox.getWindowToken(),0);
 searchBox.clearFocus();
 }
 searchBox=null;
 if(Main.owner!=null)Main.owner.inputToApp(host!=null);
 if(body!=null){
 body.animate().cancel();
 body.animate().alpha(0).translationY(dp(8)).setDuration(125).setInterpolator(Workspace.SPRING).withEndAction(()->{
 if(body.getParent() instanceof ViewGroup)((ViewGroup)body.getParent()).removeView(body);
 }).start();
 }
 if(connected&&!active.equals(showing))launchStage(active);
 }
 void picker(FrameLayout root){
 LinearLayout body=new LinearLayout(this);pickerBody=body;body.setOrientation(1);body.setClickable(true);body.setPadding(dp(12),dp(12),dp(12),dp(8));body.setBackground(rounded(0xff191e29,19));
 FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,-1);bounds.setMargins(dp(8),dp(6),dp(8),dockHeight());root.addView(body,bounds);
 LinearLayout header=new LinearLayout(this);header.setGravity(17);body.addView(header);
 TextView title=Main.pill(this,"全部应用",0,-1);title.setGravity(Gravity.START);title.setTextSize(20);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
 String[] modes={"名称 ↑","名称 ↓","最近使用"};
 TextView sort=Main.pill(this,modes[prefs.getInt("sort",0)],0,0xff9cb8ff);sort.setTextSize(14);header.addView(sort);
 TextView close=Main.pill(this,"×",0xff323844,-1);close.setTextSize(20);close.setPadding(0,0,0,0);close.setContentDescription("关闭");close.setOnClickListener(v->hidePicker());header.addView(close,dp(36),dp(36));

 EditText search=new EditText(this);searchBox=search;
 Runnable requestKeyboard=()->{
 if(searchBox!=search||!picking||!search.isAttachedToWindow()||!search.hasWindowFocus())return;
 search.requestFocus();
 if(Build.VERSION.SDK_INT>=30&&search.getWindowInsetsController()!=null)
 search.getWindowInsetsController().show(WindowInsets.Type.ime());
 else getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(search,0);
 };
 search.setOnTouchListener((view,event)->{
 if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
 search.requestFocus();
 if(search.hasWindowFocus())search.post(requestKeyboard);
 else search.getViewTreeObserver().addOnWindowFocusChangeListener(new ViewTreeObserver.OnWindowFocusChangeListener(){
 public void onWindowFocusChanged(boolean focused){
 if(!focused)return;
 search.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
 search.post(requestKeyboard);
 }
 });
 }
 return false;
 });
 search.setSingleLine();search.setHint("搜索应用名称或包名");
 search.setHintTextColor(0xff9da9ba);search.setTextColor(-1);search.setTextSize(15);
 search.setBackground(rounded(0xff292f3d,14));search.setPadding(dp(16),0,dp(12),0);body.addView(search,-1,dp(46));
 TextView msg=Main.pill(this,"正在加载应用…",0,0xffb7bfcd);msg.setTextSize(13);body.addView(msg);
 ListView list=new ListView(this);list.setDivider(null);body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
 android.content.pm.PackageManager pm=getPackageManager();
 class Apps extends BaseAdapter {
 final Set<String> pins=new HashSet<>(prefs.getStringSet("pins",Collections.emptySet()));
 final android.util.LruCache<String,Drawable> icons=new android.util.LruCache<>(48);
 void reorder(){
 int mode=prefs.getInt("sort",0);java.text.Collator c=java.text.Collator.getInstance(Locale.CHINA);
 Map<String,?> values=prefs.getAll();
 Collections.sort(all,(a,b)->{
 int diff=Boolean.compare(pins.contains(b),pins.contains(a));if(diff!=0)return diff;
 if(mode==2){Long x=(Long)values.get("use."+a),y=(Long)values.get("use."+b);
 int time=Long.compare(y==null?0:y,x==null?0:x);if(time!=0)return time;}
 return (mode==1?-1:1)*c.compare(labels.get(a),labels.get(b));
 });filter();
 }
 final ArrayList<String> rows=new ArrayList<>();
 final HashMap<String,String> labels=new HashMap<>();
 final ArrayList<String> all=new ArrayList<>();
 public int getCount(){return rows.size();}
 public String getItem(int i){return rows.get(i);}
 public long getItemId(int i){return i;}
 void filter(){
 String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);rows.clear();
 for(String pkg:all)if((labels.get(pkg)+" "+pkg).toLowerCase(Locale.ROOT).contains(q))rows.add(pkg);
 notifyDataSetChanged();list.setSelection(0);
 msg.setText(rows.isEmpty()?"没有匹配的应用":"点星标置顶 · 长按已添加项移除");
 }
 public View getView(int i,View recycled,ViewGroup parent){
 String pkg=getItem(i);
 LinearLayout row=(LinearLayout)recycled;
 if(row==null){
 row=new LinearLayout(Bar.this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(8),dp(9),dp(8),dp(9));
 row.addView(new ImageView(Bar.this),dp(43),dp(43));
 TextView name=Main.pill(Bar.this,"",0,-1);name.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);name.setSingleLine();name.setEllipsize(android.text.TextUtils.TruncateAt.END);
 row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
 TextView state=Main.pill(Bar.this,"",0,0xff88dfca);state.setTextSize(13);row.addView(state);
 TextView star=Main.pill(Bar.this,"",0,0xffffcf64);star.setTextSize(22);star.setPadding(0,0,0,0);star.setFocusable(false);
 row.addView(star,dp(44),dp(44));
 }
 ImageView icon=(ImageView)row.getChildAt(0);
 TextView star=(TextView)row.getChildAt(3);star.setText(pins.contains(pkg)?"★":"☆");
 star.setContentDescription(pins.contains(pkg)?"取消置顶":"置顶");
 star.setOnClickListener(v->{if(!pins.remove(pkg))pins.add(pkg);prefs.edit().putStringSet("pins",new HashSet<>(pins)).apply();reorder();});
 try{Drawable drawable=icons.get(pkg);if(drawable==null){drawable=pm.getApplicationIcon(pkg);icons.put(pkg,drawable);}icon.setImageDrawable(drawable);}catch(Exception e){icon.setImageDrawable(null);}
 ((TextView)row.getChildAt(1)).setText(labels.get(pkg));
 ((TextView)row.getChildAt(2)).setText(pkg.equals(active)?"当前":order.contains(pkg)?"已添加":systemOnly(pkg)?"主屏":"＋");
 return row;
 }
 }
 Apps apps=new Apps();list.setAdapter(apps);
 sort.setOnClickListener(v->{int next=(prefs.getInt("sort",0)+1)%3;prefs.edit().putInt("sort",next).apply();sort.setText(modes[next]);apps.reorder();});
 list.setOnItemClickListener((a,v,i,id)->addTask(apps.getItem(i)));
 list.setOnItemLongClickListener((a,v,i,id)->{
 String pkg=apps.getItem(i);
 if(order.remove(pkg)){
   if(deck!=null)deck.drop(pkg);
   if(bridge!=null){
     IBinder b=bridge;
     Parcel q=Parcel.obtain();q.writeString(pkg);
     jobs.execute(()->send(b,40,q));
   }
   saveSlots();if(active.equals(pkg)){active="";stopLive();}show();
 }
 else addTask(pkg);
 return true;
 });
 search.addTextChangedListener(new android.text.TextWatcher(){
 public void beforeTextChanged(CharSequence s,int a,int b,int c){}
 public void onTextChanged(CharSequence s,int a,int b,int c){}
 public void afterTextChanged(android.text.Editable e){apps.filter();}
 });
 jobs.execute(()->{
 HashMap<String,String> names=new HashMap<>();
 for(android.content.pm.ResolveInfo info:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
 if(info.activityInfo==null||!info.activityInfo.exported)continue;
 String pkg=info.activityInfo.packageName;
 if(pkg.equals(getPackageName())||names.containsKey(pkg))continue;
 try{names.put(pkg,info.loadLabel(pm).toString());}catch(Exception ignored){names.put(pkg,pkg);}
 }
 ArrayList<String> sorted=new ArrayList<>(names.keySet());
 java.text.Collator cmp=java.text.Collator.getInstance(Locale.CHINA);
 Collections.sort(sorted,(a,b)->cmp.compare(names.get(a),names.get(b)));
 ui.post(()->{if(closed||panel!=root||pickerBody!=body)return;apps.labels.putAll(names);apps.all.addAll(sorted);apps.reorder();});
 });
 }
 void virtualBack(){
   scheduleHeader(340);
   if(picking){hidePicker();return;}
   if(!connected||switching||leaving)return;
   if(workspace.second!=null&&workspace.secondaryFocus){workspace.command(45,workspace.second);return;}
   if(input.imeVisible)input.beginImeHide();
   IBinder b=bridge;int gen=generation;
   jobs.execute(()->{
     if(gen!=generation)return;
     String error=send(b,35,Parcel.obtain());

     if(error!=null)ui.post(()->{if(gen==generation)Toast.makeText(this,"返回失败："+error,0).show();});
   });
 }
 class GestureFrame extends FrameLayout{
   float x,y;int edge;boolean taken;
   GestureFrame(){super(Bar.this);setClickable(true);setWillNotDraw(false);}
   public boolean dispatchKeyEvent(KeyEvent event){
     if(event.getKeyCode()!=KeyEvent.KEYCODE_BACK)return super.dispatchKeyEvent(event);
     if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())virtualBack();
     return true;
   }
   public boolean dispatchTouchEvent(MotionEvent e){
     if(leaving)return true;
     int a=e.getActionMasked();
     if(a==MotionEvent.ACTION_DOWN){
       interaction();taken=false;x=e.getX();y=e.getY();
       int bottom=getPaddingBottom(),left=0,right=0;
       if(Build.VERSION.SDK_INT>=29&&getRootWindowInsets()!=null){
         Insets sys=getRootWindowInsets().getSystemGestureInsets();
         bottom=Math.max(bottom,sys.bottom);left=sys.left;right=sys.right;
       }
       // The system owns the navigation edges. Only handle in-app horizontal swipes.
       edge=y>=getHeight()-bottom-dockHeight()||x<left||x>=getWidth()-right?0:x<dp(26)?1:x>getWidth()-dp(26)?2:0;
     }
     if(e.getPointerCount()>1)edge=0;
     if(!taken&&edge!=0&&a==MotionEvent.ACTION_MOVE){
       float dx=e.getX()-x,dy=e.getY()-y;
       float forward=edge==1?dx:-dx;
       float cross=Math.abs(dy);
       if(cross>dp(13)&&cross>forward||forward<-dp(10))edge=0;
       else if(forward>dp(13)&&forward>cross*1.25f){
         MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
         super.dispatchTouchEvent(cancel);cancel.recycle();taken=true;
       }
     }
     if(a==MotionEvent.ACTION_UP)interaction();if(!taken)return super.dispatchTouchEvent(e);
     if(a==MotionEvent.ACTION_UP&&edge!=0){
       float dist=edge==1?e.getX()-x:x-e.getX();
       if(dist>=dp(34)){
         performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
         if(!picking&&active.isEmpty())returnToMain(false);else virtualBack();
       }
     }
     return true;
   }
 }

 void fold(){returnToMain(false);}
 void returnToMain(boolean quit){
 if(closed||leaving||small)return;
 Main a=Main.owner;
 if(a==null){background();return;}
 View page=host!=null?host:panel;
 if(page==null)return;
 leaving=true;int ticket=++generation;
 clearTransition();
 if(searchBox!=null)searchBox.clearFocus();
 a.prepareReturn();
 page.animate().cancel();
 if(liveFrame!=null)liveFrame.animate().cancel();
 page.animate().translationX(Math.max(1,page.getWidth())).setDuration(235)
 .setInterpolator(Workspace.SPRING)
 .withEndAction(()->{
   if(closed||ticket!=generation)return;
   picking=false;small=true;
   returning=true;stopLive();returning=false;
   clear();a.setDesk(false);
   if(quit)stopSelf();else show();
 }).start();
 }
 boolean returning;
 void shutDown(){
   if(closed)return;
   closed=true;small=true;picking=false;
   clear();stopLive();
   if(Main.owner!=null)Main.owner.setDesk(false);
   stopForeground(STOP_FOREGROUND_REMOVE);
   stopSelf();
 }
 void dismiss(boolean quit,Intent next){
 if(next==null&&!small){returnToMain(quit);return;}
 if(leaving||closed)return;
 Runnable finish=()->{stopLive();picking=false;small=true;
 if(quit)stopSelf();else show();

 if(next!=null)open(next);};
 
 if(host==null){

   if(panel!=null&&!small&&panel.isAttachedToWindow()){
     leaving=true;panel.animate().alpha(0).translationY(dp(18)).setDuration(155)
       .withEndAction(()->{if(!closed)finish.run();}).start();
   }else finish.run();
   return;
 }
 
 leaving=true;
 int gen=++generation;
 FrameLayout window=host;
 window.animate().cancel();window.setAlpha(1);
 liveFrame.animate().cancel();message.animate().cancel();
 ((View)message.getTag()).setVisibility(View.GONE);
 ImageView logo=transitionIcon(window);logo.setAlpha(0);logo.setScaleX(1.3f);logo.setScaleY(1.3f);
 logo.animate().alpha(1).scaleX(1).scaleY(1).setDuration(210).start();
 message.setText("");message.setAlpha(0);message.setVisibility(View.VISIBLE);
 message.animate().alpha(1).setDuration(135).start();
 if(panel!=null)panel.animate().alpha(0).translationY(dp(20)).setDuration(145).start();
 liveFrame.animate().scaleX(.87f).scaleY(.87f).translationY(dp(30)).setDuration(185).setInterpolator(Workspace.SPRING)
 .withEndAction(()->{
 if(gen!=generation)return;
 liveFrame.setVisibility(View.INVISIBLE);
 IBinder b=bridge;
 jobs.execute(()->{
 send(b,33,Parcel.obtain());
 
 ui.postDelayed(()->{
 if(gen!=generation)return;
 window.animate().alpha(0).setDuration(155).withEndAction(()->{
 if(gen!=generation)return;
 detach(window);host=null;liveFrame=null;panel=null;freeViews();
 finish.run();
 }).start();
 },210);
 });
 }).start();
 }
 void show(){if(closed||leaving)return;
 if(!small&&Main.owner==null){stopSelf();return;}
 if(small&&Main.owner!=null&&!backgroundRelease)Main.owner.setDesk(false);
 Main.status(!small);
 clear();connect();
 WindowManager.LayoutParams w=new WindowManager.LayoutParams(-2,-2,2038,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
 w.preferredRefreshRate=picking?TARGET_HZ:0;w.flags|=WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
 w.gravity=Gravity.LEFT|Gravity.CENTER_VERTICAL;
 if(small){
 freeViews();if(!android.provider.Settings.canDrawOverlays(this)){stopSelf();return;}
 View grip=new View(this);android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();g.setColor(0xb8778399);g.setCornerRadius(dp(5));grip.setBackground(g);

 FrameLayout hit=new FrameLayout(this);
 FrameLayout.LayoutParams mark=new FrameLayout.LayoutParams(dp(10),dp(58),Gravity.LEFT|Gravity.CENTER_VERTICAL);mark.leftMargin=dp(4);hit.addView(grip,mark);
 hit.setContentDescription("展开工作台");hit.setOnClickListener(v->{
 grip.setAlpha(1);hit.setVisibility(View.INVISIBLE);hit.postDelayed(()->{if(small&&gripWindow==hit)hit.setVisibility(View.VISIBLE);},1500);
 if(Main.visible!=null&&Main.visible.hasWindowFocus()){Main.visible.runBar();return;}
 try{startActivity(new Intent(this,Main.class).putExtra("expand",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}
 catch(Exception e){Toast.makeText(this,"请从轻叠主页展开",0).show();}
 });
 w.width=dp(36);w.height=dp(86);panel=hit;gripWindow=hit;
 w.gravity=Gravity.TOP|Gravity.LEFT;
 android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();
 int maxX=Math.max(0,metrics.widthPixels-w.width);
 int margin=dp(34);
 int span=Math.max(1,metrics.heightPixels-w.height-2*margin);
 boolean right=prefs.getBoolean("gripRight",false);
 w.x=right?maxX:0;
 w.y=margin+Math.round(span*prefs.getFloat("gripHeight",.5f));
 mark.gravity=(right?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL;
 mark.rightMargin=dp(4);
 hit.setContentDescription("轻点展开，长按拖动侧边条");
 hit.setOnTouchListener(new View.OnTouchListener(){
   float x,y;int baseX,baseY;boolean dragging,moved;
   final Runnable hold=()->{
     if(panel!=hit||!hit.isAttachedToWindow())return;
     dragging=true;grip.setAlpha(1);
     hit.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
   };
   public boolean onTouch(View v,MotionEvent event){
     float dx=event.getRawX()-x,dy=event.getRawY()-y;
     switch(event.getActionMasked()){
       case MotionEvent.ACTION_DOWN:
         x=event.getRawX();y=event.getRawY();baseX=w.x;baseY=w.y;
         dragging=moved=false;grip.setAlpha(.55f);
         v.postDelayed(hold,ViewConfiguration.getLongPressTimeout());break;
       case MotionEvent.ACTION_MOVE:
         if(!dragging){
           if(Math.hypot(dx,dy)>dp(10)){v.removeCallbacks(hold);moved=true;}
           break;
         }
         w.x=Math.max(0,Math.min(maxX,baseX+Math.round(dx)));
         w.y=Math.max(margin,Math.min(margin+span,baseY+Math.round(dy)));
         if(panel==v&&v.isAttachedToWindow())wm.updateViewLayout(v,w);
         break;
       case MotionEvent.ACTION_CANCEL:
       case MotionEvent.ACTION_UP:
         v.removeCallbacks(hold);grip.setAlpha(1);
         if(panel!=v||!v.isAttachedToWindow())break;
         boolean cancel=event.getActionMasked()==MotionEvent.ACTION_CANCEL;
         if(dragging){
           if(cancel){w.x=baseX;w.y=baseY;}
           boolean endRight=w.x>maxX/2;
           w.x=endRight?maxX:0;
           mark.gravity=(endRight?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL;
           grip.setLayoutParams(mark);
           wm.updateViewLayout(v,w);
           if(!cancel)prefs.edit().putBoolean("gripRight",endRight)
              .putFloat("gripHeight",(w.y-margin)/(float)span).apply();
         }else if(!cancel&&(!moved||(baseX==0?dx:-dx)>dp(12)))v.performClick();
         dragging=false;break;
     }
     return true;
   }
 });
 if(Build.VERSION.SDK_INT>=29)hit.setSystemGestureExclusionRects(Collections.singletonList(new Rect(0,0,w.width,w.height)));
 }else{
 order.clear();for(String entry:prefs.getString("desk5","").split(","))if(!entry.isEmpty()&&!systemOnly(entry)&&getPackageManager().getLaunchIntentForPackage(entry)!=null)order.add(entry);

 if(!order.contains(active)||systemOnly(active)){
 active="";for(String entry:order)if(!systemOnly(entry)){active=entry;break;}
 }
 if(active.isEmpty()){if(liveFrame!=null)stopLive();}else startLive();
 panel=controls();
 if(host==null){
 if(Build.VERSION.SDK_INT>=30){

 panel.setOnApplyWindowInsetsListener((v,insets)->{safeArea(v,insets);return insets;});
 }}
 }
 try{
 if(small)wm.addView(panel,w);
 else if(host!=null){Main.owner.inputToApp(!picking&&!entering);host.addView(panel,-1,-1);}
 else {Main.owner.inputToApp(false);Main.owner.attachDesk(panel);}
 if(!small&&!picking&&connected&&!active.equals(showing))launchStage(active);
 }catch(Exception err){android.util.Log.e("DeskUI","window",err);stopSelf();}
 }
}

