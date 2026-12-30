package dev.rina.flipdeck;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Ui {
    static final int WHITE=0xFFFAFBFF, SUB=0xFFBDC7DB, SKY=0xFFC4DEFF, INK=0xFF13233C;
    static int dp(Context c,float d){return Math.round(c.getResources().getDisplayMetrics().density*d);}
    static GradientDrawable bg(int color,float radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(radius);return g;
    }
    static GradientDrawable glass(Context c,int color,int r){
        GradientDrawable g=bg(color,dp(c,r));g.setStroke(Math.max(1,dp(c,.65f)),0x38FFFFFF);return g;
    }
    static void cardOutline(View card,Board board){
        card.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline outline){
                float radius=Math.min(dp(view.getContext(),board.radius),
                    Math.min(view.getWidth(),view.getHeight())/2f);
                outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),radius);
            }
        });
        card.setClipToOutline(true);
    }
    static TextView label(Context c,String title,int size,int color){
        TextView t=new TextView(c);t.setText(title);t.setTextSize(size);t.setTextColor(color);
        t.setGravity(Gravity.CENTER);t.setIncludeFontPadding(false);return t;
    }
    static TextView pill(Context c,String title,boolean primary,Runnable action){
        TextView t=label(c,title,13,primary?INK:WHITE);t.setTypeface(Typeface.create("sans-serif-medium",0));
        t.setMaxLines(1);t.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        t.setPadding(dp(c,6),0,dp(c,6),0);
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x449ABAF0),
                  glass(c,primary?0xFFF3F7FF:0xA61B2539,26),null));
        t.setOnClickListener(v->action.run());return t;
    }
    static void put(FrameLayout f,View v,int x,int y,int w,int h){
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.max(1,w),Math.max(1,h));
        lp.leftMargin=x;lp.topMargin=y;lp.gravity=Gravity.TOP|Gravity.LEFT;f.addView(v,lp);
    }
    static void toast(Context c,String message){Toast.makeText(c,message,Toast.LENGTH_SHORT).show();}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("deck",0);}
    static Board read(Context c){return Board.decode(prefs(c).getString("layout",null));}
    static void save(Context c,Board b){prefs(c).edit().putString("layout",b.encode()).apply();}
    static boolean launch(Context c,Intent intent) {
        try {
            if(!(c instanceof Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Display display=c.getSystemService(WindowManager.class).getDefaultDisplay();
            if(display!=null && display.getDisplayId()!=Display.DEFAULT_DISPLAY){
                if(!c.getSystemService(ActivityManager.class).isActivityStartAllowedOnDisplay(c,display.getDisplayId(),intent)){
                    toast(c,"One UI не разрешила запуск на этом экране");return false;
                }
                c.startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display.getDisplayId()).toBundle());
            }else c.startActivity(intent);
            return true;
        }catch(RuntimeException e){toast(c,"Проверь доступ приложения на внешнем экране");return false;}
    }
    static class Handle extends View{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Handle(Context c){
            super(c);setBackground(glass(c,0x76203150,60));setContentDescription("Меню FlipDeck");
        }
        protected void onDraw(Canvas canvas){
            float d=Math.min(getWidth(),getHeight());
            paint.setColor(0xDDE0EDFF);
            for(int i=0;i<4;i++){
                float x=getWidth()/2f+d*((i%2)*.26f-.22f), y=getHeight()/2f+d*((i/2)*.26f-.22f);
                canvas.drawRoundRect(x,y,x+d*.18f,y+d*.18f,d*.055f,d*.055f,paint);
            }
        }
    }
}
