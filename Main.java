package cn.afterair.desk;
import android.app.*;
import android.os.*;
import android.content.*;

import android.provider.Settings;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.*;
import java.util.*;
public class Main extends Activity {
 TextView grant,serviceState;
 void updateGrant(){if(serviceState!=null)serviceState.setText(Link.alive()?"内置服务已连接":"启动内置服务");if(grant!=null)grant.setText(Bar.allowed()?"Shizuku 已授权  ·  实时窗口":"检查 Shizuku / 首次授权");}
 rikka.shizuku.Shizuku.OnRequestPermissionResultListener listener=(code,result)->updateGrant();
 protected void onDestroy(){if(owner==this){removeLive();owner=null;if(Bar.running!=null&&!Bar.running.small)Bar.running.stopSelf();}rikka.shizuku.Shizuku.removeRequestPermissionResultListener(listener);super.onDestroy();}
 SharedPreferences p; TextView go;
 static int dp(Context c,int i){return Math.round(c.getResources().getDisplayMetrics().density*i);}
 static TextView pill(Context c,String s,int bg,int fg){
 TextView v=new TextView(c);v.setText(s);v.setTextColor(fg);v.setTextSize(15);v.setGravity(17);int d=dp(c,10);v.setPadding(d,d,d,d);
 GradientDrawable g=new GradientDrawable();g.setColor(bg);g.setCornerRadius(d*1.6f);v.setBackground(g);return v;}
 void runBar(){
 View focus=getCurrentFocus();
 if(focus!=null){
 getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(),0);
 focus.clearFocus();
 }
 startForegroundService(new Intent(this,Bar.class));}
 static Main visible,owner;
 FrameLayout pages,deskPage;
 ScrollView settingsPage;
 boolean resumeDesk;
 View livePage;
 void inputToApp(boolean forward){
 if(livePage==null||!livePage.isAttachedToWindow())return;
 WindowManager.LayoutParams lp=(WindowManager.LayoutParams)livePage.getLayoutParams();
 int mask=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
 int flags=forward?lp.flags|mask:lp.flags&~mask;
 if(flags!=lp.flags){lp.flags=flags;getWindowManager().updateViewLayout(livePage,lp);}
 }
 void removeLive(){
 View old=livePage;livePage=null;
 if(old!=null&&old.getParent()!=null)getWindowManager().removeViewImmediate(old);
 }
 void attachLive(View content){
 setDesk(true);removeLive();
 WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
 WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,android.graphics.PixelFormat.TRANSLUCENT);
 lp.token=getWindow().getDecorView().getWindowToken();
 lp.setTitle("Desk content");
 applyRate(lp,Bar.TARGET_HZ);
 lp.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
 if(Build.VERSION.SDK_INT>=30){lp.setFitInsetsTypes(0);lp.layoutInDisplayCutoutMode=3;}
 getWindowManager().addView(content,lp);livePage=content;
 }
 void prepareReturn(){
 settingsPage.setVisibility(View.VISIBLE);
 if(livePage!=null)deskPage.setVisibility(View.INVISIBLE);
 else deskPage.setBackgroundColor(0);
 settingsPage.setTranslationX(-dp(this,34));
 settingsPage.animate().translationX(0).setDuration(235).start();
 status(false);
 }
 void setDesk(boolean open){
 if(deskPage!=null)deskPage.setBackgroundColor(0xff14243e);
 if(!open)inputToApp(false);
 if(deskPage==null)return;
 settingsPage.setVisibility(open?View.GONE:View.VISIBLE);
 deskPage.setVisibility(open?View.VISIBLE:View.GONE);
 getWindow().setSoftInputMode(open?(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING):WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
 rate(open?Bar.TARGET_HZ:0);
 status(open);
 pages.requestApplyInsets();
 }
 void applyRate(WindowManager.LayoutParams attrs,float hz){
   attrs.preferredRefreshRate=hz;
   attrs.preferredDisplayModeId=0;
   if(hz==0)return;
   Display display=getWindowManager().getDefaultDisplay();
   Display.Mode current=display.getMode();
   for(Display.Mode mode:display.getSupportedModes()){
     if(mode.getPhysicalWidth()==current.getPhysicalWidth()&&mode.getPhysicalHeight()==current.getPhysicalHeight()
         &&Math.abs(mode.getRefreshRate()-hz)<0.5f){
       attrs.preferredDisplayModeId=mode.getModeId();
       break;
     }
   }
 }
 void rate(float hz){
   WindowManager.LayoutParams attrs=getWindow().getAttributes();
   if(attrs.preferredRefreshRate!=hz){applyRate(attrs,hz);getWindow().setAttributes(attrs);}
 }
 void attachDesk(View view){
 if(deskPage==null)return;
 setDesk(true);
 if(view.getParent()!=deskPage)deskPage.addView(view,-1,-1);
 view.requestApplyInsets();
 }
 protected void onNewIntent(Intent i){
 super.onNewIntent(i);
 resumeDesk=i.getBooleanExtra("expand",false);
 if(i.getBooleanExtra("settings",false)&&Bar.running!=null&&!Bar.running.small)Bar.running.dismiss(true,null);
 }
 public void onBackPressed(){
 Bar b=Bar.running;
 if(b!=null&&!b.small&&deskPage!=null&&deskPage.getVisibility()==View.VISIBLE){
 if(b.picking||b.connected)b.virtualBack();else b.dismiss(true,null);
 }else super.onBackPressed();
 }

 static void status(boolean desk){
 Main a=visible;if(a==null)return;
 View root=a.getWindow().getDecorView();
 if(Build.VERSION.SDK_INT>=30&&root.getWindowInsetsController()!=null)
 root.getWindowInsetsController().setSystemBarsAppearance(desk?0:8,8);
 else root.setSystemUiVisibility(desk?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
 }
 final Runnable suspendDesk=()->{
   if(owner==this&&visible!=this&&!isChangingConfigurations()&&Bar.running!=null)Bar.running.background();
 };
 protected void onPause(){
 if(visible==this)visible=null;
 super.onPause();
 
 }
 protected void onStop(){
 super.onStop();
 if(deskPage!=null)deskPage.removeCallbacks(suspendDesk);
 suspendDesk.run();
 }
 protected void onResume(){super.onResume();if(Bar.running==null||Bar.running.small)setDesk(false);if(deskPage!=null)deskPage.removeCallbacks(suspendDesk);visible=this;status(Bar.running!=null&&!Bar.running.small);updateGrant();if(go!=null){go.setText("打开工作台");if(resumeDesk){resumeDesk=false;runBar();}}}
 public void onCreate(Bundle b){super.onCreate(b);
 // Let SystemUI use a stable themed card. Do not block normal screenshots or recordings.
 if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
 setTaskDescription(new ActivityManager.TaskDescription("轻叠工作台",getApplicationInfo().icon,0xff17263e));
 getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
 getWindow().setStatusBarColor(0xfff2f4fb);
 p=getSharedPreferences("desk",0);
 LinearLayout box=new LinearLayout(this);box.setOrientation(1);int d=dp(this,18);box.setPadding(d,d,d,d);box.setBackgroundColor(0xfff2f4fb);ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff2f4fb);scroll.setOnApplyWindowInsetsListener((v,w)->{v.setPadding(0,w.getSystemWindowInsetTop(),0,w.getSystemWindowInsetBottom());return w;});scroll.setFillViewport(true);scroll.addView(box);owner=this;resumeDesk=getIntent().getBooleanExtra("expand",false);
 if(Build.VERSION.SDK_INT>=30){getWindow().setDecorFitsSystemWindows(false);WindowManager.LayoutParams attrs=getWindow().getAttributes();attrs.layoutInDisplayCutoutMode=3;getWindow().setAttributes(attrs);}
 settingsPage=scroll;pages=new FrameLayout(this);deskPage=new FrameLayout(this);deskPage.setBackgroundColor(0xff14243e);
 ImageView emblem=new ImageView(this);emblem.setImageResource(getApplicationInfo().icon);
 deskPage.addView(emblem,new FrameLayout.LayoutParams(dp(this,64),dp(this,64),Gravity.CENTER));
 pages.addView(scroll,-1,-1);pages.addView(deskPage,-1,-1);deskPage.setVisibility(View.GONE);setContentView(pages);
 TextView title=pill(this,"轻叠工作台",0,0xff202945);title.setTextSize(27);title.setGravity(3);box.addView(title);
 title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
 TextView tips=pill(this,"点 ＋ 添加应用，长按 ＋ 返回首页。侧滑返回上一级，上滑回桌面，上滑停顿查看最近任务。",0,0xff596782);
 tips.setGravity(Gravity.START);tips.setTextSize(14);tips.setLineSpacing(dp(this,3),1);box.addView(tips);
 LinearLayout buttons=new LinearLayout(this);buttons.setPadding(0,dp(this,10),0,0);box.addView(buttons);go=pill(this,"",0xff344bb8,-1);buttons.addView(go,new LinearLayout.LayoutParams(0,-2,1));go.setOnClickListener(v->runBar());
 if(!Settings.canDrawOverlays(this)){
 TextView side=pill(this,"可选 · 授权收起后的悬浮侧边条",0,0xff344bb8);box.addView(side);
 side.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
 }
 TextView stop=pill(this,"关闭工作台",0xffe4e9f8,0xff35436e);stop.setMinHeight(dp(this,48));go.setMinHeight(dp(this,48));LinearLayout.LayoutParams stopLp=new LinearLayout.LayoutParams(-2,-2);stopLp.leftMargin=dp(this,12);buttons.addView(stop,stopLp);stop.setOnClickListener(v->{resumeDesk=false;if(Bar.running!=null)Bar.running.shutDown();else stopService(new Intent(this,Bar.class));Toast.makeText(this,"已关闭",0).show();});



 LinearLayout connection=section(box,"连接方式");
 LinearLayout tabs=new LinearLayout(this);tabs.setPadding(0,dp(this,4),0,dp(this,8));connection.addView(tabs);
 TextView sh=pill(this,"Shizuku",0,0),wifi=pill(this,"无线 ADB",0,0);
 tabs.addView(sh,new LinearLayout.LayoutParams(0,-2,1));
 LinearLayout.LayoutParams wifiLp=new LinearLayout.LayoutParams(0,-2,1);wifiLp.leftMargin=dp(this,8);tabs.addView(wifi,wifiLp);
 LinearLayout auth=column(),adb=column();
 connection.addView(auth);connection.addView(adb);
 TextView hint=pill(this,"先启动 Shizuku，再点下方按钮授权。",0,0xff596782);
 hint.setTextSize(14);hint.setGravity(Gravity.START);auth.addView(hint);
 grant=pill(this,"",0xffe8eeff,0xff2842ad);auth.addView(grant);
 rikka.shizuku.Shizuku.addRequestPermissionResultListener(listener);
 grant.setOnClickListener(v->{try{
   if(!rikka.shizuku.Shizuku.pingBinder()){Toast.makeText(this,"请先启动 Shizuku",1).show();return;}
   if(!Bar.allowed())rikka.shizuku.Shizuku.requestPermission(72);
   updateGrant();
 }catch(Exception ex){Toast.makeText(this,"请先安装并启动 Shizuku",1).show();}});
 if(Build.VERSION.SDK_INT>=30){
 TextView info=pill(this,"在分屏或小窗中打开开发者选项 → 无线调试。首次使用点「使用配对码配对设备」，保持配对窗口打开。",0,0xff53617b);info.setGravity(3);adb.addView(info);
 TextView settings=pill(this,"打开开发者选项",0xffdce4ff,0xff263d98);adb.addView(settings);
 settings.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}});
 LinearLayout fields=new LinearLayout(this);adb.addView(fields);fields.setPadding(0,dp(this,10),0,dp(this,8));
 EditText pairPort=field("配对端口"),pin=field("六位配对码"),port=field("连接端口（无线调试首页）");
 pin.setInputType(18);pin.setSaveEnabled(false);
 fields.addView(pairPort,new LinearLayout.LayoutParams(0,-2,1));fields.addView(pin,new LinearLayout.LayoutParams(0,-2,1));
 TextView pair=pill(this,"首次配对",0xffdce4ff,0xff263d98);adb.addView(pair);
 port.setMinHeight(dp(this,62));adb.addView(port);TextView connect=pill(this,"启动内置服务",0xff344bb8,-1);adb.addView(connect);serviceState=connect;
 TextView result=pill(this,"已配对？直接填写连接端口即可。",0,0xff53617b);adb.addView(result);
 pair.setOnClickListener(v->{String code=pin.getText().toString();pin.setText("");wire(pairPort,code,result,pair,connect);});
 connect.setOnClickListener(v->wire(port,null,result,pair,connect));
 }else tabs.setVisibility(View.GONE);
 sh.setOnClickListener(v->menu(false,sh,wifi,auth,adb));
 wifi.setOnClickListener(v->menu(true,sh,wifi,auth,adb));
 menu(Build.VERSION.SDK_INT>=30&&p.getBoolean("adbMenu",Link.alive()),sh,wifi,auth,adb);
 LinearLayout appearance=section(box,"外观与性能");
 LinearLayout row=new LinearLayout(this);appearance.addView(row);
 TextView select=pill(this,"选择壁纸",0xffdce4ff,0xff263d98);row.addView(select,new LinearLayout.LayoutParams(0,-2,1));
 select.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),7));
 TextView reset=pill(this,"默认壁纸",0,0xff35436e);row.addView(reset);
 reset.setOnClickListener(v->{p.edit().remove("wall").apply();new java.io.File(getFilesDir(),"wall.img").delete();refreshWall();});

 TextView hz=pill(this,"前台刷新率目标 · 120 Hz",0,0xff35436e);hz.setGravity(Gravity.START);appearance.addView(hz);
 option(appearance,"大圆角屏幕 · 抬高 12 dp","lift",false);
 new Options(this).build(box);
 }
 LinearLayout column(){
   LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);return layout;
 }
 LinearLayout section(LinearLayout parent,String label){
   LinearLayout card=column();int pad=dp(this,14);
   card.setPadding(pad,pad,pad,pad);
   GradientDrawable bg=new GradientDrawable();bg.setColor(-1);bg.setCornerRadius(dp(this,24));card.setBackground(bg);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(this,22);parent.addView(card,lp);
   TextView heading=pill(this,label,0,0xff202945);heading.setGravity(Gravity.START);
   heading.setTextSize(18);heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);card.addView(heading);
   return card;
 }
 void option(LinearLayout parent,String text,String key,boolean initial){
   Switch toggle=new Switch(this);toggle.setText(text);toggle.setTextColor(0xff35436e);
   toggle.setTextSize(15);toggle.setMinHeight(dp(this,56));int pad=dp(this,8);toggle.setPadding(pad,pad,pad,pad);
   toggle.setChecked(p.getBoolean(key,initial));
   toggle.setOnCheckedChangeListener((v,on)->p.edit().putBoolean(key,on).apply());
   parent.addView(toggle);
 }
 void menu(boolean wireless,TextView sh,TextView wifi,View auth,View adb){
   if(!wireless&&adb.hasFocus()){
     getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(adb.getWindowToken(),0);
     adb.clearFocus();
   }
   auth.setVisibility(wireless?View.GONE:View.VISIBLE);adb.setVisibility(wireless?View.VISIBLE:View.GONE);
   for(TextView tab:new TextView[]{sh,wifi}){
     boolean selected=(tab==wifi)==wireless;
     tab.setSelected(selected);tab.setMinHeight(dp(this,46));
     tab.setTextColor(selected?-1:0xff47557a);
     ((GradientDrawable)tab.getBackground()).setColor(selected?0xff344bb8:0xfff1f4fb);
   }
   if(!p.contains("adbMenu")||p.getBoolean("adbMenu",false)!=wireless)p.edit().putBoolean("adbMenu",wireless).apply();
   updateGrant();

 }
 void refreshWall(){if(Bar.running!=null)Bar.running.refreshWall();Toast.makeText(this,"已更新壁纸",0).show();}
 protected void onActivityResult(int id,int result,Intent data){
 super.onActivityResult(id,result,data);
 if(id!=7||result!=RESULT_OK||data==null||data.getData()==null)return;
 Uri uri=data.getData();
 new Thread(()->{
 java.io.File tmp=new java.io.File(getFilesDir(),"wall.tmp"),out=new java.io.File(getFilesDir(),"wall.img");
 try{
 try(java.io.InputStream in=getContentResolver().openInputStream(uri);
     java.io.OutputStream stream=new java.io.FileOutputStream(tmp)){
 byte[] buf=new byte[32768];int n,total=0;
 while((n=in.read(buf))!=-1){total+=n;if(total>67108864)throw new java.io.IOException();stream.write(buf,0,n);}
 }
 android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inJustDecodeBounds=true;
 android.graphics.BitmapFactory.decodeFile(tmp.getPath(),options);
 if(options.outWidth<=0||!tmp.renameTo(out))throw new java.io.IOException();
 p.edit().putString("wall",Uri.fromFile(out).toString()).apply();
 runOnUiThread(()->refreshWall());
 }catch(Exception e){tmp.delete();android.util.Log.w("DeskWall",e.getClass().getName());
 runOnUiThread(()->Toast.makeText(this,"无法读取图片，请选择 64 MB 以内的本地图片",1).show());}
 }).start();
 }
 EditText field(String hint){EditText e=new EditText(this);e.setSingleLine();e.setInputType(2);e.setHint(hint);e.setTextSize(15);return e;}
 void wire(EditText field,String code,TextView status,View a,View b){
 int number;
 try{number=Integer.parseInt(field.getText().toString());if(number<1||number>65535)throw new Exception();}catch(Exception ex){status.setText("请填写有效端口");return;}
 if(code!=null&&!code.matches("[0-9]{6}")){status.setText("请填写六位配对码");return;}
 a.setEnabled(false);b.setEnabled(false);status.setText("正在连接本机…");
 new Thread(()->{
 String msg;
 try(Wireless w=new Wireless(getApplicationContext())){
 if(code!=null)msg=w.pair("127.0.0.1",number,code)?"配对成功，请填写无线调试首页的连接端口":"配对失败，请重新获取配对码";
 else{w.activate(this,number);msg="服务已连接，可以打开工作台";}
 }catch(Throwable ex){msg=(code==null?"连接失败，请确认连接端口及配对状态":"配对失败，请确认弹窗仍在显示")+" ("+ex.getClass().getSimpleName()+")";android.util.Log.w("DeskLocal",ex.getClass().getName());}
 String text=msg;runOnUiThread(()->{if(!isDestroyed()){a.setEnabled(true);b.setEnabled(true);status.setText(text);updateGrant();}});
 }).start();
 }
}
