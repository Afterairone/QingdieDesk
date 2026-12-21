package cn.afterair.desk;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

final class Monitor {
 final Bar bar;
 TextView view;
 String report;
 boolean busy;
 Monitor(Bar bar){this.bar=bar;}
 void stop(){
   bar.ui.removeCallbacks(tick);view=null;
   if(report!=null){bar.prefs.edit().putString("report",report).apply();report=null;}
 }
 void changed(){if(view!=null)view.setText("正在采样");}
 void mount(FrameLayout layer){
   stop();if(!bar.prefs.getBoolean("monitor",false))return;
   view=Main.pill(bar,"正在采样",0x99000000,-1);
   view.setPadding(bar.dp(6),0,bar.dp(6),0);view.setTextSize(11);view.setSingleLine();
   view.setOnClickListener(v->bar.rebind(bar.showing,bar.frameTicket));
   FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,bar.dp(27));lp.leftMargin=bar.dp(14);
   view.setMaxWidth(bar.getResources().getDisplayMetrics().widthPixels-bar.dp(155));
   layer.addView(view,lp);bar.ui.postDelayed(tick,1100);
 }
 final Runnable tick=new Runnable(){
   public void run(){
     if(view==null||!view.isAttachedToWindow()||bar.small||bar.closed)return;
     bar.ui.postDelayed(this,2000);
     if(busy||bar.picking||bar.screen==null||bar.switching||bar.bridge==null)return;
     PaneDeck.Pane pane=bar.screen;IBinder bridge=bar.bridge;busy=true;
     new Thread(()->{
       Parcel q=Parcel.obtain(),r=Parcel.obtain();
       String result="帧率不可用";
       try{
         q.writeInt(pane.layerId);
         if(pane.layerId>0&&bridge.transact(41,q,r,0))result=r.readString();
       }catch(Exception ignored){}finally{q.recycle();r.recycle();}
       String value=result+" · "+Debug.getPss()/1024+" MB";
       bar.ui.post(()->{
         busy=false;
         if(view==null||pane!=bar.screen)return;
         view.setText(value);
         report=pane.pkg+"\n"+new java.util.Date()+"\n"+value+"\n内存为工作台进程 PSS";
       });
     },"Desk monitor").start();
   }
 };
 static String sample(int id){
   try{
     String layer=null;
     java.util.regex.Pattern pattern=java.util.regex.Pattern.compile("\\[BBQ\\] Desk pane "+id+"#\\d+#\\d+");
     for(String line:read("--list")){
       java.util.regex.Matcher m=pattern.matcher(line);
       if(m.find())layer=m.group();
     }
     if(layer==null)return "图层数据不可用";
     long first=0,last=0;int count=0;
     for(String line:read("--latency",layer)){
       String[] col=line.trim().split("\\s+");
       if(col.length!=3)continue;
       long t=Long.parseLong(col[1]);
       if(t<=last||t>=Long.MAX_VALUE/2)continue;
       if(count++==0)first=t;last=t;
     }
     if(count<2)return "等待画面更新";
     if(System.nanoTime()-last>1500000000L)return "画面静止";
     double ms=(last-first)/1e6/(count-1);
     return String.format(Locale.ROOT,"%.1f FPS · %.2f ms",1000/ms,ms);
   }catch(Exception e){return "采样不可用";}
 }
 static List<String> read(String... args)throws IOException{
   ArrayList<String> cmd=new ArrayList<>(Arrays.asList("/system/bin/dumpsys","-t","1","SurfaceFlinger"));
   Collections.addAll(cmd,args);
   java.lang.Process proc=new ProcessBuilder(cmd).start();
   List<String> lines=new ArrayList<>();
   try(BufferedReader r=new BufferedReader(new InputStreamReader(proc.getInputStream()))){
     String s;while((s=r.readLine())!=null)lines.add(s);
   }finally{proc.destroy();}
   return lines;
 }
}
