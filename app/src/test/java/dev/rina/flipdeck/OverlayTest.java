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
