package dev.rina.flipdeck;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import static dev.rina.flipdeck.Ui.*;

final class Grid extends FrameLayout {
    final Deck deck;
    final Board.Page page;
    final boolean edit;
    final Context c;
    final int width,height;
    final float cw,ch;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int threshold;
    float startX,startY;
    int x0,y0;
    Board.Item hit;
    boolean paging,dragging,held;
    View dragView;
    int dragX,dragY;
    final Runnable hold=()->{if(!paging&&!dragging&&!held)holdCell();};

    Grid(Deck d,int w,int h){
        super(d.getContext());c=getContext();deck=d;width=w;height=h;
        edit=d.edit;page=d.board.page();cw=w/(float)Board.COLS;ch=h/(float)page.rows;
        threshold=ViewConfiguration.get(c).getScaledTouchSlop();
        setWillNotDraw(false);setClipChildren(false);
        if(edit)setBackground(glass(c,0x0CFFFFFF,18));
        for(Board.Item i:page.items)tile(i);
    }
    int cellX(float x){return (int)Math.floor(x/cw);}
    int cellY(float y){return (int)Math.floor(y/ch);}
    int side(){return Math.round(Math.min(cw,ch)*(edit?.73f:.76f));}
    void tile(Board.Item i){
        int w=i.isApp()?side():Math.round(i.w*cw)-dp(c,3);
        int h=i.isApp()?side():Math.round(i.h*ch)-dp(c,3);
        int x=Math.round((i.x+i.w/2f)*cw-w/2f),y=Math.round((i.y+i.h/2f)*ch-h/2f);
        View v;
        if(i.isApp()){
            ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            try{
                Drawable icon=c.getPackageManager().getActivityIcon(ComponentName.unflattenFromString(i.key));
                image.setImageDrawable(icon);
            }catch(Exception e){image.setImageResource(android.R.drawable.ic_dialog_alert);}
            image.setContentDescription(i.label);v=image;
        }else if(Board.CLOCK.equals(i.type)){
            TextClock clock=new TextClock(c);
            clock.setFormat24Hour("HH:mm");clock.setFormat12Hour("h:mm");
            clock.setTextColor(WHITE);clock.setIncludeFontPadding(false);clock.setGravity(Gravity.CENTER);
            clock.setTypeface(Typeface.create("sans-serif-light",0));
            clock.setPadding(dp(c,6),0,dp(c,6),0);
            clock.setAutoSizeTextTypeUniformWithConfiguration(9,74,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            clock.setBackground(glass(c,0x7530415A,16));v=clock;
        }else if(Board.POWER.equals(i.type)){
            TextView t=new TextView(c){
                final BroadcastReceiver receiver=new BroadcastReceiver(){
                    public void onReceive(Context context,Intent intent){setText(Status.battery(context));}
                };
                protected void onAttachedToWindow(){super.onAttachedToWindow();c.registerReceiver(receiver,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));}
                protected void onDetachedFromWindow(){c.unregisterReceiver(receiver);super.onDetachedFromWindow();}
            };
            t.setText(Status.battery(c));t.setTextColor(0xFFD4FFE4);t.setGravity(Gravity.CENTER);t.setPadding(dp(c,4),0,dp(c,4),0);
            t.setAutoSizeTextTypeUniformWithConfiguration(9,40,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            t.setBackground(glass(c,0xAD103B38,16));v=t;
        }else v=deck.widgets.view(c,i,w,h);
        v.setTag(i);
        if(edit)v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        put(this,v,x,y,w,h);
    }
    @Override protected void onDraw(Canvas canvas){
        if(!edit)return;
        int s=side();float r=s*.28f;
        for(int y=0;y<page.rows;y++)for(int x=0;x<Board.COLS;x++){
            if(page.at(x,y)!=null)continue;
            float cx=(x+.5f)*cw,cy=(y+.5f)*ch;
            paint.setColor(0x28213346);
            canvas.drawRoundRect(cx-s*.5f,cy-s*.5f,cx+s*.5f,cy+s*.5f,r,r,paint);
            paint.setColor(0xEAFFFFFF);paint.setStrokeWidth(Math.max(1.7f,dp(c,1)));
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx-s*.1f,cy,cx+s*.1f,cy,paint);canvas.drawLine(cx,cy-s*.1f,cx,cy+s*.1f,paint);
        }
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(!edit)return;
        if(dragging){
            paint.setColor(page.fits(hit,dragX,dragY,hit.w,hit.h)?0x663FFFB8:0x66FF674A);
            canvas.drawRoundRect(cw*dragX,ch*dragY,cw*(dragX+hit.w),ch*(dragY+hit.h),12,12,paint);
        }
        for(Board.Item i:page.items){
            if(i==hit&&dragging)continue;
            float cx=badgeX(i),cy=badgeY(i),rad=badgeRadius();
            paint.setColor(0x33000000);canvas.drawCircle(cx,cy+dp(c,1),rad+1,paint);
            paint.setColor(0xFFE6EBF6);canvas.drawCircle(cx,cy,rad,paint);
            paint.setColor(INK);paint.setStrokeWidth(Math.max(2,rad*.17f));
            canvas.drawLine(cx-rad*.36f,cy,cx+rad*.36f,cy,paint);
        }
    }
    float badgeRadius(){return Math.min(dp(c,7),Math.min(cw,ch)*.145f);}
    float badgeX(Board.Item i){return (i.x+i.w)*cw-badgeRadius();}
    float badgeY(Board.Item i){return i.y*ch+badgeRadius();}
    boolean badge(Board.Item i,float x,float y){return Math.hypot(x-badgeX(i),y-badgeY(i))<badgeRadius()*1.55f;}
    void holdCell(){
        held=true;performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if(!edit)deck.actions.edit();
        else if(hit!=null)deck.actions.item(hit);
    }
    boolean isWidget(){return hit!=null && Board.WIDGET.equals(hit.type);}
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){
        float x=e.getX(), y=e.getY(), dx=x-startX, dy=y-startY;
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){
            startX=x;startY=y;x0=cellX(x);y0=cellY(y);
            hit=page.at(x0,y0);paging=dragging=held=false;
            if(!isWidget()||edit)postDelayed(hold,ViewConfiguration.getLongPressTimeout());
        }
        if(a==MotionEvent.ACTION_MOVE&&!held){
            if(Math.hypot(dx,dy)>threshold){
                removeCallbacks(hold);
                if(edit&&hit!=null){
                    dragging=true;dragView=findViewWithTag(hit);
                    dragX=hit.x+cellX(x)-x0;dragY=hit.y+cellY(y)-y0;
                    if(dragView!=null){dragView.setTranslationX(dx);dragView.setTranslationY(dy);dragView.setAlpha(.7f);}invalidate();
                }else if(Math.abs(dx)>Math.abs(dy)*1.3f && Math.abs(dx)>threshold){
                    if(!paging&&isWidget()){
                        MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);cancel.recycle();
                    }
                    paging=true;
                }else if(!paging&&!isWidget())held=true;
            }
            if(paging)setTranslationX(dx*.54f);
        }
        if(a==MotionEvent.ACTION_CANCEL || a==MotionEvent.ACTION_UP){
            removeCallbacks(hold);boolean ok=a==MotionEvent.ACTION_UP&&!held;
            if(paging){
                int dir=dx<0?1:-1;
                if(ok&&Math.abs(dx)>Math.max(threshold*2,width*.12f)&&deck.turn(dir))return true;
                animate().translationX(0).setDuration(120).start();
            }else if(dragging){
                if(dragView!=null){dragView.setTranslationX(0);dragView.setTranslationY(0);dragView.setAlpha(1);}
                if(ok && page.place(hit,dragX,dragY,hit.w,hit.h,true))deck.commit();
                else{dragging=false;invalidate();}
            }else if(ok&&Math.hypot(dx,dy)<threshold*1.6){
                if(edit){
                    if(hit==null)deck.actions.add(x0,y0);
                    else if(badge(hit,x,y))deck.actions.remove(hit);
                    else deck.actions.item(hit);
                }else if(hit==null && page.items.isEmpty())deck.actions.edit();
                else if(hit!=null && hit.isApp())deck.actions.open(hit);
                else if(isWidget())deck.actions.widgetTapped();
            }
        }
        if(isWidget()&&!paging&&!edit)super.dispatchTouchEvent(e);
        return true;
    }
    protected void onDetachedFromWindow(){removeCallbacks(hold);super.onDetachedFromWindow();}
}
