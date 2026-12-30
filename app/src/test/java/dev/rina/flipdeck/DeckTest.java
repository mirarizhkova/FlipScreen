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
