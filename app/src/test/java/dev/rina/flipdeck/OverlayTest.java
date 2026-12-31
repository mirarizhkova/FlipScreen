package dev.rina.flipdeck;
import android.app.*;
import android.content.*;
import android.view.*;
import android.os.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.android.controller.ServiceController;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ru-rRU-w374dp-h360dp-land-xhdpi")
public class OverlayTest {
    private ServiceController<CoverService> startCover(){
        ShadowBuild.setManufacturer("samsung");ShadowBuild.setModel("SM-F741B");
        ShadowSettings.setCanDrawOverlays(true);
        ServiceController<CoverService> controller=Robolectric.buildService(CoverService.class).create();
        CoverService service=controller.get();
        shadowOf(service.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(service.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        service.refresh();
        return controller;
    }

    @Test public void systemWallpaperCannotRevealUnderlyingWindow(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            assertNotNull(service.deck);
            WindowManager.LayoutParams params=(WindowManager.LayoutParams)service.window.getLayoutParams();
            assertEquals(0,params.flags & WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            assertEquals(android.graphics.PixelFormat.OPAQUE,params.format);
            assertEquals("system",service.deck.board.wall);
            assertTrue(service.deck.wall.solid);
            assertEquals(android.graphics.PixelFormat.OPAQUE, service.deck.wall.getBackground().getOpacity());
            service.menu();
            assertEquals(android.graphics.PixelFormat.TRANSLUCENT,
                ((WindowManager.LayoutParams)service.window.getLayoutParams()).format);
        }finally{controller.destroy();}
    }

    private static boolean keepsScreenOn(CoverService service){
        return ((((WindowManager.LayoutParams)service.window.getLayoutParams()).flags
                & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)!=0);
    }
    @Test public void activeCoverRenewsScreenOnAndReturnsToIdleTimeout(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            android.provider.Settings.System.putInt(service.getContentResolver(),
                android.provider.Settings.System.SCREEN_OFF_TIMEOUT,15000);
            service.menu();service.window.performClick();
            assertTrue(keepsScreenOn(service));
            ShadowLooper main=shadowOf(Looper.getMainLooper());
            main.idleFor(java.time.Duration.ofSeconds(10));
            MotionEvent event=MotionEvent.obtain(0,10000,MotionEvent.ACTION_DOWN,30,30,0);
            service.deck.dispatchTouchEvent(event);event.recycle();
            main.idleFor(java.time.Duration.ofSeconds(10));
            assertTrue(keepsScreenOn(service));
            main.idleFor(java.time.Duration.ofSeconds(6));
            assertFalse(keepsScreenOn(service));
            event=MotionEvent.obtain(0,26000,MotionEvent.ACTION_DOWN,30,30,0);
            service.deck.dispatchTouchEvent(event);event.recycle();
            assertTrue(keepsScreenOn(service));
            service.menu();assertFalse(keepsScreenOn(service));
        }finally{controller.destroy();}
    }
    @Test public void widgetSetupSurvivesStopAndDisplayChanges(){
        ServiceController<CoverService> controller=startCover();
        try(org.robolectric.android.controller.ActivityController<MainActivity> editor=
                Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=editor.get();
            CoverService service=controller.get();
            for(int code:new int[]{MainActivity.BIND, MainActivity.CONFIG, MainActivity.WALL}){
                a.external(code);editor.pause().stop();
                service.refresh();assertNull(service.window);
                service.onDisplayChanged(0);
                android.os.Looper main=android.os.Looper.getMainLooper();
                shadowOf(main).idleFor(java.time.Duration.ofMillis(500));
                assertNull(service.window);
                editor.restart().start();
                a.onActivityResult(code,Activity.RESULT_CANCELED,null);
                assertEquals(-1,a.externalRequest);
                editor.resume();
                service.refresh();assertNull(service.window);
            }
            editor.pause().stop();
            service.refresh();assertNotNull(service.deck);
        }finally{controller.destroy();}
    }

    @Test public void unlockShowsWithoutWaiting(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            service.detach();service.receiver.onReceive(service,new Intent(Intent.ACTION_USER_PRESENT));
            assertNotNull(service.deck);
            service.detach();Ui.prefs(service).edit().putBoolean("nativeCover",true).apply();
            service.receiver.onReceive(service,new Intent(Intent.ACTION_USER_PRESENT));
            assertTrue(service.window instanceof Ui.Handle);
        }finally{controller.destroy();}
    }
    @Test public void widgetOnlyCollapsesForActivity(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            assertEquals(0,((WindowManager.LayoutParams)service.window.getLayoutParams()).flags
                    & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            java.util.List<IntentSender> sent=new java.util.ArrayList<>();
            Context base=new ContextWrapper(service.screen){
                @Override public void startIntentSender(IntentSender sender,Intent fill,int mask,
                        int values,int extra,Bundle options) throws IntentSender.SendIntentException {
                    sent.add(sender);
                    if(sent.size()==3)throw new IntentSender.SendIntentException();
                }
            };
            Context context=new Widgets.WidgetContext(base,service::widgetActivityStarted){
                // Robolectric substitutes a Java fake for the platform binder.
                @Override PendingIntent pendingIntent(IntentSender sender){
                    return ((org.robolectric.fakes.RoboIntentSender)sender).getPendingIntent();
                }
            };
            PendingIntent open=PendingIntent.getActivity(service,12,new Intent(service,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
            for(PendingIntent action:new PendingIntent[]{
                    PendingIntent.getBroadcast(service,10,new Intent("play"),PendingIntent.FLAG_IMMUTABLE),
                    PendingIntent.getService(service,11,new Intent(service,CoverService.class),PendingIntent.FLAG_IMMUTABLE),
                    open,open}){
                android.widget.RemoteViews views=new android.widget.RemoteViews(service.getPackageName(),
                        android.R.layout.simple_list_item_1);
                views.setOnClickPendingIntent(android.R.id.text1,action);
                View target=views.apply(context,new android.widget.FrameLayout(context));
                int before=sent.size();
                assertTrue(target.performClick());
                assertEquals(before+1,sent.size());
                assertEquals(action.getIntentSender(),sent.get(before));
                shadowOf(Looper.getMainLooper()).idle();
                if(sent.size()<4)assertNotNull(service.deck);
                String result=Ui.prefs(service).getString("widgetAction","");
                assertTrue(result,result.contains(sent.size()<3?"Команда без открытия окна":
                        sent.size()==3?"Ошибка отправки":"Запрос открытия окна"));
            }
            assertTrue(service.window instanceof Ui.Handle);
            assertTrue((((WindowManager.LayoutParams)service.window.getLayoutParams()).flags
                    & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)!=0);
        }finally{controller.destroy();}
    }
    @Test public void unlockAlwaysStartsOnFirstGridPage(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            service.deck.board.add();
            Ui.save(service,service.deck.board);
            service.deck.commit();
            assertEquals(1,service.deck.board.current);
            service.menu();service.window.performClick();
            assertEquals(1,service.deck.board.current);
            service.receiver.onReceive(service,new Intent(Intent.ACTION_SCREEN_OFF));
            assertNull(service.window);
            service.receiver.onReceive(service,new Intent(Intent.ACTION_USER_PRESENT));
            assertNotNull(service.deck);
            assertEquals(0,service.deck.board.current);
            assertFalse(service.deck.inbox);
            assertEquals(2,service.deck.board.pages.size());
        }finally{controller.destroy();}
    }
    @Test public void unlockFromNotificationsStartsOnFirstGridPage(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            service.deck.board.add();Ui.save(service,service.deck.board);
            service.deck.board.go(0);Ui.save(service,service.deck.board);
            service.deck.inbox=true;service.deck.rebuild();
            service.receiver.onReceive(service,new Intent(Intent.ACTION_SCREEN_OFF));
            service.receiver.onReceive(service,new Intent(Intent.ACTION_USER_PRESENT));
            assertNotNull(service.deck);
            assertEquals(0,service.deck.board.current);
            assertFalse(service.deck.inbox);
        }finally{controller.destroy();}
    }
    @Test public void coverDisplayRemovedAndRecreatedResetsNavigation(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            service.deck.board.add();Ui.save(service,service.deck.board);service.deck.commit();
            assertEquals(1,service.deck.board.current);
            int oldId=service.displayId;
            // Folded displays can disappear/reappear without a global SCREEN_OFF.
            service.onDisplayRemoved(oldId);
            assertNull(service.window);
            service.refresh();
            assertNotNull(service.deck);
            assertEquals(0,service.deck.board.current);
            assertEquals(0,Ui.read(service).current);
            assertEquals(2,service.deck.board.pages.size());
        }finally{controller.destroy();}
    }
    @Test public void screenOnWithoutScreenOffOrUserPresentResetsNavigation(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            service.deck.board.add();Ui.save(service,service.deck.board);service.deck.commit();
            assertEquals(1,service.deck.board.current);
            // Samsung may signal wake without delivering the preceding off broadcast.
            service.receiver.onReceive(service,new Intent(Intent.ACTION_SCREEN_ON));
            assertNotNull(service.deck);
            assertEquals(0,service.deck.board.current);
            assertFalse(service.deck.inbox);
        }finally{controller.destroy();}
    }
    @Test public void screenOnWithCollapsedHandleResetsNextGrid(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            service.deck.board.add();Ui.save(service,service.deck.board);service.deck.commit();
            service.menu();assertNull(service.deck);
            service.receiver.onReceive(service,new Intent(Intent.ACTION_SCREEN_ON));
            if(service.deck==null)service.window.performClick();
            assertNotNull(service.deck);
            assertEquals(0,service.deck.board.current);
        }finally{controller.destroy();}
    }
    @Test public void coverActivityResetsAfterWakeAndReenterButEditorKeepsPage(){
        ShadowBuild.setManufacturer("samsung");ShadowBuild.setModel("SM-F741B");
        try(org.robolectric.android.controller.ActivityController<MainActivity> ctl=
                Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();assertTrue(a.folded());
            a.deck.edit=false;
            a.board.add();a.deck.commit();
            assertEquals(1,a.board.current);
            a.coverWake.onReceive(a,new Intent(Intent.ACTION_SCREEN_ON));
            assertEquals(0,a.board.current);
            a.board.go(1);a.deck.commit();
            ctl.pause().stop().restart().start().resume();
            assertEquals(0,a.board.current);
            a.deck.edit=true;a.board.go(1);a.deck.commit();
            a.coverWake.onReceive(a,new Intent(Intent.ACTION_SCREEN_ON));
            assertEquals(1,a.board.current);
        }
    }
    @Test public void overlayWindowReappearanceResetsWithoutBroadcast(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            service.deck.board.add();Ui.save(service,service.deck.board);service.deck.commit();
            assertEquals(1,service.deck.board.current);
            service.windowReappeared(service.deck);
            assertEquals(0,service.deck.board.current);
            assertEquals(0,Ui.read(service).current);
            assertFalse(service.deck.inbox);
        }finally{controller.destroy();}
    }
    @Test public void virtualCoverAndLock(){
        ShadowBuild.setManufacturer("samsung");ShadowBuild.setModel("SM-F741B");
        ShadowSettings.setCanDrawOverlays(true);
        ServiceController<CoverService> controller=Robolectric.buildService(CoverService.class).create();
        CoverService service=controller.get();
        try{
            shadowOf(service.getSystemService(PowerManager.class)).setIsInteractive(true);
            KeyguardManager keyguard=service.getSystemService(KeyguardManager.class);
            shadowOf(keyguard).setKeyguardLocked(false);
            service.refresh();
            assertNotNull("display · "+service.last,service.cover());
            assertNotNull("overlay · "+service.last,service.deck);
            service.menu();assertNull(service.deck);assertTrue(service.window instanceof Ui.Handle);
            service.window.performClick();assertNotNull(service.deck);
            shadowOf(keyguard).setKeyguardLocked(true);
            service.refresh();assertNull(service.window);
            shadowOf(keyguard).setKeyguardLocked(false);
            service.refresh();assertNotNull(service.window);
            ShadowSettings.setCanDrawOverlays(false);
            service.refresh();assertNull(service.window);
        }finally{controller.destroy();}
    }
}
