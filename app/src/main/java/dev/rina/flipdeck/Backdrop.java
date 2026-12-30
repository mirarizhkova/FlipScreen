package dev.rina.flipdeck;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

final class Backdrop extends FrameLayout {
    static final ExecutorService DECODER=Executors.newSingleThreadExecutor();
    int generation;
    MediaPlayer player;
    AnimatedImageDrawable animated;
    String active="";
    final boolean solid;
    Backdrop(Context c){
        super(c);setClipChildren(true);
        solid=!(c instanceof android.app.Activity) ||
            CoverService.isCover(((android.app.Activity)c).getWindowManager().getDefaultDisplay());
        // Keep the entire cover opaque even before a video surface has a frame.
        if(solid)setBackground(new Dusk());
    }
    void stop(){
        generation++;active="";
        if(animated!=null){animated.stop();animated=null;}
        if(player!=null){player.release();player=null;}
        removeAllViews();
    }
    void show(Board b){
        if(active.equals(b.wall+b.uri))return;
        stop();active=b.wall+b.uri;
        final int request=generation;
        setBackground(!solid && "system".equals(b.wall)?null:new Dusk());
        if("image".equals(b.wall)){
            Uri uri=Uri.parse(b.uri);
            DECODER.execute(()->{
                try{
                    Drawable result=ImageDecoder.decodeDrawable(ImageDecoder.createSource(getContext().getContentResolver(),uri),
                        (decoder,info,source)->{
                            int max=Math.max(info.getSize().getWidth(),info.getSize().getHeight());
                            if(max>1600)decoder.setTargetSampleSize((max+1599)/1600);
                        });
                    post(()->{
                        if(request!=generation)return;
                        ImageView v=new ImageView(getContext());v.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        v.setImageDrawable(result);addView(v,-1,-1);
                        if(result instanceof AnimatedImageDrawable){
                            animated=(AnimatedImageDrawable)result;
                            animated.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);animated.start();
                        }
                    });
                }catch(Exception e){post(()->fail(request));}
            });
        }else if("video".equals(b.wall)){
            Uri uri=Uri.parse(b.uri);
            TextureView view=new TextureView(getContext());
            view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
                public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){
                    if(generation!=request)return;
                    try{
                        MediaPlayer p=player=new MediaPlayer();
                        Surface surface=new Surface(s);
                        try{p.setSurface(surface);}finally{surface.release();}
                        p.setVolume(0,0);p.setLooping(true);
                        p.setOnPreparedListener(mp->{if(player==mp){fit(mp,view);mp.start();}});
                        p.setOnVideoSizeChangedListener((mp,x,y)->{if(player==mp)fit(mp,view);});
                        p.setOnErrorListener((mp,a,z)->{if(player==mp)post(()->fail(request));return true;});
                        p.setDataSource(getContext(),uri);p.prepareAsync();
                    }catch(Exception e){post(()->fail(request));}
                }
                public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){if(generation==request && player!=null)fit(player,view);}
                public void onSurfaceTextureUpdated(SurfaceTexture s){}
                public boolean onSurfaceTextureDestroyed(SurfaceTexture s){
                    if(generation==request && player!=null){player.release();player=null;}return true;
                }
            });
            addView(view,-1,-1);
        }
    }
    void fit(MediaPlayer p,TextureView v){
        int w=v.getWidth(),h=v.getHeight();
        if(w==0||h==0||p.getVideoWidth()<=0||p.getVideoHeight()<=0)return;
        float scale=(float)p.getVideoWidth()*h/p.getVideoHeight()/w;
        Matrix m=new Matrix();m.setScale(Math.max(1,scale),Math.max(1,1/scale),w/2f,h/2f);v.setTransform(m);
    }
    void fail(int request){
        if(generation!=request)return;
        stop();setBackground(new Dusk());Ui.toast(getContext(),"Не удалось открыть фон. Выбери файл ещё раз");
    }
    protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
    static class Dusk extends Drawable{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
        public void draw(Canvas c){
            Rect b=getBounds();float w=b.width(),h=b.height();if(w<=0||h<=0)return;
            paint.setShader(new LinearGradient(0,0,w*.35f,h,new int[]{0xFF2465AD,0xFF7086AB,0xFF686989},null,Shader.TileMode.CLAMP));
            c.drawRect(b,paint);
            paint.setShader(new RadialGradient(w*.65f,h*.31f,Math.min(w,h)*.61f,
                    new int[]{0xFFFBA55C,0xECDB915A,0x777F787E,0x00787788},new float[]{0,.35f,.78f,1},Shader.TileMode.CLAMP));
            c.drawRect(b,paint);
        }
        public void setAlpha(int a){paint.setAlpha(a);}
        public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.OPAQUE;}
    }
}
