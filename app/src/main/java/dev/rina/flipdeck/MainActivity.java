package dev.rina.flipdeck;

import android.Manifest;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;
import static dev.rina.flipdeck.Ui.*;

public final class MainActivity extends Activity implements Deck.Actions {
    static final int WALL=80,BIND=81,CONFIG=82,WINDOW=83,NOTIFY=84,DEFER=88,STATUS_PERMISSION=89;
    Board board;
    Deck deck;
    Widgets widgets;
    Panel dialog;
    int pending=-1,px,py,pageIndex;
    boolean awaitingOverlay,destroying;
    int widgetStage=CONFIG;
    final Object externalToken=new Object();
    int externalRequest=-1;
    boolean coverWakePending;
    final BroadcastReceiver coverWake=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            if(!folded())return;
            coverWakePending=true;
            if(!Intent.ACTION_SCREEN_OFF.equals(intent.getAction()))resumeCoverPage(intent.getAction());
        }
    };
    void resumeCoverPage(String reason){
        if(deck==null||!deck.live||deck.edit||!folded())return;
        coverWakePending=false;
        deck.firstGridPage();
        CoverService.recordWake(this,"Приложение · "+reason);
    }
    @Override public void windowReappeared(Deck showing){
        if(showing==deck)resumeCoverPage("Окно снова видно");
    }
    void external(int code){
        externalRequest=code;
        CoverService.externalWindow(externalToken,code>=0);
    }
    private void requestScreen(Intent intent,int code){
        external(code);
        try{startActivityForResult(intent,code);}
        catch(RuntimeException e){external(-1);throw e;}
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        if(CoverService.isCover(getWindowManager().getDefaultDisplay())){
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF202C43));
        }else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        getWindow().setNavigationBarContrastEnforced(false);
        getWindow().setStatusBarContrastEnforced(false);
        board=read(this);widgets=new Widgets(this);
        deck=new Deck(this,board,widgets,this);
        deck.edit=CoverService.EDIT.equals(getIntent().getAction())||prefs(this).getString("layout",null)==null;
        if(state!=null){
            external(state.getInt("external",-1));
            pending=state.getInt("id",-1);px=state.getInt("x");py=state.getInt("y");pageIndex=state.getInt("page");
            widgetStage=prefs(this).getInt("addingStage",CONFIG);
            deck.edit=state.getBoolean("edit");awaitingOverlay=state.getBoolean("overlay");
        }
        setContentView(deck);
        IntentFilter wake=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        wake.addAction(Intent.ACTION_SCREEN_ON);wake.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(coverWake,wake);
        if(getWindow().getInsetsController()!=null)getWindow().getInsetsController().show(WindowInsets.Type.statusBars());
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused && CoverService.isCover(getWindowManager().getDefaultDisplay())){
            WindowInsetsController bars=getWindow().getInsetsController();
            if(bars!=null){
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.navigationBars());
            }
        }
    }
    void reloadBoard(){board.replaceWith(read(this));}
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i);
        if(CoverService.EDIT.equals(i.getAction())){reloadBoard();edit();}
    }
    @Override protected void onStart(){
        super.onStart();
        reloadBoard();
        Display d=getWindowManager().getDefaultDisplay();
        CoverService.activeActivity(externalToken,d==null?0:d.getDisplayId());
        deck.start();
        // Direct cover launch uses the Activity, not the overlay service.
        // On a fresh visible session, show the first grid; editing keeps its location.
        resumeCoverPage("Открытие внешнего экрана");
    }
    @Override protected void onResume(){
        super.onResume();
        if(coverWakePending)resumeCoverPage("Возобновление");
        resumeWidget();
        if(awaitingOverlay){
            awaitingOverlay=false;
            if(Settings.canDrawOverlays(this))notifications();else toast(this,"Показ поверх окон выключен");
        }
    }
    @Override protected void onStop(){
        deck.pause();CoverService.activeActivity(externalToken,-1);super.onStop();
    }
    @Override protected void onDestroy(){
        destroying=true;
        if(dialog!=null)dialog.dismiss();if(isFinishing()&&pending>0&&widgetStage!=DEFER)cancelPending();
        external(-1);
        unregisterReceiver(coverWake);
        super.onDestroy();
    }
    @Override public void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("external",externalRequest);out.putInt("id",pending);out.putInt("x",px);out.putInt("y",py);
        out.putInt("page",pageIndex);out.putBoolean("edit",deck.edit);out.putBoolean("overlay",awaitingOverlay);
    }
    private void back(){
        if(dialog!=null&&dialog.isShowing()){dialog.dismiss();return;}
        if(deck.inbox){deck.turn(1);return;}
        if(deck.edit){deck.edit=false;deck.commit();return;}
        finish();
    }
    @Override public void onBackPressed(){back();}
    Panel panel(String title){
        if(dialog!=null)dialog.dismiss();return dialog=new Panel(this,title);
    }
    public void edit(){deck.edit=true;deck.rebuild();}
    public void menu(){
        String mode=CoverService.running==null?"Поверх экрана":"Поверх экрана   •   Вкл.";
        panel("FlipDeck").option(deck.edit?"Завершить правку":"Изменить сетку",true,()->{deck.edit=!deck.edit;deck.commit();})
            .option("Скругление виджетов",this::roundness)
            .option(mode,this::overlay)
            .option("Доступ к уведомлениям",this::noticeSettings)
            .option("Строка состояния",this::statusSettings)
            .option("Начальный экран",this::nativeSettings)
            .option("Обои",this::wallpaper)
            .option("Экраны",this::pages)
            .option("Как пользоваться",this::help)
            .option("Закрыть FlipDeck",this::finish).show();
    }
    boolean folded(){return CoverService.isCover(getWindowManager().getDefaultDisplay());}
    void noticeSettings(){
        if(folded()){toast(this,"Открой этот пункт на раскрытом телефоне");return;}
        panel("Уведомления").note("Android разрешит FlipDeck читать уведомления, включая личные сообщения. Содержимое используется только для показа на устройстве.")
            .note("С первой страницы проведи вправо. Нажми на текст для раскрытия или × для скрытия только в FlipDeck.")
            .option("Открыть доступ в Android",true,()->{
                try{requestScreen(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),86);}
                catch(RuntimeException e){toast(this,"Найди доступ к уведомлениям в настройках Android");}
            }).show();
    }
    void statusSettings(){
        ArrayList<String> missing=new ArrayList<>();
        if(checkSelfPermission(Manifest.permission.READ_PHONE_STATE)!=PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.READ_PHONE_STATE);
        if(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.BLUETOOTH_CONNECT);
        Panel p=panel("Строка состояния")
            .note("Время, заряд, Wi-Fi, VPN, авиарежим, будильник, звук, NFC и энергосбережение показываются автоматически. Значки уведомлений доступны с разрешением на уведомления.")
            .note("Для уровня сигнала SIM и типа мобильной сети Android может запросить доступ к состоянию телефона; для Bluetooth — доступ к устройствам поблизости. FlipDeck не читает номера, звонки или содержимое устройств.");
        if(!missing.isEmpty())p.option("Разрешить индикаторы сети и Bluetooth",true,()->{
            if(folded()){toast(this,"Раскрой телефон для разрешений");return;}
            external(STATUS_PERMISSION);
            try{requestPermissions(missing.toArray(new String[0]),STATUS_PERMISSION);}
            catch(RuntimeException e){external(-1);toast(this,"Открой разрешения FlipDeck в настройках");}
        });
        else p.note("Разрешения на индикаторы предоставлены.");
        p.option("Готово",()->{}).show();
    }
    void nativeSettings(){
        if(folded()){toast(this,"Открой этот пункт на раскрытом телефоне");return;}
        boolean nativeMode=prefs(this).getBoolean("nativeCover",false);
        panel("Начальный экран")
            .note("После разблокировки можно начать с сетки FlipDeck или оставить One UI и открывать сетку кнопкой с точками.")
            .option(nativeMode?"При запуске показывать сетку":"При запуске оставлять One UI",true,()->{
                prefs(this).edit().putBoolean("nativeCover",!nativeMode).apply();
                toast(this,nativeMode?"Сначала сетка FlipDeck":"Сначала внешний экран One UI");
            }).show();
    }
    void help(){
        panel("Управление")
            .note("Удерживай свободное место для правки. Нажми «+», выбери приложение или виджет. Чтобы переместить элемент, сразу потяни его в нужную ячейку.")
            .note("Нажатие на виджет в редакторе меняет размер. Минус в углу убирает элемент. Листай экраны влево и вправо.")
            .note("В режиме поверх экрана нажми на четыре точки для сворачивания. Удержание маленькой кнопки завершит службу.")
            .option("Понятно",true,()->{}).show();
    }
    public void pages(){
        Panel p=panel("Экраны").option("＋  Добавить экран",true,()->{board.add();edit();deck.commit();});
        for(int i=0;i<board.pages.size();i++){
            int n=i;Board.Page page=board.pages.get(n);
            p.option((n==board.current?"✓   ":"")+"Экран "+(n+1)+"    ·    "+page.cols+" × "+page.rows,()->{deck.inbox=false;board.go(n);deck.commit();});
        }
        if(board.pages.size()>1)p.option("Удалить текущий экран",()->{
            panel("Удалить экран "+(board.current+1)+"?")
                .note("Все его ярлыки и виджеты будут убраны. Приложения останутся на телефоне.")
                .option("Удалить",true,()->{
                    for(Board.Item i:board.page().items)widgets.release(i.widgetId);
                    board.delete();deck.commit();
                }).option("Отмена",this::pages).show();
        });
        p.show();
    }
    public void rows(){gridSettings(board.page().cols,board.page().rows);}
    private void gridSettings(int cols,int rows){
        Panel p=panel("Размер сетки");
        final int[] size={cols,rows};
        View preview=new View(this){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){
                float pitch=Math.min(getWidth()/(float)(size[0]+1),getHeight()/(float)(size[1]+1));
                float x=(getWidth()-pitch*size[0])/2,y=(getHeight()-pitch*size[1])/2;
                float inset=pitch*.075f;
                paint.setColor(0xB05B91FF);
                for(int r=0;r<size[1];r++)for(int c=0;c<size[0];c++)
                    canvas.drawRoundRect(x+c*pitch+inset,y+r*pitch+inset,
                            x+(c+1)*pitch-inset,y+(r+1)*pitch-inset,pitch*.2f,pitch*.2f,paint);
            }
        };
        p.body.addView(preview,p.rowLp(dp(this,80)));
        Face.slider(p,"Столбцы",Board.MIN_DIM,Board.MAX_DIM,cols,n->{size[0]=n;preview.invalidate();});
        Face.slider(p,"Ряды",Board.MIN_DIM,Board.MAX_DIM,rows,n->{size[1]=n;preview.invalidate();});
        p.option("Применить",true,()->{
            if(board.page().resize(size[0],size[1]))deck.commit();
            else{toast(this,"Элементы не помещаются. Освободи место или уменьши виджеты.");gridSettings(size[0],size[1]);}
        }).show();
    }
    void roundness(){
        Panel p=panel("Скругление виджетов");
        final int[] radius={board.radius};
        TextView preview=label(this,"Предпросмотр",15,WHITE);
        preview.setBackground(glass(this,0xFF31597B,radius[0]));
        p.body.addView(preview,p.rowLp(dp(this,102)));
        Face.slider(p,"Радиус, dp",0,Board.MAX_RADIUS,radius[0],n->{
            radius[0]=n;preview.setBackground(glass(this,0xFF31597B,n));
        });
        p.note("Один внешний радиус на всех страницах. Маленькие карточки ограничены половиной меньшей стороны; внутренний рисунок задаётся приложением.");
        p.option("Применить",true,()->{board.radius=radius[0];deck.commit();}).show();
    }
    public void add(int x,int y){
        panel("Добавить").option("Приложение",true,()->apps(x,y))
            .option("Виджет Android",()->providers(x,y))
            .option("Часы",()->{
                int w=Math.min(3,board.page().cols),h=Math.min(2,board.page().rows);
                Board.Item clock=new Board.Item(Board.CLOCK,"","Часы",-1,x,y,w,h);
                Face.editor(this,clock,()->{
                    if(!board.page().place(clock,x,y,w,h,false)){
                        board.add();board.page().place(clock,0,0,w,h,false);
                        toast(this,"Часы добавлены на новый экран");
                    }
                    deck.commit();
                });
            }).show();
    }
    public void remove(Board.Item i){
        if(i.widgetId>0)panel("Убрать виджет?").note(i.label)
            .option("Убрать",true,()->erase(i)).option("Отмена",()->{}).show();
        else erase(i);
    }
    private void erase(Board.Item i){if(board.page().items.remove(i)){deck.commit();widgets.release(i.widgetId);}}
    public void item(Board.Item i){
        if(i.isApp()){
            panel(i.label).note("Чтобы переместить, перетащи значок в свободную ячейку.")
                .option("Открыть",true,()->open(i)).option("Убрать с экрана",()->remove(i)).show();
        }else resize(i,i.w,i.h);
    }
    private void resize(Board.Item i,int w,int h){
        Panel p=panel("Размер виджета");
        AppWidgetProviderInfo metadata=i.widgetId>0?widgets.manager.getAppWidgetInfo(i.widgetId):null;
        int[] limits=WidgetSizing.limits(this,metadata,board.page().cols,board.page().rows,i.w,i.h);
        String[] names={"Ширина","Высота"};
        for(int k=0;k<2;k++){
            boolean horizontal=k==0;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            TextView desc=label(this,names[k]+"   "+(horizontal?w:h),15,WHITE);
            row.addView(desc,new LinearLayout.LayoutParams(0,-1,1));
            for(int step:new int[]{-1,1}){
                int nw=horizontal?w+step:w,nh=horizontal?h:h+step;
                TextView change=pill(this,step<0?"−":"＋",false,()->resize(i,nw,nh));
                if(nw<Math.min(limits[0],w)||nw>Math.max(limits[1],w)||nh<Math.min(limits[2],h)||nh>Math.max(limits[3],h)){change.setEnabled(false);change.setAlpha(.32f);}
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(this,47),-1);
                lp.leftMargin=dp(this,7);row.addView(change,lp);
            }
            p.body.addView(row,p.rowLp(dp(this,39)));
        }
        p.option("Применить    "+w+" × "+h,true,()->{
            if(board.page().place(i,i.x,i.y,w,h,false))deck.commit();
            else{toast(this,"Для такого размера нет места");resize(i,w,h);}
        });
        if(Board.CLOCK.equals(i.type))p.option("Шрифт, толщина и цвет",()->Face.editor(this,i,deck::commit));
        if(i.widgetId>0){
            AppWidgetProviderInfo provider=widgets.manager.getAppWidgetInfo(i.widgetId);
            if(SamsungClock.owns(provider))p.option("Заменить на часы FlipDeck",()->{
                Board.Item clock=new Board.Item(Board.CLOCK,"","Часы",-1,i.x,i.y,i.w,i.h);
                Face.editor(this,clock,()->{
                    int index=board.page().items.indexOf(i);
                    if(index<0)return;
                    board.page().items.set(index,clock);deck.commit();widgets.release(i.widgetId);
                });
            });
            if(provider!=null&&provider.configure!=null)p.option("Настройки виджета",()->{
                if(CoverService.isCover(getWindowManager().getDefaultDisplay())){
                    toast(this,"Открой эту настройку на раскрытом телефоне");return;
                }
                external(85);
                try{widgets.host.startAppWidgetConfigureActivityForResult(this,i.widgetId,0,85,null);}
                catch(RuntimeException e){external(-1);toast(this,"Виджет не поддерживает повторную настройку");}
            });
        }
        p.option("Убрать с экрана",()->remove(i)).show();
    }
    public void open(Board.Item i){
        ComponentName name=ComponentName.unflattenFromString(i.key);
        if(name!=null && launch(this,Intent.makeMainActivity(name)))widgetActivityStarted();
    }
    public void widgetActivityStarted(){
        CoverService service=CoverService.running;
        if(service!=null&&service.cover()!=null)service.returnSmall=true;
    }
    void apps(int x,int y){
        PackageManager pm=getPackageManager();
        ArrayList<Panel.Choice> list=new ArrayList<>();
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for(ResolveInfo info:pm.queryIntentActivities(query,0)){
            ActivityInfo a=info.activityInfo;
            if(!a.exported||getPackageName().equals(a.packageName))continue;
            String name=info.loadLabel(pm).toString();String key=new ComponentName(a.packageName,a.name).flattenToString();
            list.add(new Panel.Choice(name,"",()->info.loadIcon(pm),()->insert(Board.APP,key,name,-1,x,y,1,1)));
        }
        choose(list,"Приложения");
    }
    void providers(int x,int y){
        PackageManager pm=getPackageManager();
        ArrayList<Panel.Choice> list=new ArrayList<>();
        for(AppWidgetProviderInfo info:widgets.manager.getInstalledProviders()){
            if(info.provider.getPackageName().equals(getPackageName()))continue;
            try{
                String name=info.loadLabel(pm);if(name==null)name=info.provider.getShortClassName();
                String desc=info.provider.getPackageName();
                try{desc=pm.getApplicationLabel(pm.getApplicationInfo(desc,0)).toString();}catch(PackageManager.NameNotFoundException ignored){}
                if(info.targetCellWidth>0)desc+="    "+info.targetCellWidth+" × "+info.targetCellHeight;
                list.add(new Panel.Choice(name,desc,()->info.loadIcon(this,0),()->bind(info,x,y)));
            }catch(RuntimeException ignored){}
        }
        choose(list,"Виджеты Android");
    }
    void choose(ArrayList<Panel.Choice> list,String title){
        if(list.isEmpty()){toast(this,"Android не вернул доступных элементов");return;}
        list.sort((a,b)->a.text.compareToIgnoreCase(b.text));panel(title).picker(list);
    }
    void insert(String type,String key,String label,int id,int x,int y,int w,int h){
        Board.Page page=board.page();
        Board.Item item=new Board.Item(type,key,label==null?"Виджет":label,id,x,y,w,h);
        w=Math.min(page.cols,Math.max(1,w));h=Math.min(page.rows,Math.max(1,h));
        if(!page.place(item,x,y,w,h,false)){
            if(id>0){
                board.add();board.page().place(item,0,0,w,h,false);
                deck.commit();toast(this,"Виджет добавлен на новый экран");return;
            }
            if(!page.place(item,x,y,1,1,true)){widgets.release(id);toast(this,"Ячейка занята");return;}
            toast(this,"Добавлено 1 × 1. Нажми для изменения размера");
        }
        deck.commit();
    }
    void widgetEvent(String message){
        String line=message+" · id="+pending+" · стадия="+widgetStage;
        android.util.Log.i("FlipDeck",line);
        SharedPreferences p=prefs(this);
        String previous=p.getString("widgetDebug","");
        String combined=previous+"\n"+line;
        p.edit().putString("widgetDebug",combined.substring(Math.max(0,combined.length()-1600))).apply();
    }
    void persistWidget(int stage){
        widgetStage=stage;
        prefs(this).edit().putInt("adding",pending).putInt("addingX",px).putInt("addingY",py)
            .putInt("addingPage",pageIndex).putInt("addingStage",stage).apply();
    }
    void bind(AppWidgetProviderInfo info,int x,int y){
        if(externalRequest>=0){toast(this,"Сначала заверши открытую настройку");return;}
        if(pending<=0)restoreWidget();
        if(pending>0){
            if(board.hasWidget(pending)){clearWidgetRequest();pending=-1;}
            else if(widgets.manager.getAppWidgetInfo(pending)==null)cancelPending();
            else{confirmWidget();return;}
        }
        px=x;py=y;pageIndex=board.current;
        try{
            pending=widgets.host.allocateAppWidgetId();
            persistWidget(BIND);widgetEvent("Выбран "+info.provider.flattenToShortString());
            Bundle options=WidgetSizing.options(this,info,board.page().cols,board.page().rows);
            if(widgets.manager.bindAppWidgetIdIfAllowed(pending,info.provider,options))configure();
            else requestScreen(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pending)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS,options),BIND);
        }catch(RuntimeException e){widgetEvent("Ошибка привязки "+e.getClass().getSimpleName());cancelPending();toast(this,"Android не разрешил добавление виджета");}
    }
    void resumeWidget(){
        if(externalRequest>=0)return;
        SharedPreferences p=prefs(this);
        // Migrate old deferred Samsung configurations into the general widget flow.
        if(p.getInt("adding",-1)<=0&&p.getInt("clockId",-1)>0){
            pending=p.getInt("clockId",-1);px=p.getInt("clockX",0);py=p.getInt("clockY",0);pageIndex=p.getInt("clockPage",0);
            persistWidget(DEFER);p.edit().remove("clockId").apply();
        }
        if(pending<=0)restoreWidget();
        if(pending<=0)return;
        if(board.hasWidget(pending)){clearWidgetRequest();pending=-1;return;}
        if(widgetStage==DEFER && folded())return;
        if(dialog!=null&&dialog.isShowing())return;
        if(widgetStage==BIND||widgetStage==DEFER)configure();
        else confirmWidget();
    }
    void restoreWidget(){
        SharedPreferences p=prefs(this);
        pending=p.getInt("adding",-1);px=p.getInt("addingX",0);py=p.getInt("addingY",0);
        pageIndex=p.getInt("addingPage",board.current);widgetStage=p.getInt("addingStage",CONFIG);
    }
    void clearWidgetRequest(){
        if(prefs(this).getInt("adding",-1)==pending)prefs(this).edit().remove("adding").remove("addingX")
            .remove("addingY").remove("addingPage").remove("addingStage").apply();
    }
    void cancelPending(){
        if(pending<=0)return;
        widgetEvent("Добавление завершено без сохранения");
        clearWidgetRequest();
        if(!board.hasWidget(pending))widgets.release(pending);
        pending=-1;widgetStage=CONFIG;
    }
    void confirmWidget(){
        if(pending<=0)return;
        if(widgets.manager.getAppWidgetInfo(pending)==null){
            cancelPending();toast(this,"Android не сохранил привязку виджета");return;
        }
        int id=pending;
        Panel p=panel("Добавить виджет?").note("Настройка закрылась без подтверждения. Виджет привязан к FlipDeck; его содержимое может требовать настройки.")
            .option("Добавить",true,this::finishWidget).option("Отменить",this::cancelPending);
        p.setOnDismissListener(v->{if(!destroying&&!p.chosen&&dialog==p&&pending==id)cancelPending();});
        p.show();
    }
    void configure(){
        AppWidgetProviderInfo info=widgets.manager.getAppWidgetInfo(pending);
        if(info==null){cancelPending();toast(this,"Виджет недоступен");return;}
        widgetEvent("Привязка подтверждена");
        if(info.configure==null||(info.widgetFeatures&AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL)!=0){
            finishWidget();return;
        }
        if(folded()){
            persistWidget(DEFER);int id=pending;pending=-1;
            Panel notice=panel("Настройка виджета").note("Раскрой телефон и открой FlipDeck. Настройка продолжится на большом экране.")
                .option("Отменить добавление",()->{restoreWidget();if(pending==id)cancelPending();});
            notice.setCanceledOnTouchOutside(false);notice.show();return;
        }
        Board.Page target=pageIndex>=0&&pageIndex<board.pages.size()?board.pages.get(pageIndex):board.page();
        Bundle options=WidgetSizing.options(this,info,target.cols,target.rows);
        try{widgets.manager.updateAppWidgetOptions(pending,options);}
        catch(RuntimeException e){widgetEvent("Размеры не отправлены "+e.getClass().getSimpleName());}
        persistWidget(CONFIG);widgetEvent("Открыта настройка");
        external(CONFIG);
        try{widgets.host.startAppWidgetConfigureActivityForResult(this,pending,0,CONFIG,null);}
        catch(RuntimeException e){
            external(-1);widgetEvent("Не открылась настройка "+e.getClass().getSimpleName());
            confirmWidget();
        }
    }
    void finishWidget(){
        AppWidgetProviderInfo info=widgets.manager.getAppWidgetInfo(pending);
        if(info==null){cancelPending();toast(this,"Виджет недоступен после настройки");return;}
        if(board.hasWidget(pending)){clearWidgetRequest();pending=-1;return;}
        if(!board.go(pageIndex))board.add();
        int id=pending;deck.edit=true;
        int[] size=WidgetSizing.initial(this,info,board.page().cols,board.page().rows);
        String caption;
        try{caption=info.loadLabel(getPackageManager());}
        catch(RuntimeException e){caption=info.provider.getShortClassName();}
        insert(Board.WIDGET,info.provider.flattenToString(),caption,id,px,py,size[0],size[1]);
        if(board.hasWidget(id)){
            widgetEvent("Виджет сохранён на экране "+(board.current+1));
            clearWidgetRequest();pending=-1;widgetStage=CONFIG;
            toast(this,"Виджет добавлен · экран "+(board.current+1));
        }else{cancelPending();toast(this,"Не удалось разместить виджет");}
    }
    void wallpaper(){
        panel("Обои").option("Системные на большом экране","system".equals(board.wall),()->setWall("system",""))
            .option("Фото, GIF или видео",!board.uri.isEmpty(),()->{
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"})
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try{requestScreen(i,WALL);}catch(RuntimeException e){toast(this,"Выбор файла недоступен");}
            }).option("Сумерки","dusk".equals(board.wall),()->setWall("dusk",""))
            .note("При выборе системных обоев на внешнем экране будет фон «Сумерки». Для своих обоев на обоих экранах выбери фото, GIF, WebP или видео без звука.").show();
    }
    void setWall(String key,String uri){
        String previous=board.uri;board.wall=key;board.uri=uri;deck.commit();
        if(!previous.isEmpty()&&!previous.equals(uri))try{getContentResolver().releasePersistableUriPermission(
                Uri.parse(previous),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==externalRequest)external(-1);
        if(request==WALL&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri uri=data.getData();
            try{
                String type=getContentResolver().getType(uri);
                if(type==null||!(type.startsWith("image/")||type.startsWith("video/"))){toast(this,"Выбери фото или видео");return;}
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                setWall(type.startsWith("video/")?"video":"image",uri.toString());
            }catch(RuntimeException e){toast(this,"Выбери файл в памяти телефона");}
        }
        if((request==BIND||request==CONFIG)&&pending<=0)restoreWidget();
        if((request==BIND||request==CONFIG)&&pending>0){
            if(widgetStage!=request)return;
            int returnedId=data==null?pending:data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pending);
            widgetEvent("Результат "+request+" = "+result+" · id "+returnedId);
            if(returnedId!=pending&&returnedId!=AppWidgetManager.INVALID_APPWIDGET_ID){confirmWidget();return;}
            if(request==CONFIG&&result!=RESULT_OK)confirmWidget();
            else if(result!=RESULT_OK)cancelPending();
            else if(request==BIND)configure();else finishWidget();
        }
    }
    void overlay(){
        boolean on=CoverService.running!=null;
        Panel p=panel("Поверх экрана");
        if(on)p.option("Выключить",true,()->{stopService(new Intent(this,CoverService.class));toast(this,"Выключено");});
        else p.option("Включить",true,this::requestOverlay);
        p.note("После разблокировки сложенного Flip появится сетка, если One UI разрешит доступ к дисплею. Четыре точки сворачивают окно. Удерживай свёрнутую кнопку для выхода.")
         .note("Android запросит доступ «Поверх других приложений». Уведомление с кнопкой остановки можно разрешить отдельно.")
         .option("Проверить дисплеи",this::diagnostic).show();
    }
    void diagnostic(){
        StringBuilder text=new StringBuilder(Build.MODEL+"  ·  Android "+Build.VERSION.RELEASE+"\n");
        for(Display d:getSystemService(DisplayManager.class).getDisplays()){
            Display.Mode m=d.getMode();text.append("Экран ").append(d.getDisplayId()).append("   ")
                .append(m.getPhysicalWidth()).append(" × ").append(m.getPhysicalHeight())
                .append(d.getState()==Display.STATE_ON?"   вкл.":"   выкл.").append("\n");
        }
        text.append("Поверх окон  ·  ").append(Settings.canDrawOverlays(this)?"разрешено":"выключено");
        panel("Диагностика").note(text.toString()).note("Служба  ·  "+(CoverService.running==null?"выключена":"активна"))
            .note("Последнее событие\n"+prefs(this).getString("last","Служба ещё не запускалась"))
            .note("Попытка показа\n"+prefs(this).getString("attempt","Дисплей пока не обнаружен"))
            .note("Возврат на первый экран\n"+prefs(this).getString("coverWake","Нет событий"))
            .note("Последнее действие виджета\n"+prefs(this).getString("widgetAction","Нет событий"))
            .note("Добавление виджетов\n"+prefs(this).getString("widgetDebug","Нет событий"))
            .option("Назад",true,this::overlay).show();
    }
    void requestOverlay(){
        if(Settings.canDrawOverlays(this)){notifications();return;}
        try{
            awaitingOverlay=true;
            requestScreen(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),WINDOW);
        }catch(RuntimeException e){awaitingOverlay=false;toast(this,"Открой в настройках «Поверх других приложений»");}
    }
    void notifications(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
        else enable();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==NOTIFY)enable();
        if(code==STATUS_PERMISSION){external(-1);deck.rebuild();}
    }
    void enable(){
        try{
            startForegroundService(new Intent(this,CoverService.class));
            toast(this,"Сложи телефон и разблокируй внешний экран");
        }catch(RuntimeException e){toast(this,"Android не разрешил запустить службу");}
    }
}
