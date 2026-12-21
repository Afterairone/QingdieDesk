package cn.afterair.desk;

import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.graphics.*;
import android.os.*;
import android.widget.*;

final class DockController {
 final Bar bar;
 DockController(Bar bar){this.bar=bar;}
 View plusButton(){
 FrameLayout frame=new FrameLayout(bar);
 GradientDrawable border=bar.rounded(0x14000000,18);
 border.setStroke(Math.max(1,bar.dp(1)),0x77abb3c2,bar.dp(6),bar.dp(4));frame.setBackground(border);
 TextView glyph=Main.pill(bar,"＋",0,0xffeeeeef);glyph.setPadding(0,0,0,0);glyph.setTextSize(23);
 glyph.setBackground(bar.rounded(0xff34363d,100));
 int size=Math.round(bar.iconSize()*.7f);
 frame.addView(glyph,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
 bar.wirePlus(frame);return frame;
 }
 LinearLayout dock;
 void bindIcon(ImageView v,String pkg){
 v.setTag(pkg);
 try{v.setImageDrawable(bar.getPackageManager().getApplicationIcon(pkg));
 v.setContentDescription(bar.getPackageManager().getApplicationLabel(bar.getPackageManager().getApplicationInfo(pkg,0)));
 }catch(Exception e){v.setImageDrawable(null);}
 v.setOnClickListener(x->{origin(v);bar.choose(pkg);});
 v.setOnTouchListener(new Gesture(pkg,v));
 }
 void origin(View v){
   if(bar.deck==null)return;
   int[] a=new int[2],b=new int[2];v.getLocationOnScreen(a);bar.deck.getLocationOnScreen(b);
   bar.deck.origin=Math.max(0,Math.min(1,(a[0]+v.getWidth()/2f-b[0])/Math.max(1,bar.deck.getWidth())));
 }
 HorizontalScrollView scroll;
 void glass(){
   HorizontalScrollView row=scroll;
   if(row==null)return;
   row.post(()->{
     if(row!=scroll||row.getWidth()==0||!row.isAttachedToWindow())return;
     int alpha=bar.prefs.getInt("opacity",64)*255/100;
     int tint=0x26334e;
     Bitmap wall=bar.wallpaper;
     if(wall!=null&&bar.prefs.getBoolean("glass",true)){
       int[] pos=new int[2];row.getLocationOnScreen(pos);
       int sw=bar.getResources().getDisplayMetrics().widthPixels,sh=bar.getResources().getDisplayMetrics().heightPixels;
       float s=Math.max(sw/(float)wall.getWidth(),sh/(float)wall.getHeight());
       int w=Math.max(2,row.getWidth()/bar.dp(10)),h=6;
       Bitmap blur=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
       Canvas c=new Canvas(blur);
       c.scale(w/(float)row.getWidth(),h/(float)row.getHeight());
       c.translate((sw-wall.getWidth()*s)/2-pos[0],(sh-wall.getHeight()*s)/2-pos[1]);c.scale(s,s);
       c.drawBitmap(wall,0,0,new Paint(Paint.FILTER_BITMAP_FLAG));
       tint=Color.luminance(blur.getPixel(w/2,h/2))>.45f?0xffffff:0x172237;
       c.drawColor((105<<24)|tint);
       android.graphics.drawable.BitmapDrawable bg=new android.graphics.drawable.BitmapDrawable(bar.getResources(),blur);
       bg.setFilterBitmap(true);bg.setAlpha(alpha);row.setBackground(bg);
     }else row.setBackgroundColor((alpha<<24)|tint);
     if(bar.prefs.getBoolean("glass",true))Glass.wrap(row,bar);
     row.setOutlineProvider(new ViewOutlineProvider(){
       public void getOutline(View v,Outline out){out.setRoundRect(0,0,v.getWidth(),v.getHeight(),bar.dockDp(bar.prefs.getInt("radius",26)));}
     });row.setClipToOutline(true);
   });
 }
 void remove(String pkg,View icon){
   if(bar.switching||bar.animating||bar.picking||pkg.equals(bar.active))return;
   if(bar.workspace.second!=null)bar.workspace.end();bar.feedback();bar.order.remove(pkg);bar.saveSlots();
   if(bar.deck!=null)bar.deck.drop(pkg);
   IBinder bridge=bar.bridge;
   if(bridge!=null)bar.jobs.execute(()->{Parcel q=Parcel.obtain();q.writeString(pkg);bar.send(bridge,42,q);});
   ViewGroup parent=(ViewGroup)icon.getParent();
   icon.animate().translationY(-bar.dp(36)).alpha(0).scaleX(.4f).scaleY(.4f).setDuration(190).setInterpolator(Workspace.SPRING)
     .withEndAction(()->{parent.removeView(icon);glass();}).start();
 }
 class Gesture implements View.OnTouchListener{
   final String pkg;final View icon;
   float x,y;int start;boolean held,moved;
   Gesture(String pkg,View icon){this.pkg=pkg;this.icon=icon;}
   final Runnable hold=this::holdIcon;
   void holdIcon(){held=true;bar.feedback();bar.workspace.preview(pkg,icon);}
   public boolean onTouch(View v,MotionEvent e){
     int action=e.getActionMasked();
     float dx=e.getRawX()-x,dy=e.getRawY()-y;
     if(action==0){
       x=e.getRawX();y=e.getRawY();start=scroll.getScrollX();held=moved=false;
       v.getParent().requestDisallowInterceptTouchEvent(true);
       v.postDelayed(hold,ViewConfiguration.getLongPressTimeout());return true;
     }
     if(Math.hypot(dx,dy)>ViewConfiguration.get(bar).getScaledTouchSlop()){moved=true;v.removeCallbacks(hold);bar.workspace.hidePreview();}
     if(action==2){
       if(held){
         int[] pos=new int[2];scroll.getLocationOnScreen(pos);
         float local=e.getRawX()-pos[0];
         int edge=bar.dp(24);
         if(local<edge||local>scroll.getWidth()-edge)scroll.scrollBy(local<edge?-bar.dp(4):bar.dp(4),0);
         v.setTranslationX(dx+scroll.getScrollX()-start);v.setElevation(bar.dp(6));
       }
       else if(moved&&Math.abs(dx)>Math.abs(dy))scroll.scrollTo(start-(int)dx,0);
       else if(dy<0)v.setTranslationY(Math.max(-bar.dp(18),dy*.3f));
       return true;
     }
     if(action!=1&&action!=3)return true;
     bar.workspace.hidePreview();v.removeCallbacks(hold);v.setTranslationX(0);v.setTranslationY(0);v.setElevation(0);
     if(action==3||!pkg.equals(v.getTag())||bar.closed)return true;
     if(held||e.getEventTime()-e.getDownTime()>=ViewConfiguration.getLongPressTimeout()){
       if(!held||!moved)return true;
       int slot=bar.dockSlotSize()+bar.dockDp(bar.prefs.getInt("gap",6))*2;
       int from=dock.indexOfChild(v);
       int to=Math.max(0,Math.min(dock.getChildCount()-2,from+Math.round((dx+scroll.getScrollX()-start)/slot)));
       Object other=dock.getChildAt(to).getTag();
       if(other!=null&&!pkg.equals(other)&&bar.order.contains(other)&&bar.order.contains(pkg)){
         int dest=bar.order.indexOf(other);bar.order.remove(pkg);bar.order.add(dest,pkg);
         bar.saveSlots();cycleOrder.clear();dock.removeView(v);dock.addView(v,to);
         float offset=dx+scroll.getScrollX()-start-(to-from)*slot;
         v.setTranslationX(Math.max(-slot,Math.min(slot,offset)));
         v.animate().translationX(0).setDuration(240).setInterpolator(Workspace.SPRING).start();bar.feedback();
       }
     }else if(!moved)v.performClick();
     else if(-dy>bar.dp(38)&&-dy>Math.abs(dx))remove(pkg,v);
     return true;
   }
 }
 java.util.ArrayList<String> cycleOrder=new java.util.ArrayList<>();
 void cycle(int step){
   if(bar.order.size()<2)return;
   if(cycleOrder.size()!=bar.order.size()||!cycleOrder.containsAll(bar.order))cycleOrder=new java.util.ArrayList<>(bar.order);
   int n=cycleOrder.size();bar.choose(cycleOrder.get((cycleOrder.indexOf(bar.active)+step+n)%n));
 }
 void swap(String pkg,String previous){
 if(!bar.picking&&!bar.small&&dock!=null&&!previous.equals(pkg)){
 for(int i=0;i<dock.getChildCount();i++){
 View item=dock.getChildAt(i);
 if(pkg.equals(item.getTag())&&item instanceof ImageView){bindIcon((ImageView)item,previous);break;}
 }
 }
 }
 void addTo(FrameLayout layer){
 scroll=new HorizontalScrollView(bar);scroll.setHorizontalScrollBarEnabled(false);
 dock=new LinearLayout(bar);dock.setGravity(Gravity.CENTER_VERTICAL);scroll.addView(dock);
 int n=bar.dockSlotSize(),gap=bar.dockDp(bar.prefs.getInt("gap",6));
 int inset=n-bar.iconSize(),start=inset/2,end=inset-start;
 for(String pkg:bar.order){
 if(pkg.equals(bar.active))continue;
 ImageView item=new ImageView(bar);
 item.setPadding(start,start,end,end);
 bindIcon(item,pkg);
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(n,n);lp.setMargins(gap,0,gap,0);dock.addView(item,lp);
 }
 LinearLayout.LayoutParams last=new LinearLayout.LayoutParams(n,n);last.setMargins(gap,0,gap,0);dock.addView(plusButton(),last);
 FrameLayout.LayoutParams row=new FrameLayout.LayoutParams(-2,n,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
 row.bottomMargin=bar.dockDp(5);
 FrameLayout strip=new FrameLayout(bar);
 FrameLayout.LayoutParams stripBounds=new FrameLayout.LayoutParams(-1,n+bar.dockDp(5),Gravity.BOTTOM);
 stripBounds.leftMargin=stripBounds.rightMargin=bar.dp(6);
 // A horizontal fling may cycle only when it started outside an app icon.
 strip.setOnTouchListener(new View.OnTouchListener(){
   float downX,downY;
   public boolean onTouch(View v,MotionEvent e){
     if(e.getActionMasked()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();}
     if(e.getActionMasked()==MotionEvent.ACTION_UP&&!bar.picking){
       float dx=e.getX()-downX;
       if(Math.abs(dx)>bar.dp(40)&&Math.abs(dx)>Math.abs(e.getY()-downY)&&e.getEventTime()-e.getDownTime()<320)cycle(dx<0?1:-1);
     }
     return true;
   }
 });
 layer.addView(strip,stripBounds);strip.addView(scroll,row);glass();
 if(bar.picking){
 scroll.post(()->scroll.fullScroll(View.FOCUS_RIGHT));
 }
 }
}
