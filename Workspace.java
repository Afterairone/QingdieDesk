package cn.afterair.desk;
import android.os.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class Workspace {
 final Bar b;
 PaneDeck.Pane second,preview;
 boolean waiting,side,secondaryTouch,secondaryFocus;
 float fraction=.5f;
 View divider;
 TextView button;
 final Rect a=new Rect(),z=new Rect();
 Workspace(Bar bar){b=bar;}
 static final android.animation.TimeInterpolator SPRING=t->{
   if(t>=1)return 1;
   double x=t*8;
   return (float)(1-Math.exp(-.78*x)*(Math.cos(.86*x)+.907*Math.sin(.86*x)));
 };
 void mount(FrameLayout layer){
   button=Main.pill(b,"",0,-1);
   button.setIncludeFontPadding(false);button.setTextSize(16);button.setPadding(0,0,0,0);
   button.setContentDescription("双应用分屏，长按切换方向");
   button.setOnClickListener(v->toggle());
   button.setOnLongClickListener(v->{if(second!=null){side=!side;fraction=.5f;layout(true);b.feedback();}return true;});
   FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(b.dp(44),b.dp(30),Gravity.RIGHT|Gravity.TOP);
   p.rightMargin=Math.max(b.dp(5),b.corner/3)+b.dp(88);
   FrameLayout target=new FrameLayout(b);
   target.addView(button,new FrameLayout.LayoutParams(b.dp(19),b.dp(19),Gravity.CENTER));
   target.setOnClickListener(v->button.performClick());
   target.setOnLongClickListener(v->button.performLongClick());
   layer.addView(target,p);label();
 }
 void label(){
   if(button==null)return;
   button.setText(second!=null?"▣":waiting?"×":"◫");
   button.setTextColor(0xff12382f);
   button.setBackground(b.rounded(waiting?0xffbaeade:0xff69dda8,14));
   button.setContentDescription(second!=null?"退出分屏，长按切换方向":waiting?"取消分屏":"双应用分屏");
 }
 boolean ready(){return b.screen!=null&&b.connected&&!b.switching&&!b.animating&&!b.input.awaitingFrame&&!b.leaving&&!b.picking;}
 void toggle(){
   if(!ready())return;
   b.feedback();hidePreview();
   if(second!=null||waiting){end();return;}
   waiting=true;label();
   Toast.makeText(b,"点底栏图标或 ＋ 选择第二个应用",Toast.LENGTH_SHORT).show();
 }
 void before(String pkg){
   hidePreview();
   if(second!=null)end();
   if(waiting&&b.screen!=null&&!pkg.equals(b.showing)){
     second=b.screen;waiting=false;side=b.deck.getWidth()>b.deck.getHeight();fraction=.5f;
     label();
   }
 }
 void finish(){
   if(second!=null){
     if(!b.deck.panes.containsValue(second)||second==b.screen){end();return;}
     if(divider==null){
       divider=new FrameLayout(b);
       View grip=new View(b);grip.setBackground(b.rounded(0xeef1f5ff,5));
       ((FrameLayout)divider).addView(grip);
       divider.setContentDescription("拖动调整分屏比例");
       divider.setOnTouchListener((v,e)->{
         int[] pos=new int[2];b.liveFrame.getLocationOnScreen(pos);
         if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
           float r=side?(e.getRawX()-pos[0])/b.deck.getWidth():(e.getRawY()-pos[1])/b.deck.getHeight();
           fraction=Math.max(.28f,Math.min(.72f,r));layout(false);
         }else if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)layout(true);
         return true;
       });
       b.liveFrame.addView(divider);
     }
     layout(true);
   }else if(b.screen!=null&&b.screen.dirty)layout(true);
 }
 void end(){
   waiting=false;hidePreview();
   PaneDeck.Pane old=second;second=null;secondaryTouch=secondaryFocus=false;label();
   if(divider!=null){if(divider.getParent()!=null)((ViewGroup)divider.getParent()).removeView(divider);divider=null;}
   if(old!=null&&b.deck!=null&&b.screen!=null&&b.screen!=old){
     Rect full=new Rect(0,0,b.deck.getWidth(),b.deck.getHeight());
     fit(old,full,true,false);fit(b.screen,full,true,true);b.mapTouch(b.screen);
     if(b.prefs.getBoolean("pause."+old.pkg,Options.video(b,old.pkg)))command(46,old);
   }
 }
 void clear(){
   waiting=secondaryFocus=secondaryTouch=false;second=preview=null;divider=button=null;
 }
 void orientation(String pkg,int value){
   if(b.deck==null||!b.prefs.getBoolean("rotate",true)||b.prefs.getInt("ratio."+pkg,0)!=0)return;
   PaneDeck.Pane pane=b.deck.panes.get(pkg);
   if(pane==null)return;
   int mode=value==0||value==6||value==8||value==11?3:value==1||value==7||value==9||value==12?1:0;
   if(mode==0||pane.request==mode)return;
   pane.request=mode;pane.dirty=true;
   if(ready()&&(pane==b.screen||pane==second))layout(true);
 }
 void layout(boolean commit){
   if(b.deck==null||b.screen==null)return;
   int w=b.deck.getWidth(),h=b.deck.getHeight();
   if(w<=0||h<=0)return;
   a.set(0,0,w,h);z.set(a);
   if(second!=null&&divider!=null){
     int point=Math.round((side?w:h)*fraction),gap=b.dp(4),hit=b.dp(24);
     if(side){z.right=point-gap;a.left=point+gap;}else{z.bottom=point-gap;a.top=point+gap;}
     FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(side?hit:w,side?h:hit);
     if(side)lp.leftMargin=point-hit/2;else lp.topMargin=point-hit/2;
     divider.setLayoutParams(lp);
     ((FrameLayout)divider).getChildAt(0).setLayoutParams(new FrameLayout.LayoutParams(b.dp(side?3:38),b.dp(side?38:3),Gravity.CENTER));
     fit(second,z,commit,true);
   }
   fit(b.screen,a,commit,true);b.mapTouch(b.screen);
 }
 void command(int op,PaneDeck.Pane pane){
   IBinder bridge=b.bridge;int gen=b.generation;
   Parcel q=Parcel.obtain();q.writeString(pane.pkg);
   if(op==43){q.writeInt(pane.bufferWidth);q.writeInt(pane.bufferHeight);q.writeInt(pane.density());
     boolean direct=b.deck.direct!=null;
     q.writeInt(direct?1:0);if(direct)pane.surface.writeToParcel(q,0);}
   b.jobs.execute(()->{
     if(gen!=b.generation){q.recycle();return;}
     String err=b.send(bridge,op,q);
     if(err!=null&&op==43)b.ui.post(()->{
       if(gen==b.generation&&pane==second){end();Toast.makeText(b,"系统未保留第二个窗口",0).show();}
     });
   });
 }
 void fit(PaneDeck.Pane p,Rect area,boolean commit,boolean visible){
   int oldW=p.bufferWidth,oldH=p.bufferHeight;
   p.geometry(area.width(),area.height());p.bounds.offset(area.left,area.top);
   if(p.bufferHeight>4096){
     p.bufferWidth=Math.round(p.bufferWidth*4096f/p.bufferHeight);p.bufferHeight=4096;
   }
   if(!commit){p.bufferWidth=oldW;p.bufferHeight=oldH;}
   else{
     p.dirty=false;
     if(p.getSurfaceTexture()!=null)p.getSurfaceTexture().setDefaultBufferSize(p.bufferWidth,p.bufferHeight);
     boolean changed=oldW!=p.bufferWidth||oldH!=p.bufferHeight;
     if(changed&&b.deck.direct!=null)b.deck.direct.rebuild(p);
     if(changed||p==second)command(43,p);
   }
   place(p,p.bounds,visible,visible);
 }
 void place(PaneDeck.Pane p,Rect dest,boolean visible,boolean top){
   if(b.deck.direct!=null){b.deck.direct.place(p,dest,visible,top);return;}
   Matrix m=new Matrix();m.setRectToRect(new RectF(0,0,b.deck.getWidth(),b.deck.getHeight()),new RectF(dest),Matrix.ScaleToFit.FILL);
   p.setTransform(m);p.setAlpha(visible?1f:0f);if(top)p.bringToFront();
 }
 boolean touch(MotionEvent e){
   if(second==null||divider==null)return false;
   if(e.getActionMasked()==0){
     secondaryTouch=second.bounds.contains((int)e.getX(),(int)e.getY());secondaryFocus=secondaryTouch;
   }
   if(!secondaryTouch)return false;
   Rect r=second.bounds;Matrix m=new Matrix();m.setTranslate(-r.left,-r.top);
   m.postScale(second.bufferWidth/(float)r.width(),second.bufferHeight/(float)r.height());
   MotionEvent copy=MotionEvent.obtain(e);Parcel q=Parcel.obtain();
   try{copy.transform(m);q.writeString(second.pkg);copy.writeToParcel(q,0);b.bridge.transact(44,q,null,IBinder.FLAG_ONEWAY);}
   catch(Exception ignored){}finally{copy.recycle();q.recycle();}
   return true;
 }
 void preview(String pkg,View icon){
   if(!ready()||second!=null||waiting||!icon.isAttachedToWindow()||b.deck==null)return;
   PaneDeck.Pane p=b.deck.panes.get(pkg);
   if(p==null||!p.hasFrame||p==b.screen||p.surface==null||!p.surface.isValid()){
     Toast.makeText(b,"应用窗口未保留，可继续拖动排序",0).show();return;
   }
   int[] pos=new int[2],base=new int[2];icon.getLocationOnScreen(pos);b.deck.getLocationOnScreen(base);
   int w=b.deck.getWidth(),h=b.deck.getHeight();
   float scale=Math.min(w*.46f/p.bufferWidth,h*.44f/p.bufferHeight);
   int pw=Math.round(p.bufferWidth*scale),ph=Math.round(p.bufferHeight*scale);
   int x=Math.max(0,Math.min(w-pw,pos[0]-base[0]+icon.getWidth()/2-pw/2));
   preview=p;place(p,new Rect(x,h-ph-b.dp(10),x+pw,h-b.dp(10)),true,true);
 }
 void hidePreview(){if(preview!=null&&b.deck!=null)place(preview,preview.bounds,false,false);preview=null;}
}
