package cn.afterair.desk;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Rect;

import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceControl;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.animation.PathInterpolator;

// One SurfaceView supplies the parent. Transactions only touch our own children.
final class DirectLayers implements SurfaceHolder.Callback {
    final PaneDeck deck;
    final SurfaceView host;
    private ValueAnimator rise;
    private int layerIndex;
    boolean ready; int lastWidth,lastHeight;

    DirectLayers(PaneDeck deck) {
        this.deck = deck;
        host = new SurfaceView(deck.getContext());
        host.getHolder().addCallback(this);
        deck.addView(host, -1, -1);
    }

    public void surfaceCreated(SurfaceHolder holder) {}
    public void surfaceChanged(SurfaceHolder holder,int fmt,int width,int height) {
        if(width<1||height<1)return;
        if(ready&&(width!=lastWidth||height!=lastHeight)){deck.restart();return;}
        ready = true;lastWidth=width;lastHeight=height;
        for(PaneDeck.Pane p : new java.util.ArrayList<>(deck.panes.values())) {
            if(p.layer==null){create(p);if(p.surface!=null)deck.listener.onReady(p);}
            
        }
    }

    public void surfaceDestroyed(SurfaceHolder holder) {
        ready = false;
        if(!deck.panes.isEmpty())deck.restart();
    }

    void create(PaneDeck.Pane p) {
        if(!ready)return;
        p.geometry(host.getWidth(),host.getHeight());build(p);
    }

    void rebuild(PaneDeck.Pane p){
        Surface old=p.surface;
        SurfaceControl layer=p.layer;
        build(p);
        if(p.surface==old)return;
        deck.bar.requestFrameRate(p.surface);
        old.release();
        // Keep the outgoing buffer until the resized display starts drawing.
        deck.bar.ui.postDelayed(()->{
            if(layer.isValid())try(SurfaceControl.Transaction t=new SurfaceControl.Transaction()){t.reparent(layer,null).apply();}
            layer.release();
        },100);
    }

    void build(PaneDeck.Pane p){
        p.layerId=++layerIndex;
        try {
            p.layer=new SurfaceControl.Builder()
                .setParent(host.getSurfaceControl()).setName("Desk pane "+p.layerId)
                .setBufferSize(p.bufferWidth,p.bufferHeight).build();
            p.surface=new Surface(p.layer);
            try(SurfaceControl.Transaction t=new SurfaceControl.Transaction()){
                t.setLayer(p.layer,0).setVisibility(p.layer,true)
                 .setScale(p.layer,p.bounds.width()/(float)p.bufferWidth,p.bounds.height()/(float)p.bufferHeight)
                 .setPosition(p.layer,p.bounds.left,p.bounds.top).apply();
            }
        }catch(RuntimeException problem){
            android.util.Log.w("DeskLayer","Direct layer unavailable",problem);
            deck.fallback();return;
        }
        
    }

    void awaitFrame(PaneDeck.Pane pane) {
        if(pane.surface==null||pane.firstFrame==null)return;
        Bitmap sample=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(pane.surface,sample,result->{
                sample.recycle();
                if(pane.surface==null||pane.firstFrame==null)return;
                if(result==PixelCopy.SUCCESS){
                    pane.hasFrame=true;
                    Runnable show=pane.firstFrame;
                    pane.firstFrame=null;
                    show.run();
                }else deck.postDelayed(()->awaitFrame(pane),48);
            },deck.getHandler());
        }catch(IllegalArgumentException ex){sample.recycle();deck.fallback();}
    }

    void place(PaneDeck.Pane p,Rect r,boolean visible,boolean top){
        if(p.layer==null||!p.layer.isValid())return;
        try(SurfaceControl.Transaction t=new SurfaceControl.Transaction()){
            if(top)t.setLayer(p.layer,++layerIndex);
            t.setCrop(p.layer,new Rect(0,0,p.bufferWidth,p.bufferHeight))
             .setScale(p.layer,r.width()/(float)p.bufferWidth,r.height()/(float)p.bufferHeight)
             .setPosition(p.layer,r.left,r.top).setAlpha(p.layer,visible?1:0).apply();
        }
    }
    void complete(){if(rise!=null)rise.end();}
    private void move(PaneDeck.Pane p,int y) {
        if(p.layer==null||deck.bar.liveFrame==null)return;
        if(y<0)y=-y/3;
        float progress=y/(float)Math.max(1,host.getHeight());
        float factor=1-.56f*progress;
        android.graphics.drawable.GradientDrawable bg=(android.graphics.drawable.GradientDrawable)deck.bar.liveFrame.getBackground();
        bg.setCornerRadius(deck.bar.corner*(1-.5f*progress));
        float w=p.bounds.width()*factor,h=p.bounds.height()*factor;
        float x=(host.getWidth()-w)/2;
        float focus=deck.origin*p.bufferWidth;
        float top=p.bounds.top+(host.getHeight()-p.bounds.top)*progress;
        int bottom=Math.max(1,Math.min(p.bufferHeight,Math.round((host.getHeight()-top)*p.bufferHeight/h)));
        try(SurfaceControl.Transaction t=new SurfaceControl.Transaction()){
            t.setScale(p.layer,w/p.bufferWidth,h/p.bufferHeight).setPosition(p.layer,x,top)
             
             .setAlpha(p.layer,1).setCrop(p.layer,new Rect((int)(focus*progress*.75f),0,p.bufferWidth-(int)((p.bufferWidth-focus)*progress*.75f),bottom));
            if(y==0)for(PaneDeck.Pane other:deck.panes.values())
                if(other!=p&&other.layer!=null)t.setAlpha(other.layer,0);
            t.apply();
        }
    }

    void present(PaneDeck.Pane pane,boolean animate,Runnable done){
        cancel();
        int start=animate?Math.max(1,host.getHeight()-1):0;
        move(pane,start);
        try(SurfaceControl.Transaction t=new SurfaceControl.Transaction()){
            t.setLayer(pane.layer,++layerIndex).apply();
        }
        if(!animate){done.run();return;}
        ValueAnimator a=ValueAnimator.ofInt(start,0);
        rise=a;
        a.setInterpolator(Workspace.SPRING);
        a.setDuration(260);
        a.addUpdateListener(v->move(pane,(Integer)v.getAnimatedValue()));
        a.addListener(new android.animation.AnimatorListenerAdapter(){
            public void onAnimationEnd(android.animation.Animator animation){
                if(rise==a){rise=null;done.run();}
            }
        });
        a.start();
    }

    void cancel(){
        ValueAnimator old=rise;
        rise=null;
        if(old!=null)old.cancel();
    }

    void release(PaneDeck.Pane p){
        p.firstFrame=null;
        if(p.surface!=null){p.surface.release();p.surface=null;}
        if(p.layer!=null){
            try(SurfaceControl.Transaction t=new SurfaceControl.Transaction()){
                t.reparent(p.layer,null).apply();
            }
            p.layer.release();p.layer=null;
        }
    }
}

