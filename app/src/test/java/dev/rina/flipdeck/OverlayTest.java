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
    @Test public void widgetMediaControlsKeepOverlayVisible(){
        ServiceController<CoverService> controller=startCover();
        try{
            CoverService service=controller.get();
            assertNotNull(service.deck);
            service.widgetTapped();
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300));
            assertNotNull(service.deck);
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
