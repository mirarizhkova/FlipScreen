package dev.rina.flipdeck;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import java.io.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ru-rRU-w374dp-h360dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DeckTest {
    static void layout(Deck d,int w,int h){
        d.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        d.layout(0,0,w,h);d.rebuild();
        d.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        d.layout(0,0,w,h);
    }
    static void render(View v,String name) throws Exception {
        if(System.getProperty("flip.screens")==null)return;
        Bitmap bmp=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bmp));
        try(FileOutputStream f=new FileOutputStream(System.getProperty("flip.screens")+"/"+name+".png")){
            bmp.compress(Bitmap.CompressFormat.PNG,100,f);
        }
    }
    static void touch(Grid g,int type,float x,float y){
        MotionEvent e=MotionEvent.obtain(20,30,type,x,y,0);g.dispatchTouchEvent(e);e.recycle();
    }
    @Test public void clockSelectionAndScale(){
        assertTrue(SamsungClock.rank(".DigitalClockWidgetProvider","Часы")>0);
        assertEquals(0,SamsungClock.rank(".AnalogClockWidget","Аналоговые часы"));
        assertEquals(0,SamsungClock.rank(".DualClockWidget","Dual clock"));
        assertEquals(0,SamsungClock.rank(".AlarmClockWidget","Будильник"));
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.add(0,0);
            assertEquals(3,a.dialog.body.getChildCount());
            assertEquals("Часы",((TextView)a.dialog.body.getChildAt(2)).getText().toString());
            a.dialog.dismiss();
            View one=new View(a),two=new View(a);
            SamsungClock.fit(a,one,212,90,224,100);
            SamsungClock.fit(a,two,424,180,224,100);
            assertEquals(one.getScaleX()*2,two.getScaleX(),.001f);
            assertEquals(two.getScaleX(),two.getScaleY(),.001f);
        }
    }
    @Test public void adjacentWidgetTilesHaveExactlyOneGap() {
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();Board.Page p=new Board.Page();p.rows=5;
            Board.Item[] items={
                new Board.Item(Board.POWER,"","A",-1,0,0,2,2),
                new Board.Item(Board.WIDGET,"","B",-1,2,0,4,1),
                new Board.Item(Board.WIDGET,"","C",-1,2,1,4,1),
                new Board.Item(Board.WIDGET,"","D",-1,0,2,6,2)};
            for(Board.Item item:items)assertTrue(p.place(item,item.x,item.y,item.w,item.h,true));
            for(int[] wh:new int[][]{{641,547},{721,631},{903,807}}){
                Grid g=new Grid(a.deck,wh[0],wh[1],p);
                g.measure(View.MeasureSpec.makeMeasureSpec(wh[0],View.MeasureSpec.EXACTLY),
                          View.MeasureSpec.makeMeasureSpec(wh[1],View.MeasureSpec.EXACTLY));
                g.layout(0,0,wh[0],wh[1]);
                View A=g.findViewWithTag(items[0]),B=g.findViewWithTag(items[1]),
                     C=g.findViewWithTag(items[2]),D=g.findViewWithTag(items[3]);
                int gap=Math.round(Math.min(wh[0]/6,wh[1]/5)*.15f);
                assertEquals(gap,B.getLeft()-A.getRight());
                assertEquals(gap,C.getLeft()-A.getRight());
                assertEquals(gap,C.getTop()-B.getBottom());
                assertEquals(gap,D.getTop()-A.getBottom());
                assertEquals(gap,D.getTop()-C.getBottom());
                assertEquals(A.getTop(),B.getTop());assertEquals(A.getBottom(),C.getBottom());
            }
        }
    }
    @Test public void cardWidgetsShareRoundedOuterOutline(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();Board.Page p=new Board.Page();p.rows=5;
            Board.Item power=new Board.Item(Board.POWER,"","A",-1,0,0,3,2);
            Board.Item widget=new Board.Item(Board.WIDGET,"","B",-1,3,0,3,1);
            assertTrue(p.place(power,0,0,3,2,true));assertTrue(p.place(widget,3,0,3,1,true));
            for(int height:new int[]{547,641}){
                Grid g=new Grid(a.deck,641,height,p);
                g.measure(View.MeasureSpec.makeMeasureSpec(641,View.MeasureSpec.EXACTLY),
                          View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));g.layout(0,0,641,height);
                for(Board.Item item:new Board.Item[]{power,widget}){
                    View v=g.findViewWithTag(item);Outline o=new Outline();
                    assertTrue(v.getClipToOutline());v.getOutlineProvider().getOutline(v,o);
                    float radius=Math.min(Ui.dp(a,24),Math.min(v.getWidth(),v.getHeight())/2f);
                    assertEquals(radius,o.getRadius(),.001f);
                    Rect r=new Rect();assertTrue(o.getRect(r));assertEquals(new Rect(0,0,v.getWidth(),v.getHeight()),r);
                }
            }
        }
    }
    @Test public void gridHasSquareCellsAndIconsScaleWithDensity(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.deck.edit=false;
            Board large=Board.decode("{\"schema\":2,\"pages\":[{\"cols\":2,\"rows\":3,\"items\":[]}]}");
            Board small=Board.decode("{\"schema\":2,\"pages\":[{\"cols\":6,\"rows\":6,\"items\":[]}]}");
            Grid g=new Grid(a.deck,641,547,large.page());
            Grid h=new Grid(a.deck,641,547,small.page());
            assertEquals(182,g.cw,.001);assertEquals(182,g.ch,.001);
            assertEquals(91,h.cw,.001);assertEquals(91,h.ch,.001);
            assertTrue(g.side()>h.side());
            assertEquals(0,g.cellX(139));assertEquals(1,g.cellX(321));assertEquals(-1,g.cellX(0));
            assertEquals(0,g.cellY(1));assertEquals(2,g.cellY(500));
        }
    }
    @Test public void savedGlobalRadiusAppliesToAllPages(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.deck.edit=false;
            for(int radius:new int[]{0,12,36}){
                Board b=Board.decode("{\"schema\":2,\"radius\":"+radius+",\"pages\":[{\"cols\":3,\"rows\":3,\"items\":[]},{\"cols\":4,\"rows\":3,\"items\":[]}]}");
                a.board.replaceWith(b);
                for(Board.Page p:a.board.pages){
                    Board.Item item=new Board.Item(Board.POWER,"","Заряд",-1,0,0,2,2);
                    assertTrue(p.place(item,0,0,2,2,true));
                    Grid g=new Grid(a.deck,641,547,p);
                    g.measure(View.MeasureSpec.makeMeasureSpec(641,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(547,View.MeasureSpec.EXACTLY));
                    g.layout(0,0,641,547);
                    View v=g.findViewWithTag(item);Outline o=new Outline();
                    v.getOutlineProvider().getOutline(v,o);
                    assertEquals(Ui.dp(a,radius),o.getRadius(),.001);
                    assertTrue(v.getClipToOutline());
                }
            }
        }
    }
    @Test public void notificationPanelAndCardsUseGlobalRadius(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.deck.edit=false;
            android.app.Notification n=new android.app.Notification();
            n.extras.putCharSequence(android.app.Notification.EXTRA_TITLE,"Test notification");
            n.extras.putCharSequence(android.app.Notification.EXTRA_TEXT,"Body");
            android.service.notification.StatusBarNotification sbn=new android.service.notification.StatusBarNotification(
                "test","test",9,null,10001,1,0,n,android.os.Process.myUserHandle(),123);
            for(int radius:new int[]{0,12,48}){
                a.board.radius=radius;
                Inbox inbox=new Inbox(a.deck);inbox.card(sbn);
                View card=inbox.list.getChildAt(0);
                assertNotNull(card);
                for(View view:new View[]{inbox,card}){
                    view.layout(0,0,600,240);
                    assertTrue(view.getClipToOutline());
                    Outline outline=new Outline();
                    view.getOutlineProvider().getOutline(view,outline);
                    assertEquals(Ui.dp(a,radius),outline.getRadius(),.001f);
                }
            }
        }
    }
    @Test public void gridAndRadiusControlsSaveAndRestore(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.rows();
            LinearLayout body=a.dialog.body;
            ((SeekBar)((LinearLayout)body.getChildAt(1)).getChildAt(1)).setProgress(4);
            ((SeekBar)((LinearLayout)body.getChildAt(2)).getChildAt(1)).setProgress(3);
            body.getChildAt(3).performClick();
            assertEquals(4,Ui.read(a).page().cols);assertEquals(3,Ui.read(a).page().rows);
            a.roundness();body=a.dialog.body;
            ((SeekBar)((LinearLayout)body.getChildAt(1)).getChildAt(1)).setProgress(12);
            body.getChildAt(3).performClick();
            assertEquals(12,Ui.read(a).radius);
            a.board.add();a.deck.commit();
            ctl.recreate();MainActivity restored=ctl.get();
            assertEquals(12,restored.board.radius);
            assertEquals(2,restored.board.pages.size());
            assertEquals(4,restored.board.page().cols);assertEquals(3,restored.board.page().rows);
        }
    }
    @Test public void providerSizingRespectsNarrowGrid(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            Ui.prefs(a).edit().putFloat("coverGridW",300).putFloat("coverGridH",240).apply();
            android.appwidget.AppWidgetProviderInfo p=new android.appwidget.AppWidgetProviderInfo();
            p.targetCellWidth=6;p.targetCellHeight=5;
            assertArrayEquals(new int[]{2,3},WidgetSizing.initial(a,p,2,3));
            Bundle opts=WidgetSizing.options(a,p,2,3);
            assertEquals(148,opts.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH));
            assertEquals(228,opts.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT));
        }
    }
    @Test public void statusReportsActualBatteryAndAirplaneMode(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            Shadows.shadowOf(a.getSystemService(BatteryManager.class)).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY,73);
            android.provider.Settings.Global.putInt(a.getContentResolver(),android.provider.Settings.Global.AIRPLANE_MODE_ON,1);
            Status status=new Status(a);
            status.refresh();
            String description=String.valueOf(status.getContentDescription());
            assertTrue(description,description.contains("73%"));
            assertTrue(description,description.contains("Авиарежим"));
            android.provider.Settings.Global.putInt(a.getContentResolver(),android.provider.Settings.Global.AIRPLANE_MODE_ON,0);
            status.refresh();
            assertFalse(String.valueOf(status.getContentDescription()).contains("Авиарежим"));
        }
    }
    @Test public void fullBleedBehindNavigation(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            Deck d=ctl.get().deck;d.bottom=66;layout(d,748,720);
            assertEquals(720,d.wall.getHeight());assertEquals(748,d.wall.getWidth());
            assertTrue(d.grid.getBottom()<=654);
        }
    }
    @Test public void styleAndSizing() throws Exception {
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.insert(Board.CLOCK,"","Часы",-1,1,1,3,2);a.item(a.board.page().at(1,1));a.dialog.body.getChildAt(3).performClick();
            LinearLayout body=a.dialog.body;
            ((LinearLayout)body.getChildAt(0)).getChildAt(2).performClick();
            ((SeekBar)((LinearLayout)body.getChildAt(1)).getChildAt(1)).setProgress(82);
            body.getChildAt(5).performClick();
            Board.Item i=Ui.read(a).page().at(1,1);
            assertEquals(82,i.weight);assertEquals(2,i.face);
            Face f=new Face(a,i);f.time="15:58";f.date="ср, 30 дек.";
            int[] area=new int[2];
            for(int j=0;j<2;j++){
                int w=240*(j+1),h=160*(j+1);
                f.layout(0,0,w,h);
                Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                f.draw(new Canvas(bmp));
                for(int x=0;x<w;x++)for(int y=0;y<h;y++)if(Color.alpha(bmp.getPixel(x,y))>100)area[j]++;
            }
            assertTrue(area[0]>100);assertTrue(area[1]>area[0]*3);
        }
    }
    @Test public void largeWidgetGetsAnotherPage(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            a.insert(Board.CLOCK,"","Часы",-1,0,0,6,4);
            a.insert(Board.WIDGET,"com.demo/Player","Player",28,0,4,4,2);
            Board saved=Ui.read(a);assertEquals(1,saved.current);
            assertEquals(4,saved.page().at(0,0).w);assertEquals(28,saved.page().at(0,0).widgetId);
        }
    }
    @Test public void playerWithAmbiguousResult(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            android.appwidget.AppWidgetProviderInfo provider=new android.appwidget.AppWidgetProviderInfo();
            provider.provider=new android.content.ComponentName("dev.test","dev.test.Player");
            provider.targetCellWidth=4;provider.targetCellHeight=2;
            org.robolectric.shadows.ShadowAppWidgetManager m=Shadows.shadowOf(a.widgets.manager);
            m.addInstalledProvider(provider);m.bindAppWidgetId(42,provider.provider);
            Ui.prefs(a).edit().putInt("adding",42).putInt("addingX",1).apply();
            a.onActivityResult(MainActivity.CONFIG,android.app.Activity.RESULT_CANCELED,null);
            assertTrue(a.dialog.isShowing());assertEquals(42,a.pending);
            a.dialog.body.getChildAt(1).performClick();
            assertEquals(42,Ui.read(a).page().at(1,0).widgetId);
            assertFalse(Ui.prefs(a).contains("adding"));
        }
    }
    @Test public void dismissingWidgetConfirmationReleasesPendingRequest(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            android.appwidget.AppWidgetProviderInfo provider=new android.appwidget.AppWidgetProviderInfo();
            provider.provider=new android.content.ComponentName("dev.test","dev.test.Player");
            org.robolectric.shadows.ShadowAppWidgetManager m=Shadows.shadowOf(a.widgets.manager);
            m.addInstalledProvider(provider);m.bindAppWidgetId(42,provider.provider);
            Ui.prefs(a).edit().putInt("adding",42).apply();
            a.onActivityResult(MainActivity.CONFIG,android.app.Activity.RESULT_CANCELED,null);
            assertTrue(a.dialog.isShowing());
            a.dialog.dismiss();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(-1,a.pending);
            assertFalse(Ui.prefs(a).contains("adding"));
        }
    }
    @Test public void newEditorIntentReloadsWholeBoard(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();
            Board saved=Ui.read(a);
            saved.page().place(new Board.Item(Board.APP,"dev.test/.Demo","Demo",-1,0,0,1,1),0,0,1,1,true);
            Ui.save(a,saved);
            a.onNewIntent(new android.content.Intent(CoverService.EDIT));
            assertNotNull(a.board.page().at(0,0));
            assertEquals("Demo",a.board.page().at(0,0).label);
        }
    }
    @Test public void widgetHostsShareOneOwner(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();Widgets other=new Widgets(a);
            assertSame(a.widgets.host,other.host);
            other.start();
            assertFalse(a.widgets.listening);
            a.widgets.stop();
            assertTrue(other.listening);
            other.stop();
        }
    }
    @Test public void inboxSwipeAndReturn(){
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            Deck d=ctl.get().deck;d.edit=false;layout(d,748,720);
            d.slide(250);assertTrue(d.neighbor instanceof Inbox);
            assertEquals(250,d.currentView.getTranslationX(),.1);
            assertEquals(250-d.travel,d.neighbor.getTranslationX(),.1);
            d.releaseSwipe(true);if(d.settling!=null)d.settling.end();
            assertTrue(d.inbox);assertEquals(0,d.board.current);
            assertTrue(d.turn(1));if(d.settling!=null)d.settling.end();
            assertFalse(d.inbox);assertTrue(d.currentView instanceof Grid);
            d.edit=true;d.rebuild();d.slide(300);assertNull(d.neighbor);
        }
    }
    @Test public void localHideAndFilters(){
        android.app.Notification n=new android.app.Notification();
        n.category="transport";n.flags=android.app.Notification.FLAG_ONGOING_EVENT;
        android.service.notification.StatusBarNotification s=new android.service.notification.StatusBarNotification(
            "test","test",9,null,10001,1,0,n,android.os.Process.myUserHandle(),123);
        assertTrue(Inbox.visible(s,false,false));
        assertFalse(Inbox.visible(s,true,false));assertFalse(Inbox.visible(s,false,true));
        NoticeService.hidden.put(s.getKey(),123L);
        assertFalse(Inbox.visible(s,false,false));NoticeService.hidden.clear();
        assertTrue(Inbox.visible(s,false,false));
    }
    @Test public void detectFlip(){
        assertTrue(CoverService.recognized("samsung","SM-F741B",748,720));
        assertTrue(CoverService.recognized("Samsung","SM-F731U1",720,748));
        assertTrue(CoverService.recognized("samsung","SM-F766B",1048,948));
        assertTrue(CoverService.recognized("samsung","SM-F776B",948,1048));
        assertFalse(CoverService.recognized("samsung","SM-F741B",1080,2640));
        assertFalse(CoverService.recognized("samsung","SM-G990B",748,720));
    }
    @Test public void resizeAndRelaunch() throws Exception {
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();Deck d=a.deck;
            a.setWall("dusk","");d.edit=true;layout(d,748,720);
            a.insert(Board.CLOCK,"","Часы",-1,3,3,3,2);
            Board.Item i=d.board.page().at(3,3);a.item(i);
            LinearLayout first=(LinearLayout)a.dialog.body.getChildAt(0);
            first.getChildAt(1).performClick();
            a.dialog.body.getChildAt(2).performClick();
            assertEquals(2,i.w);assertEquals(2,Ui.read(a).page().at(3,3).w);
            a.pages();a.dialog.body.getChildAt(0).performClick();
            assertEquals(2,d.board.pages.size());
            a.insert(Board.POWER,"","Заряд",-1,0,0,1,1);
            ctl.recreate();MainActivity b=ctl.get();
            assertEquals(2,b.board.pages.size());assertEquals(1,b.board.current);
            assertEquals(Board.POWER,b.board.page().at(0,0).type);
            assertEquals("dusk",b.board.wall);
            b.diagnostic();assertTrue(b.dialog.isShowing());b.dialog.dismiss();
        }
    }
    @Test public void editAndSwipe() throws Exception {
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();Deck d=a.deck;d.top=d.bottom=d.left=d.right=0;d.nativeBar=false;
            org.robolectric.Shadows.shadowOf(a.getSystemService(BatteryManager.class)).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY,73);
            a.setWall("dusk","");d.edit=true;
            layout(d,748,720);
            assertNotNull(d.grid);assertEquals(5,d.grid.page.rows);
            render(d,"empty");
            Grid g=d.grid;
            touch(g,MotionEvent.ACTION_DOWN,58,50);touch(g,MotionEvent.ACTION_UP,58,50);
            assertTrue(a.dialog.isShowing());a.dialog.dismiss();
            a.insert(Board.CLOCK,"","Часы",-1,0,0,3,2);
            a.insert(Board.POWER,"","Заряд",-1,4,0,2,1);
            layout(d,748,720);render(d,"edit");
            Board.Item power=a.board.page().at(4,0);assertNotNull(power);
            g=d.grid;
            touch(g,MotionEvent.ACTION_DOWN,4.5f*g.cw,.5f*g.ch);
            touch(g,MotionEvent.ACTION_MOVE,4.5f*g.cw,3.5f*g.ch);
            touch(g,MotionEvent.ACTION_UP,4.5f*g.cw,3.5f*g.ch);
            assertEquals(3,power.y);
            a.item(power);assertTrue(a.dialog.isShowing());a.dialog.dismiss();
            a.board.add();d.edit=false;d.commit();layout(d,748,720);g=d.grid;
            touch(g,MotionEvent.ACTION_DOWN,90,120);touch(g,MotionEvent.ACTION_MOVE,340,120);touch(g,MotionEvent.ACTION_UP,450,120);
            assertEquals(0,a.board.current);
            assertEquals(2,Ui.read(a).page().items.size());
            layout(d,748,720);render(d,"normal");
            layout(d,720,748);render(d,"portrait");
            layout(d,1048,948);render(d,"large");
            layout(d,1080,2640);render(d,"unfolded");
            a.menu();assertTrue(a.dialog.isShowing());a.dialog.dismiss();
            a.overlay();assertTrue(a.dialog.isShowing());a.dialog.dismiss();
            a.pages();assertTrue(a.dialog.isShowing());a.dialog.dismiss();
        }
    }
}
