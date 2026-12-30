package dev.rina.flipdeck;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.service.notification.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static dev.rina.flipdeck.Ui.*;

final class Inbox extends LinearLayout {
    final Context c;
    final Deck deck;
    final ScrollView scroll;
    final LinearLayout list;
    final TextView title;
    final Runnable reload=this::refresh;
    final Set<String> expanded=new HashSet<>();
    float startX,startY;
    boolean swipe,vertical;
    int slop;
    Inbox(Deck deck){
        super(deck.c);this.deck=deck;c=deck.c;
        slop=ViewConfiguration.get(c).getScaledTouchSlop();
        setOrientation(VERTICAL);setBackground(glass(c,0xee20283a,deck.board.radius));
        cardOutline(this,deck.board);
        int p=dp(c,8);setPadding(p,p,p,p);
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);
        title=label(c,"Уведомления",15,WHITE);title.setGravity(Gravity.CENTER_VERTICAL);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(title,new LayoutParams(0,-1,1));
        row.addView(pill(c,"Вернуть",false,()->{NoticeService.hidden.clear();refresh();}),dp(c,77),dp(c,32));
        row.addView(pill(c,"→",false,()->deck.turn(1)),dp(c,38),dp(c,32));
        addView(row,-1,dp(c,36));
        LinearLayout filters=new LinearLayout(c);
        filter(filters,"media","Скрыть плеер");filter(filters,"ongoing","Скрыть постоянные");
        addView(filters,-1,dp(c,32));
        scroll=new ScrollView(c);list=new LinearLayout(c);list.setOrientation(VERTICAL);
        scroll.addView(list,-1,-2);addView(scroll,new LayoutParams(-1,0,1));
    }
    void filter(LinearLayout row,String key,String text){
        CheckBox b=new CheckBox(c);b.setText(text);b.setTextSize(11);b.setTextColor(SUB);
        b.setChecked(prefs(c).getBoolean(key,false));
        b.setOnCheckedChangeListener((v,on)->{prefs(c).edit().putBoolean(key,on).apply();refresh();});
        row.addView(b,new LayoutParams(0,-1,1));
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();NoticeService.views.add(this);refresh();}
    protected void onDetachedFromWindow(){NoticeService.views.remove(this);removeCallbacks(reload);super.onDetachedFromWindow();}
    void queue(){removeCallbacks(reload);postDelayed(reload,100);}
    void message(String text){
        TextView t=label(c,text,14,SUB);t.setPadding(12,30,12,30);list.addView(t,-1,-2);
    }
    static boolean visible(StatusBarNotification n,boolean media,boolean ongoing){
        Notification m=n.getNotification();
        return (m.flags&Notification.FLAG_GROUP_SUMMARY)==0 && !(ongoing&&n.isOngoing())
            && !(media&&(m.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)||"transport".equals(m.category)))
            && !Long.valueOf(n.getPostTime()).equals(NoticeService.hidden.get(n.getKey()));
    }
    void refresh(){
        list.removeAllViews();title.setText("Уведомления");
        if(c.getSystemService(KeyguardManager.class).isKeyguardLocked())return;
        NoticeService service=NoticeService.connected;
        if(service==null){
            message("На раскрытом телефоне открой FlipDeck → четыре точки → Доступ к уведомлениям.");return;
        }
        StatusBarNotification[] all;
        try{all=service.getActiveNotifications();}catch(RuntimeException e){all=null;}
        if(all==null){message("Ожидание подключения Android");return;}
        Arrays.sort(all,(a,b)->Long.compare(b.getPostTime(),a.getPostTime()));
        boolean media=prefs(c).getBoolean("media",false),ongoing=prefs(c).getBoolean("ongoing",false);
        for(StatusBarNotification n:all){
            if(!n.getUser().equals(android.os.Process.myUserHandle())||n.getPackageName().equals(c.getPackageName()))continue;
            try{if(visible(n,media,ongoing))card(n);}catch(RuntimeException ignored){}
        }
        if(list.getChildCount()==0)message("Нет видимых уведомлений");
        else title.setText("Уведомления  "+list.getChildCount());
    }
    void card(StatusBarNotification n){
        Notification m=n.getNotification();String key=n.getKey();
        String app=n.getPackageName();
        try{app=c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(app,0)).toString();}
        catch(Exception ignored){}
        LinearLayout row=new LinearLayout(c);row.setBackground(glass(c,0x15ffffff,deck.board.radius));
        cardOutline(row,deck.board);
        int p=dp(c,9);row.setPadding(p,p,0,p);
        ImageView icon=new ImageView(c);
        try{icon.setImageDrawable(m.getSmallIcon().loadDrawable(c));icon.setColorFilter(SKY);}catch(Exception ignored){}
        row.addView(icon,dp(c,20),dp(c,20));
        LinearLayout text=new LinearLayout(c);text.setOrientation(VERTICAL);text.setPadding(p,0,0,0);
        row.addView(text,new LayoutParams(0,-2,1));
        String time=android.text.format.DateFormat.getTimeFormat(c).format(new Date(n.getPostTime()));
        line(text,app+"  ·  "+time,11,SUB,1);
        line(text,m.extras.getCharSequence(Notification.EXTRA_TITLE),14,WHITE,2);
        CharSequence body=m.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if(body==null)body=m.extras.getCharSequence(Notification.EXTRA_TEXT);
        if(body==null&&m.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)!=null)
            body=android.text.TextUtils.join("\n",m.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES));
        TextView detail=line(text,body,13,WHITE,expanded.contains(key)?Integer.MAX_VALUE:2);
        row.setOnClickListener(v->{if(!expanded.add(key))expanded.remove(key);detail.setMaxLines(expanded.contains(key)?Integer.MAX_VALUE:2);});
        TextView close=pill(c,"×",false,()->{NoticeService.hidden.put(key,n.getPostTime());refresh();});
        close.setContentDescription("Скрыть в FlipDeck");row.addView(close,dp(c,34),dp(c,34));
        LayoutParams lp=new LayoutParams(-1,-2);lp.topMargin=dp(c,6);list.addView(row,lp);
    }
    TextView line(LinearLayout parent,CharSequence value,int size,int color,int limit){
        TextView t=label(c,value==null?"":value.toString(),size,color);t.setGravity(Gravity.START);
        t.setMaxLines(limit);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(value!=null&&value.length()>0)parent.addView(t,-1,-2);
        return t;
    }
    public boolean dispatchTouchEvent(MotionEvent e){
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){startX=e.getRawX();startY=e.getRawY();swipe=vertical=false;}
        float dx=e.getRawX()-startX,dy=e.getRawY()-startY;
        if(a==MotionEvent.ACTION_MOVE&&!vertical){
            if(!swipe&&Math.abs(dy)>slop&&Math.abs(dy)>Math.abs(dx))vertical=true;
            if(!swipe&&!vertical&&Math.abs(dx)>slop){
                swipe=true;MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();
            }
            if(swipe)deck.slide(dx);
        }
        if(swipe){
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)deck.releaseSwipe(a==MotionEvent.ACTION_UP);
            return true;
        }
        super.dispatchTouchEvent(e);return true;
    }
}
