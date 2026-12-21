package cn.afterair.desk;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Options {
 final Main a;
 final SharedPreferences p;
 Options(Main a){this.a=a;p=a.p;}
 TextView button(LinearLayout parent,String label,Runnable action){
   TextView b=Main.pill(a,label,0xffeaf0ff,0xff263d98);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
   lp.topMargin=Main.dp(a,10);parent.addView(b,lp);
   b.setOnClickListener(v->action.run());return b;
 }
 void note(LinearLayout box,String text){
   TextView n=Main.pill(a,text,0,0xff53617b);n.setGravity(Gravity.START);n.setTextSize(14);box.addView(n);
 }
 void build(LinearLayout root){
   LinearLayout gestures=a.section(root,"底栏与手势");
   note(gestures,"轻点图标切换，长按预览已保留的窗口，拖动排序，上滑移出工作台。横拖图标滚动底栏，在底栏两侧空白处轻扫切换。");
   a.option(gestures,"触感反馈","haptic",true);
   a.option(gestures,"液态玻璃底栏","glass",true);
   button(gestures,"调整底栏外观",this::style);
   LinearLayout apps=a.section(root,"应用与窗口");
   note(apps,"点工作台顶部绿色按钮，再选另一个应用分屏。拖动分隔条调整大小，长按分屏按钮切换方向，再点一次退出。");
   if(android.os.Build.VERSION.SDK_INT>=33)button(apps,"添加控制中心磁贴",()->{
     try{
       a.getSystemService(android.app.StatusBarManager.class).requestAddTileService(new ComponentName(a,DeskTile.class),"轻叠工作台",
         android.graphics.drawable.Icon.createWithResource(a,a.getResources().getIdentifier("tile","drawable",a.getPackageName())),
         a.getMainExecutor(),result->Toast.makeText(a,result==2?"已添加":result==1?"已在控制中心":"可在控制中心编辑磁贴",0).show());
     }catch(Exception ignored){Toast.makeText(a,"请在控制中心编辑磁贴",0).show();}
   });
   note(apps,"自动恢复上次的排列和当前应用。组合按列表顺序打开，最后一个留在前台。长按组合可删除。");
   button(apps,"应用显示、键盘与后台暂停",()->pick(false));
   a.option(apps,"自动识别横屏应用","rotate",true);
   a.option(apps,"微信 · 检测重复标题栏","header",true);
   button(apps,"新建应用组合",()->pick(true));
   groups=a.column();apps.addView(groups);refresh();
   LinearLayout perf=a.section(root,"性能监测");
   a.option(perf,"静置时允许系统调整刷新率","adaptive",true);
   a.option(perf,"在工作台顶部显示实时数据","monitor",false);
   note(perf,"开启后查看应用画面提交帧率、平均帧间隔和工作台内存。点顶部数据可恢复异常画面。");
   button(perf,"查看最近一次采样",()->new AlertDialog.Builder(a).setTitle("性能采样")
     .setMessage(p.getString("report","开启实时数据后进入工作台，滑动应用页面进行采样。"))
     .setPositiveButton("确定",null).show());
 }
 LinearLayout groups;
 void refresh(){
   groups.removeAllViews();
   for(String name:new TreeSet<>(p.getStringSet("groups",Collections.emptySet()))){
     String packages=p.getString("group."+name,"");
     button(groups,"打开 · "+name,()->{
       ArrayList<String> list=new ArrayList<>();
       for(String pkg:packages.split(","))if(a.getPackageManager().getLaunchIntentForPackage(pkg)!=null)list.add(pkg);
       if(list.isEmpty()){Toast.makeText(a,"组合中的应用已卸载",0).show();return;}
       a.startForegroundService(new Intent(a,Bar.class).putStringArrayListExtra("group",list));
     }).setOnLongClickListener(v->{
       new AlertDialog.Builder(a).setMessage("删除组合「"+name+"」？").setNegativeButton("取消",null)
       .setPositiveButton("删除",(d,w)->{
         Set<String> set=new HashSet<>(p.getStringSet("groups",Collections.emptySet()));set.remove(name);
         p.edit().putStringSet("groups",set).remove("group."+name).apply();refresh();
       }).show();return true;
     });
   }
 }
 void save(List<String> items){
   EditText title=new EditText(a);title.setHint("输入组合名称");title.setSingleLine();title.requestFocus();
   new AlertDialog.Builder(a).setTitle("保存组合").setView(title).setNegativeButton("取消",null)
   .setPositiveButton("保存",(d,w)->{
     String name=title.getText().toString().trim();
     Set<String> set=new HashSet<>(p.getStringSet("groups",Collections.emptySet()));
     if(name.isEmpty()||!set.add(name)){Toast.makeText(a,"名称为空或已存在",0).show();return;}
     p.edit().putStringSet("groups",set).putString("group."+name,String.join(",",items)).apply();refresh();
   }).show();
 }
 void pick(boolean group){
   PackageManager pm=a.getPackageManager();
   new Thread(()->{
     Map<String,String> labels=new HashMap<>();
     for(ResolveInfo info:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
       String pkg=info.activityInfo.packageName;
       if(!pkg.equals(a.getPackageName())&&!Bar.systemOnly(pkg))labels.put(pkg,info.loadLabel(pm).toString());
     }
     ArrayList<String> packages=new ArrayList<>(labels.keySet());
     java.text.Collator collator=java.text.Collator.getInstance(Locale.CHINA);
     packages.sort((x,y)->collator.compare(labels.get(x),labels.get(y)));
     String[] names=new String[packages.size()];
     for(int i=0;i<names.length;i++)names[i]=labels.get(packages.get(i));
     a.runOnUiThread(()->{
       if(a.isDestroyed()||a.isFinishing())return;
       AlertDialog.Builder b=new AlertDialog.Builder(a).setNegativeButton("取消",null);
       if(!group)b.setTitle("选择应用").setItems(names,(d,i)->profile(packages.get(i),names[i]));
       else{
         boolean[] checked=new boolean[names.length];
         b.setTitle("选择组合应用").setMultiChoiceItems(names,checked,(d,i,on)->checked[i]=on)
           .setPositiveButton("下一步",(d,w)->{
             List<String> list=new ArrayList<>();
             for(int i=0;i<names.length;i++)if(checked[i])list.add(packages.get(i));
             if(!list.isEmpty())save(list);
           });
       }
       b.show();
     });
   }).start();
 }
 SeekBar slider(LinearLayout box,String label,int min,int max,int value){
   TextView t=Main.pill(a,"",0,0xff344bb8);box.addView(t);
   SeekBar s=new SeekBar(a);s.setMin(min);s.setMax(max);s.setProgress(value);
   t.setText(label+"  "+value);
   s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
     public void onProgressChanged(SeekBar v,int n,boolean user){t.setText(label+"  "+n);}
     public void onStartTrackingTouch(SeekBar v){}
     public void onStopTrackingTouch(SeekBar v){}
   });
   box.addView(s);return s;
 }
 AlertDialog.Builder form(String name,LinearLayout box){
   int pad=Main.dp(a,18);box.setPadding(pad,pad,pad,pad);
   ScrollView scroll=new ScrollView(a);scroll.addView(box);
   return new AlertDialog.Builder(a).setTitle(name).setView(scroll).setNegativeButton("取消",null);
 }
 void style(){
   LinearLayout box=a.column();
   SeekBar size=slider(box,"图标大小",36,72,p.getInt("size",56));
   SeekBar gap=slider(box,"单侧间距",2,16,p.getInt("gap",6));
   SeekBar alpha=slider(box,"背景不透明度 %",0,100,p.getInt("opacity",64));
   SeekBar radius=slider(box,"圆角",0,40,p.getInt("radius",26));
   form("底栏外观",box).setPositiveButton("保存",(d,w)->p.edit().putInt("size",size.getProgress())
     .putInt("gap",gap.getProgress()).putInt("opacity",alpha.getProgress()).putInt("radius",radius.getProgress()).apply()).show();
 }
 static boolean video(android.content.Context context,String pkg){
   if(pkg.matches("tv[.]danmaku[.]bili.*|com[.]bilibili[.](app[.]in|app[.]blue|app[.]hd)|com[.](hunantv[.]imgo[.]activity|ss[.]android[.]article[.]video|kuaishou[.]nebula|qiyi[.]video.*|google[.]android[.]videos|xiaomi[.]video|miui[.]video|bbl[.]video)|com[.](ss[.]android[.]ugc[.]aweme.*|google[.]android[.]youtube|tencent[.]qqlive|qiyi[.]video.*|youku[.]phone|smile[.]gifmaker|mxtech[.]videoplayer.*)|org[.]videolan[.]vlc"))return true;
   try{return context.getPackageManager().getApplicationInfo(pkg,0).category==ApplicationInfo.CATEGORY_VIDEO;}catch(Exception ignored){return false;}
 }
 void profile(String pkg,String label){
   LinearLayout box=a.column();note(box,"仅影响工作台。窗口内键盘不可用时会回退到手机底部。开启后台暂停后，切走时将暂停媒体会话并暂时关闭该应用的虚拟屏显示。");
   Spinner ratio=new Spinner(a);
   ratio.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,new String[]{"自动适配","竖屏 9∶16","竖屏 9∶20","横屏 16∶9"}));
   ratio.setSelection(p.getInt("ratio."+pkg,0));box.addView(ratio);
   int base=a.getResources().getDisplayMetrics().densityDpi;
   SeekBar dpi=slider(box,"显示密度 DPI",base/2,base*3/2,p.getInt("dpi."+pkg,base));
   SeekBar top=slider(box,"顶部留白 dp",0,60,p.getInt("top."+pkg,0));
   Switch ime=new Switch(a);ime.setText("键盘从手机底部弹出");ime.setChecked(p.getBoolean("phone."+pkg,false));box.addView(ime);
   Switch pause=new Switch(a);pause.setText("进入后台暂停视频");pause.setMinHeight(Main.dp(a,48));
   pause.setChecked(p.getBoolean("pause."+pkg,video(a,pkg)));box.addView(pause);
   form(label,box).setNeutralButton("恢复默认",(d,w)->p.edit().remove("dpi."+pkg).remove("top."+pkg).remove("ratio."+pkg).remove("phone."+pkg).remove("pause."+pkg).apply())
     .setPositiveButton("保存",(d,w)->p.edit().putInt("ratio."+pkg,ratio.getSelectedItemPosition()).putInt("dpi."+pkg,dpi.getProgress())
     .putInt("top."+pkg,top.getProgress()).putBoolean("phone."+pkg,ime.isChecked()).putBoolean("pause."+pkg,pause.isChecked()).apply()).show();
 }
}
