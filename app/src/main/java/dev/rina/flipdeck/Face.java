package dev.rina.flipdeck;

import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;
import static dev.rina.flipdeck.Ui.*;

final class Face extends View {
    static final String[] fonts={"sans-serif-condensed","sans-serif","serif","monospace","sans-serif-rounded"};
    static final int[] colors={0xffffffff,0xffd0edfF,0xffffbcca,0xffffdc9e,0xffd0f7ae,0xffd9c6ff,0xff222039};
    final Board.Item item;
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    final Rect rect=new Rect();
    String time,date;
    final BroadcastReceiver receiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent intent){tick();}
    };
    Face(Context c,Board.Item i){super(c);item=i;tick();}
    void tick(){
        Date now=new Date();
        time=new SimpleDateFormat("HH:mm",Locale.ROOT).format(now);
        date=new SimpleDateFormat("EEE, d MMM",Locale.forLanguageTag("ru")).format(now);
        setContentDescription((item.date?date+" ":"")+time);invalidate();
    }
    protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        IntentFilter f=new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        getContext().registerReceiver(receiver,f);tick();
    }
    protected void onDetachedFromWindow(){getContext().unregisterReceiver(receiver);super.onDetachedFromWindow();}
    static Typeface font(int index,int weight){
        return Typeface.create(Typeface.create(fonts[index],Typeface.NORMAL),weight,false);
    }
    protected void onDraw(Canvas canvas){
        float w=getWidth(),h=getHeight();
        if(w<=0||h<=0)return;
        ink.setColor(item.color);ink.setTextSize(200);ink.setStyle(Paint.Style.FILL_AND_STROKE);
        ink.setStrokeJoin(Paint.Join.ROUND);ink.setStrokeWidth(item.weight*.083f);
        ink.setTypeface(font(item.face,150+item.weight*5));
        ink.getTextBounds(time,0,time.length(),rect);
        float textWidth=rect.width()+12,textHeight=rect.height()+12;
        float scale=item.zoom/100f;
        float sx=w*.96f/textWidth,sy=h*.94f/textHeight/(item.date?1.39f:1);
        float ratio=item.face==0?.64f:item.face==4?.81f:1;
        float y=Math.min(sy,sx/ratio)*scale;
        float x=Math.min(sx,sy*ratio)*scale;
        float th=textHeight*y;
        float top=(h-th*(item.date?1.39f:1))/2;
        if(item.date){
            canvas.save();canvas.translate(w/2,top+th*.13f);
            ink.setStyle(Paint.Style.FILL);ink.setTypeface(font(1,450));ink.setTextSize(th*.247f);
            ink.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(date,0,-(ink.ascent()+ink.descent())/2,ink);canvas.restore();
            ink.setTextAlign(Paint.Align.LEFT);ink.setTextSize(200);ink.setTypeface(font(item.face,150+item.weight*5));
            ink.setStyle(Paint.Style.FILL_AND_STROKE);top+=th*.39f;
        }
        canvas.save();canvas.translate(w/2,top+th/2);canvas.scale(x,y);
        canvas.drawText(time,-rect.exactCenterX(),-rect.exactCenterY(),ink);canvas.restore();
    }
    static void editor(MainActivity a,Board.Item original,Runnable save){
        Board.Item d=new Board.Item(Board.CLOCK,"","Часы",-1,0,0,original.w,original.h);
        d.copyStyle(original);
        Panel p=a.panel("Стиль часов");
        Face preview=new Face(a,d);
        FrameLayout stage=new FrameLayout(a);
        stage.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{0xff334e9e,0xff956282}));
        int height=dp(a,p.maxHeight()<dp(a,430)?76:112);
        stage.addView(preview,new FrameLayout.LayoutParams(Math.min(dp(a,280),height*d.w/d.h),height,Gravity.CENTER));
        p.column.addView(stage,1,p.rowLp(height));
        LinearLayout styles=new LinearLayout(a),swatches=new LinearLayout(a);
        Runnable refresh=()->{
            preview.invalidate();
            for(int j=0;j<styles.getChildCount();j++){
                TextView v=(TextView)styles.getChildAt(j);
                v.setBackground(bg(j==d.face?0xff416698:0xff2e394e,dp(a,21)));
                v.setTypeface(font(j,150+d.weight*5));
            }
            for(int j=0;j<colors.length;j++)((TextView)swatches.getChildAt(j)).setText(colors[j]==d.color?"✓":"");
        };
        for(int j=0;j<fonts.length;j++){
            final int n=j;
            TextView v=label(a,"12",21,WHITE);
            v.setOnClickListener(t->{d.face=n;refresh.run();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.setMargins(dp(a,3),0,dp(a,3),0);styles.addView(v,lp);
        }
        p.body.addView(styles,p.rowLp(dp(a,42)));
        for(int j=0;j<colors.length;j++){
            int color=colors[j];TextView v=label(a,"",16,j==6?WHITE:INK);
            v.setBackground(bg(color,dp(a,22)));v.setContentDescription("Цвет "+(j+1));
            v.setOnClickListener(t->{d.color=color;refresh.run();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.setMargins(dp(a,3),0,dp(a,3),0);swatches.addView(v,lp);
        }
        slider(p,"Толщина",0,100,d.weight,n->{d.weight=n;refresh.run();});
        slider(p,"Размер, %",40,100,d.zoom,n->{d.zoom=n;refresh.run();});
        p.body.addView(swatches,p.rowLp(dp(a,32)));
        CheckBox date=new CheckBox(a);date.setTextColor(WHITE);date.setText("Дата над часами");date.setChecked(d.date);
        date.setOnCheckedChangeListener((v,on)->{d.date=on;preview.tick();});
        p.body.addView(date,p.rowLp(dp(a,35)));
        refresh.run();
        p.option("Сохранить",true,()->{original.copyStyle(d);save.run();}).show();
    }
    static void slider(Panel p,String title,int min,int max,int start,java.util.function.IntConsumer changed){
        LinearLayout row=new LinearLayout(p.c);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t=label(p.c,title+"  "+start,12,SUB);
        row.addView(t,dp(p.c,102),-1);
        SeekBar s=new SeekBar(p.c);s.setMin(min);s.setMax(max);s.setProgress(start);s.setContentDescription(title);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){t.setText(title+"  "+n);changed.accept(n);}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        row.addView(s,new LinearLayout.LayoutParams(0,-1,1));p.body.addView(row,p.rowLp(dp(p.c,34)));
    }
}
