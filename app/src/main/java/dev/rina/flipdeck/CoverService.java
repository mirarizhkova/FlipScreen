package dev.rina.flipdeck;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import static dev.rina.flipdeck.Ui.*;
import static android.view.WindowManager.LayoutParams.*;

/** Explicitly enabled cover-only window. No boot receiver and no keyguard override. */
public final class CoverService extends Service implements DisplayManager.DisplayListener,Deck.Actions {
    static final String STOP="dev.rina.flipdeck.STOP";
    static final String EDIT="dev.rina.flipdeck.EDIT";
    static final String CHANNEL="cover";
    static CoverService running;
    static int visibleActivity=-1;
    static Object activityOwner;
    // The host activity is stopped while the OS or widget provider owns the screen.
    // Keep this independent of visibleActivity, including across display events.
    private static final java.util.Set<Object> externalWindows=new java.util.HashSet<>();
    static void externalWindow(Object token,boolean active){
        if(active)externalWindows.add(token);
        else if(!externalWindows.remove(token))return;
        if(running!=null){
            if(active)running.detach();
            running.schedule();
        }
    }
    static boolean isCover(Display display){
        if(display==null || !display.isValid())return false;
        Display.Mode m=display.getMode();
        return recognized(Build.MANUFACTURER,Build.MODEL,m.getPhysicalWidth(),m.getPhysicalHeight());
    }
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable check=this::refresh;
    final Runnable screenIdle=()->setScreenAwake(false);
    final Runnable collapse=()->{if(this.deck!=null)show(true);};
    final BroadcastReceiver receiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent intent){
            String action=intent.getAction();
            handler.removeCallbacks(check);
            if(Intent.ACTION_SCREEN_OFF.equals(action)){
                resetOnNextOpen("SCREEN_OFF");detach();return;
            }
            if(Intent.ACTION_SCREEN_ON.equals(action)||Intent.ACTION_USER_PRESENT.equals(action)){
                resetOnNextOpen(Intent.ACTION_SCREEN_ON.equals(action)?"SCREEN_ON":"USER_PRESENT");
                // A cover wake can arrive without a prior SCREEN_OFF. Cancel stale
                // navigation, including an in-flight swipe or collapsed launcher.
                if(deck==null || deck.index()!=0 || deck.direction!=0 || deck.settling!=null)detach();
            }
            refresh();
        }
    };
    DisplayManager displays;
    WindowManager wm;
    Context screen;
    View window;
    Deck deck;
    int displayId=-1;
    // Track the cover itself even when an editor or native window owns the screen.
    int coverId=-1;
    boolean returnSmall;
    private boolean startFirst=true;
    void resetOnNextOpen(String reason){
        startFirst=true;returnSmall=false;
        recordWake(this,reason);
    }
    static void recordWake(Context c,String reason){
        android.util.Log.d("FlipDeck","Cover navigation: "+reason);
        prefs(c).edit().putString("coverWake",reason).apply();
    }
    String last="";
    static void activeActivity(Object token,int id){
        if(id>=0){activityOwner=token;visibleActivity=id;}
        else if(activityOwner==token){activityOwner=null;visibleActivity=-1;}
        else return;
        if(running!=null){
            if(id>=0)running.detach();
            running.schedule();
        }
    }
    public IBinder onBind(Intent intent){return null;}
    public void onCreate(){
        super.onCreate();running=this;
        displays=getSystemService(DisplayManager.class);
        displays.registerDisplayListener(this,handler);
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(receiver,filter);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL,"Внешний экран",NotificationManager.IMPORTANCE_LOW));
    }
    Notification notification(String status){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
               .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,CoverService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_small)
                .setContentTitle("FlipDeck · внешний экран").setContentText(status).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Остановить",stop).build()).build();
    }
    void report(String status){
        if(status.equals(last))return;
        last=status;
        SharedPreferences.Editor editor=prefs(this).edit().putString("last",status);
        if(status.startsWith("One UI")||status.startsWith("Сетка"))
            editor.putString("attempt",status);
        editor.apply();
        getSystemService(NotificationManager.class).notify(221,notification(status));
    }
    public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null||STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        try{
            prefs(this).edit().remove("attempt").apply();
            startForeground(221,notification("Ожидание внешнего экрана"));
            refresh();
        }catch(RuntimeException e){
            prefs(this).edit().putString("last","Не удалось включить службу · "+e.getClass().getSimpleName()).apply();
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    public void onDestroy(){
        running=null;handler.removeCallbacksAndMessages(null);detach();
        displays.unregisterDisplayListener(this);unregisterReceiver(receiver);
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
    void schedule(){if(!handler.hasCallbacks(check))handler.post(check);}
    public void onDisplayAdded(int id){schedule();}
    public void onDisplayChanged(int id){
        Display d=displays.getDisplay(id);
        if((id==displayId||id==coverId)&&(d==null||!isCover(d)||d.getState()!=Display.STATE_ON)){
            resetOnNextOpen("Внешний дисплей выключен");
            if(id==displayId)detach();
        }
        schedule();
    }
    public void onDisplayRemoved(int id){
        if(id==displayId||id==coverId){
            resetOnNextOpen("Внешний дисплей отключён");
            coverId=-1;
            if(id==displayId)detach();
        }
        schedule();
    }
    static boolean recognized(String make,String model,int w,int h){
        String m=model.toUpperCase(Locale.ROOT);
        if(!"samsung".equalsIgnoreCase(make)||!m.matches("SM-F(731|741|761|766|776).*"))return false;
        int a=Math.min(w,h),b=Math.max(w,h);
        return (a==720 && b==748)||(a==948&&b==1048);
    }
    Display cover(){
        for(Display d:displays.getDisplays()){
            if(!d.isValid()||d.getState()!=Display.STATE_ON)continue;
            if(isCover(d))return d;
        }
        return null;
    }
    void refresh(){
        if(!Settings.canDrawOverlays(this)){detach();report("Нет разрешения на показ поверх окон");stopSelf();return;}
        if(!getSystemService(PowerManager.class).isInteractive()||getSystemService(KeyguardManager.class).isKeyguardLocked()){
            if(!startFirst)resetOnNextOpen("Блокировка или сон");
            detach();report("Ожидаю разблокировки");return;
        }
        if(!externalWindows.isEmpty()){
            detach();report("Ожидаю завершения настройки");return;
        }
        Display d=cover();
        if(d==null){
            if(!startFirst)resetOnNextOpen("Внешний дисплей недоступен");
            coverId=-1;returnSmall=false;detach();report("Активный внешний дисплей не виден приложению");return;
        }
        if(coverId>=0&&coverId!=d.getDisplayId())resetOnNextOpen("Внешний дисплей создан заново");
        coverId=d.getDisplayId();
        if(visibleActivity>=0){detach();report("Открыт редактор FlipDeck");return;}
        if(window!=null&&displayId==d.getDisplayId()){
            if(startFirst&&deck!=null){deck.firstGridPage();startFirst=false;}
            return;
        }
        detach();displayId=d.getDisplayId();
        try{
            screen=createDisplayContext(d).createWindowContext(TYPE_APPLICATION_OVERLAY,null);
            screen.setTheme(R.style.DeckTheme);
            wm=screen.getSystemService(WindowManager.class);
            boolean small=returnSmall||prefs(this).getBoolean("nativeCover",false);returnSmall=false;show(small);
        }catch(RuntimeException e){unavailable(e);}
    }
    void unavailable(RuntimeException e){
        detach();report("One UI не открыла окно · "+e.getClass().getSimpleName());
    }
    void setScreenAwake(boolean awake){
        if(deck==null||window!=deck||wm==null)return;
        if(!(window.getLayoutParams() instanceof WindowManager.LayoutParams))return;
        WindowManager.LayoutParams p=(WindowManager.LayoutParams)window.getLayoutParams();
        if(((p.flags&FLAG_KEEP_SCREEN_ON)!=0)==awake)return;
        if(awake)p.flags|=FLAG_KEEP_SCREEN_ON;
        else p.flags&=~FLAG_KEEP_SCREEN_ON;
        try{wm.updateViewLayout(window,p);}
        catch(RuntimeException e){android.util.Log.w("FlipDeck","Cover screen timeout",e);}
    }
    @Override public void interaction(){
        if(deck==null||window!=deck)return;
        setScreenAwake(true);
        int timeout=Settings.System.getInt(getContentResolver(),Settings.System.SCREEN_OFF_TIMEOUT,30000);
        handler.removeCallbacks(screenIdle);
        handler.postDelayed(screenIdle,Math.max(5000L,Math.min(timeout,1800000L)));
    }
    void removeWindow(){
        handler.removeCallbacks(screenIdle);
        handler.removeCallbacks(collapse);
        if(deck!=null){deck.pause();deck=null;}
        if(window!=null)try{wm.removeViewImmediate(window);}catch(RuntimeException ignored){}
        window=null;
    }
    void detach(){removeWindow();displayId=-1;screen=null;wm=null;}
    void show(boolean small){
        if(screen==null)return;
        removeWindow();
        try{
            int size=small?dp(screen,38):WindowManager.LayoutParams.MATCH_PARENT;
            int flags=FLAG_HARDWARE_ACCELERATED;
            if(small)flags|=FLAG_NOT_FOCUSABLE;
            if(!small)flags|=FLAG_LAYOUT_IN_SCREEN|FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS|FLAG_KEEP_SCREEN_ON;
            WindowManager.LayoutParams params=new WindowManager.LayoutParams(size,size,TYPE_APPLICATION_OVERLAY,flags,small?PixelFormat.TRANSLUCENT:PixelFormat.OPAQUE);
            params.gravity=Gravity.TOP|Gravity.LEFT;
            if(small){
                params.y=dp(screen,70);
                Handle button=new Handle(screen);window=button;
                button.setContentDescription("Развернуть FlipDeck");
                button.setOnClickListener(v->show(false));
                button.setOnLongClickListener(v->{stopSelf();return true;});
            }else{
                params.setFitInsetsTypes(0);
                params.layoutInDisplayCutoutMode=LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
                params.systemUiVisibility=View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                Board layout=read(screen);
                if(startFirst){layout.go(0);save(screen,layout);}
                deck=new Deck(screen,layout,new Widgets(screen),this);window=deck;
                deck.start();
            }
            wm.addView(window,params);
            if(!small){startFirst=false;interaction();}
            report(small?"Свёрнуто · удерживай кнопку для выхода":"Сетка открыта · нажми слева, чтобы свернуть");
        }catch(RuntimeException e){unavailable(e);}
    }
    public void edit(){
        if(screen==null)return;
        Context c=screen;show(true);
        launch(c,new Intent(this,MainActivity.class).setAction(EDIT).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }
    public void open(Board.Item item){
        Context c=screen;show(true);
        if(!launch(c,Intent.makeMainActivity(ComponentName.unflattenFromString(item.key))))show(false);
    }
    public void menu(){show(true);}
    public void pages(){if(deck!=null&&deck.settling==null&&!deck.turn(1)){deck.board.go(0);deck.commit();}}
    @Override public void windowReappeared(Deck showing){
        if(deck!=showing||window!=showing)return;
        resetOnNextOpen("Окно внешнего экрана снова видно");
        refresh();
    }
    public void widgetActivityStarted(){
        // Let RemoteViews finish dispatch before removing its window.
        if(deck!=null)handler.post(collapse);
    }
    public void add(int x,int y){edit();}
    public void rows(){edit();}
    public void remove(Board.Item i){edit();}
    public void item(Board.Item i){edit();}
}
