package cn.afterair.desk;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;
import java.util.LinkedHashMap;

// Each app keeps its own producer/consumer pair until eviction or backgrounding.
final class PaneDeck extends FrameLayout {
    final int limit;
    final Bar bar;
    void complete(){
        if(direct!=null)direct.complete();
        else if(visible!=null&&completion!=null){
            visible.animate().cancel();
            settle();
        }
    }
    Runnable completion;
    void settle(){
        for(Pane p:panes.values())p.setAlpha(p==visible?1f:0f);
        visible.setTranslationY(0);visible.setScaleX(1);visible.setScaleY(1);
        Runnable end=completion;completion=null;if(end!=null)end.run();
    }
    interface Listener {
        void restart();
        void onReady(Pane pane);
        void onResized(Pane pane);
    }
    final Listener listener;
    DirectLayers direct;
    static boolean useDirect=android.os.Build.VERSION.SDK_INT>=33;
    void fallback(){useDirect=false;restart();}
    void restart(){post(()->{if(isAttachedToWindow())listener.restart();});}
    final LinkedHashMap<String, Pane> panes = new LinkedHashMap<>();
    private Pane visible;
    private int animationId; float origin=.5f;

    PaneDeck(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        bar=(Bar)context;
        android.app.ActivityManager.MemoryInfo info=new android.app.ActivityManager.MemoryInfo();
        bar.getSystemService(android.app.ActivityManager.class).getMemoryInfo(info);
        limit=info.lowMemory||info.availMem<1500L*1048576?2:info.availMem>5000L*1048576?4:3;
        setClipChildren(true);
        if(useDirect)direct=new DirectLayers(this);
    }

    final class Pane extends TextureView implements TextureView.SurfaceTextureListener {
        final String pkg;
        Surface surface;
        android.view.SurfaceControl layer;
        void waitForFrame(Runnable show){
            firstFrame=show;
            if(direct!=null)direct.awaitFrame(this);
        }
        void sample(int w,int h,java.util.function.Consumer<android.graphics.Bitmap> consumer){
            if(direct==null){consumer.accept(getBitmap(w,h));return;}
            if(surface==null||!surface.isValid()){consumer.accept(null);return;}
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            try{
                android.view.PixelCopy.request(surface,bitmap,result->{
                    if(result==0)consumer.accept(bitmap);
                    else{bitmap.recycle();consumer.accept(null);}
                },PaneDeck.this.getHandler());
            }catch(IllegalArgumentException e){bitmap.recycle();consumer.accept(null);}
        }

        int bufferWidth, bufferHeight,layerId,request;boolean dirty;
        final android.graphics.Rect bounds=new android.graphics.Rect();
        int density(){
            int dpi=getResources().getDisplayMetrics().densityDpi;
            return bar.prefs.getInt("dpi."+pkg,dpi);
        }
        void geometry(int w,int h){
            int top=Math.min(h/4,bar.dp(bar.prefs.getInt("top."+pkg,0)));
            int avail=Math.max(1,h-top);
            int mode=bar.prefs.getInt("ratio."+pkg,0);
            if(mode==0&&request==3)mode=3;
            if(mode==0&&request==0&&bar.prefs.getBoolean("rotate",true))try{
                android.content.Intent launch=bar.getPackageManager().getLaunchIntentForPackage(pkg);
                int o=bar.getPackageManager().getActivityInfo(launch.getComponent(),0).screenOrientation;
                if(o==0||o==6||o==8||o==11)mode=3;
            }catch(Exception ignored){}
            float r=mode==1?9f/16:mode==2?9f/20:mode==3?16f/9:w/(float)avail;
            int bw=Math.max(1,Math.min(w,Math.round(avail*r))),bh=Math.max(1,Math.min(avail,Math.round(w/r)));
            int x=(w-bw)/2,y=top+(avail-bh)/2;
            bounds.set(x,y,x+bw,y+bh);
            float scale=Math.max(1f,getResources().getDisplayMetrics().widthPixels/(float)w);
            bufferWidth=Math.round(bw*scale);bufferHeight=Math.round(bh*scale);
        }
        boolean hasFrame;
        Runnable firstFrame;

        Pane(String pkg) {
            super(PaneDeck.this.getContext());
            this.pkg = pkg;
            setOpaque(false);
            setSurfaceTextureListener(this);
        }

        private void size(SurfaceTexture texture, int w, int h) {
            geometry(w,h);
            android.graphics.Matrix transform=new android.graphics.Matrix();
            transform.setRectToRect(new android.graphics.RectF(0,0,w,h),new android.graphics.RectF(bounds),android.graphics.Matrix.ScaleToFit.FILL);
            setTransform(transform);
            texture.setDefaultBufferSize(bufferWidth, bufferHeight);
        }

        public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
            size(texture,w,h);
            surface = new Surface(texture);
            listener.onReady(this);
        }

        public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
            size(texture,w,h);
            listener.onResized(this);
        }

        public void onSurfaceTextureUpdated(SurfaceTexture texture) {
            hasFrame = true;
            Runnable ready = firstFrame;
            firstFrame = null;
            if (ready != null) postOnAnimation(ready);
        }

        public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
            if (surface != null) surface.release();
            surface = null;
            firstFrame = null;
            hasFrame = false;
            return true;
        }
    }

    Pane acquire(String pkg) {
        Pane pane = panes.remove(pkg);
        if (pane == null) {
            if (panes.size() >= limit) drop(panes.keySet().iterator().next());
            pane = new Pane(pkg);
            // A cold display starts behind the current one until it has a real frame.
            if(direct!=null)direct.create(pane);else addView(pane,0,new LayoutParams(-1,-1));
        }
        panes.put(pkg,pane);
        return pane;
    }

    void drop(String pkg) {
        Pane old = panes.remove(pkg);
        if (old == null) return;
        if (visible == old) visible = null;
        if(direct!=null){direct.release(old);return;}
        old.animate().cancel();
        removeView(old);
    }

    void showPane(Pane next, Runnable finished) {
        int id = ++animationId;
        boolean animate = visible != null && visible != next;
        if(direct!=null){visible=next;direct.present(next,animate,finished);return;}
        if (visible != null) {
            visible.animate().cancel();
            visible.setTranslationY(0);
        }
        visible = next;
        next.bringToFront();next.setAlpha(1);completion=finished;
        next.setPivotX(getWidth()/2f);next.setPivotY(getHeight());
        next.setScaleX(animate?.52f:1f);next.setScaleY(animate?.52f:1f);
        next.setTranslationY(animate ? getHeight() : 0);
        if (!animate) {
            settle();
            return;
        }
        next.animate().scaleX(1).scaleY(1).translationY(0).setDuration(260)
            .setInterpolator(Workspace.SPRING)
            .withEndAction(() -> { if (animationId == id) settle(); }).start();
    }

    void clear() {
        animationId++;
        completion=null;if(direct!=null)direct.cancel();
        for (Pane pane : panes.values()) {
            if(direct!=null){direct.release(pane);continue;}
            pane.firstFrame = null;
            pane.animate().cancel();
        }
        panes.clear();
        visible = null;
        removeAllViews();
    }
}
