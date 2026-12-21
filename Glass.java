package cn.afterair.desk;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;

final class Glass extends Drawable {
 final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 final Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG);
 final Drawable base;
 final Bar bar;
 final float radius,stroke;
 final RectF frame=new RectF();
 final float[] mesh=new float[17*9*2];
 Bitmap glass;
 Glass(View row,Bar b){
   bar=b;base=row.getBackground();radius=b.dockDp(b.prefs.getInt("radius",26));
   stroke=Math.max(1,b.getResources().getDisplayMetrics().density*.65f);
   edge.setStyle(Paint.Style.STROKE);edge.setStrokeWidth(stroke);
 }
 static void wrap(View row,Bar b){
   if(b.prefs.getInt("opacity",64)>0)row.setBackground(new Glass(row,b));
 }
 protected void onBoundsChange(Rect r){
   int w=r.width(),h=r.height();if(w<1||h<1)return;
   base.setBounds(r);frame.set(r);frame.inset(stroke/2,stroke/2);
   fill.setShader(new LinearGradient(0,0,0,h,new int[]{0x56ffffff,0x15ffffff,0x070d2040,0x30ffffff},new float[]{0,.29f,.75f,1},Shader.TileMode.CLAMP));
   edge.setShader(new LinearGradient(0,0,w,h,new int[]{0xcaffffff,0x32ffffff,0x99ffffff},null,Shader.TileMode.CLAMP));
   if(base instanceof BitmapDrawable){
     glass=((BitmapDrawable)base).getBitmap();
     int i=0;
     for(int y=0;y<=8;y++)for(int x=0;x<=16;x++){
       float u=x/8f-1,v=y/4f-1;
       mesh[i++]=w*(1+u*(1+.14f*(1-u*u)*v*v))*.5f;
       mesh[i++]=h*(1+v*(1+.24f*(1-v*v)))*.5f;
     }
   }
 }
 public void draw(Canvas c){
   if(glass!=null&&!glass.isRecycled())c.drawBitmapMesh(glass,16,8,mesh,0,null,0,((BitmapDrawable)base).getPaint());
   else base.draw(c);
   c.drawRoundRect(frame,radius,radius,fill);c.drawRoundRect(frame,radius,radius,edge);
 }
 public void setAlpha(int alpha){base.setAlpha(alpha);fill.setAlpha(alpha);edge.setAlpha(alpha);invalidateSelf();}
 public void setColorFilter(ColorFilter f){base.setColorFilter(f);}
 public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
