package cn.afterair.desk;
import android.graphics.Matrix;
import android.os.*;
import android.view.*;
import java.util.ArrayDeque;
import java.util.List;

// Only the current switch epoch may send touch events to the active display.
final class InputRouter implements View.OnTouchListener {
 final Bar bar;
 final Matrix touchToBuffer=new Matrix();
 boolean acceptingTouch,awaitingFrame;
 long lastInput;
 InputRouter(Bar bar){this.bar=bar;}
 long inputEpoch;
 boolean imeVisible,restoreImeFocus,imeClosing;
 final ArrayDeque<MotionEvent> imeTouches=new ArrayDeque<>();
 float imeX,imeY;
 long imeEpoch;
 final Runnable finishImeHide=()->finishIme(true);
 void finishIme(boolean deliver){
   bar.ui.removeCallbacks(finishImeHide);
   imeClosing=false;
   boolean valid=deliver&&imeEpoch==inputEpoch&&bar.connected&&!bar.leaving&&!bar.closed&&!bar.small&&!bar.picking&&!bar.switching&&bar.bridge!=null;
   if(valid&&!imeTouches.isEmpty()){
     restoreImeFocus=true;
     android.util.Log.d("DeskIme","released pending touch");
   }
   while(!imeTouches.isEmpty()){
     MotionEvent event=imeTouches.remove();
     if(valid)sendTouch(event);
     event.recycle();
   }
 }
 void beginImeHide(){
   if(!bar.connected||bar.small||bar.picking||bar.leaving||imeClosing)return;
   restoreImeFocus=true;imeClosing=true;imeEpoch=inputEpoch;
   // Some ROMs omit onEnd for a cancelled or remote IME animation.
   bar.ui.postDelayed(finishImeHide,230);
 }
 void observeIme(WindowInsets insets){
   if(Build.VERSION.SDK_INT<30)return;
   boolean visible=insets.isVisible(WindowInsets.Type.ime());
   if(imeVisible&&!visible)beginImeHide();
   if(visible&&imeClosing)finishIme(true);
   imeVisible=visible;
 }
 void trackKeyboard(View root){
   if(Build.VERSION.SDK_INT<30)return;
   root.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(
       WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE){
     int height;
     WindowInsetsAnimation closing;
     public WindowInsets onProgress(WindowInsets insets,List<WindowInsetsAnimation> animations){
       if(root!=bar.host)return insets;
       int current=insets.getInsets(WindowInsets.Type.ime()).bottom;
       for(WindowInsetsAnimation animation:animations){
         if((animation.getTypeMask()&WindowInsets.Type.ime())==0)continue;
         if(current<height){
           closing=animation;
           beginImeHide();
         }
       }
       height=current;
       return insets;
     }
     public void onEnd(WindowInsetsAnimation animation){
       if(root==bar.host&&closing==animation){
         closing=null;
         finishIme(true);
       }
     }
   });
 }

 void openInput(){
   if(!awaitingFrame)return;
   awaitingFrame=false;
   
   if(bar.queuedApp==null)flushInput();else discardInput();
 }
 final ArrayDeque<MotionEvent> pendingInput=new ArrayDeque<>();
 void discardInput(){
   acceptingTouch=false;
   while(!pendingInput.isEmpty())pendingInput.remove().recycle();
 }
 void forwardTouch(MotionEvent e){
   int action=e.getActionMasked();
   if(imeClosing){
     if(action==MotionEvent.ACTION_DOWN){
       imeX=e.getX();imeY=e.getY();
     }
     if(action==MotionEvent.ACTION_CANCEL||e.getPointerCount()>1||
         (action==MotionEvent.ACTION_MOVE&&Math.hypot(e.getX()-imeX,e.getY()-imeY)>bar.dp(6))){
       finishIme(true);
     }else if(action==MotionEvent.ACTION_DOWN||!imeTouches.isEmpty()){
       if(action!=MotionEvent.ACTION_MOVE)imeTouches.add(MotionEvent.obtain(e));
       return;
     }
   }
   sendTouch(e);
 }
 void sendTouch(MotionEvent e){
   Parcel q=Parcel.obtain();
   try{
     q.writeLong(inputEpoch);
     boolean restore=restoreImeFocus&&e.getActionMasked()==MotionEvent.ACTION_DOWN;
     q.writeInt(restore?1:0);
     MotionEvent mapped=MotionEvent.obtain(e);
     try{mapped.transform(touchToBuffer);mapped.writeToParcel(q,0);}finally{mapped.recycle();}
     if(bar.bridge.transact(32,q,null,IBinder.FLAG_ONEWAY)&&restore)restoreImeFocus=false;
   }
   catch(Exception ignored){}finally{q.recycle();}
 }
 void flushInput(){
   if(pendingInput.isEmpty())return;
   if(bar.leaving||bar.bridge==null||SystemClock.uptimeMillis()-pendingInput.peek().getDownTime()>550){
     discardInput();return;
   }
   while(!pendingInput.isEmpty()){
     MotionEvent event=pendingInput.remove();
     forwardTouch(event);event.recycle();
   }
 }
 public boolean onTouch(View v,MotionEvent e){
   if(!bar.connected||bar.bridge==null||bar.leaving)return true;
   if(bar.workspace.touch(e))return true;
   int action=e.getActionMasked();
   if(action==MotionEvent.ACTION_DOWN){
     if(bar.animating&&!bar.switching&&!awaitingFrame&&bar.deck!=null)bar.deck.complete();
     if(!bar.switching&&!awaitingFrame&&bar.screen!=null&&!bar.screen.bounds.contains((int)e.getX(),(int)e.getY())){acceptingTouch=false;return true;}
     lastInput=SystemClock.uptimeMillis();
     v.requestUnbufferedDispatch(e);
     if(!bar.switching&&!awaitingFrame)discardInput();
     if(Main.owner!=null&&!bar.picking)Main.owner.inputToApp(true);
     acceptingTouch=(!bar.switching||bar.openingApp)&&bar.queuedApp==null;
   }
   if(!acceptingTouch)return true;
   if(bar.switching||awaitingFrame){
     if(pendingInput.size()>=64){discardInput();return true;}
     pendingInput.add(MotionEvent.obtain(e));
   }else{
     forwardTouch(e);
   }
   if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){acceptingTouch=false;bar.scheduleHeader(265);}
   return true;
 }
}
