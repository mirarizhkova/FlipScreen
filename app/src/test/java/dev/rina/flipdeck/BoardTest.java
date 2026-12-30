package dev.rina.flipdeck;
import org.junit.Test;
import static org.junit.Assert.*;
public class BoardTest {
    Board.Item make(int id){return new Board.Item(Board.WIDGET,"com.demo/W","Погода",id,0,0,1,1);}
    @Test public void noOverlapOrClipping(){
        Board b=new Board();Board.Page p=b.page();
        Board.Item a=make(31),z=make(32);
        assertTrue(p.place(a,0,0,3,2,true));
        assertFalse(p.place(z,2,1,2,1,true));assertFalse(p.place(z,-1,2,2,2,true));
        assertFalse(p.place(z,4,4,2,2,true));assertTrue(p.place(z,5,4,2,2,false));
        assertSame(z,p.at(4,3));assertFalse(p.rows(4));assertEquals(5,p.rows);
        assertFalse(p.place(a,0,0,6,5,false));assertEquals(3,a.w);
        assertTrue(p.place(a,0,0,6,3,true));assertEquals(2,p.items.size());
        assertTrue(p.rows(6));assertFalse(p.rows(7));
    }
    @Test public void pagesAndState(){
        Board b=new Board();b.page().place(make(8),2,3,3,1,true);b.add();
        b.page().place(make(9),2,3,2,2,true);b.page().rows(6);
        b.wall="video";b.uri="content://provider/test";
        Board c=Board.decode(b.encode());
        assertEquals(2,c.pages.size());assertEquals(9,c.page().at(2,3).widgetId);
        assertEquals(6,c.page().rows);assertEquals("video",c.wall);assertEquals(b.uri,c.uri);
        assertFalse(c.go(2));assertTrue(c.go(0));assertEquals(8,c.page().at(2,3).widgetId);
        assertTrue(c.delete());assertEquals(9,c.page().at(2,3).widgetId);
        assertFalse(c.delete());assertEquals(1,Board.decode("broken").pages.size());
    }
    @Test public void savedColumnsRowsAndRadiusAreIndependent() throws Exception {
        Board b=Board.decode("{\"schema\":2,\"pages\":[{\"cols\":4,\"rows\":2,\"items\":[]}],\"radius\":12}");
        assertFalse(b.page().place(make(1),4,0,1,1,true));
        assertFalse(b.page().place(make(2),0,2,1,1,true));
        assertTrue(b.page().place(make(3),3,1,1,1,true));
        b.add();
        assertFalse(b.page().place(make(4),4,0,1,1,true));
        org.json.JSONObject json=new org.json.JSONObject(b.encode());
        assertEquals(12,json.getInt("radius"));
        assertEquals(4,json.getJSONArray("pages").getJSONObject(1).getInt("cols"));
        assertEquals(2,json.getJSONArray("pages").getJSONObject(1).getInt("rows"));
        Board restored=Board.decode(b.encode());
        assertTrue(restored.go(0));assertEquals(3,restored.page().at(3,1).widgetId);
    }
    @Test public void legacySevenRowsMigrateWithoutLosingWidgetsOrPageSelection(){
        String data="{\"schema\":1,\"current\":1,\"pages\":[{\"rows\":7,\"items\":["+
            "[\"widget\",\"test/A\",\"A\",41,0,0,6,6],[\"widget\",\"test/B\",\"B\",42,0,6,6,1]]},"+
            "{\"rows\":5,\"items\":[[\"widget\",\"test/C\",\"C\",43,0,0,1,1]]}]}";
        Board b=Board.decode(data);
        assertEquals(3,b.pages.size());assertEquals(2,b.current);
        assertEquals(43,b.page().at(0,0).widgetId);
        assertTrue(b.hasWidget(41));assertTrue(b.hasWidget(42));
        for(Board.Page p:b.pages) {
            assertTrue(p.rows<=6);
            for(Board.Item i:p.items)assertTrue(p.fits(i,i.x,i.y,i.w,i.h));
        }
        Board restored=Board.decode(b.encode());
        assertEquals(3,restored.pages.size());assertTrue(restored.hasWidget(42));assertEquals(2,restored.current);
    }
    @Test public void shrinkReflowsWithoutLosingOrChangingWidgets(){
        Board b=new Board();Board.Page p=b.page();
        Board.Item wide=make(51),edge=make(52);
        assertTrue(p.place(wide,0,0,3,2,true));assertTrue(p.place(edge,5,0,1,1,true));
        assertTrue(p.resize(4,3));
        assertEquals(4,p.cols);assertEquals(3,p.rows);
        assertSame(wide,p.at(0,0));assertSame(edge,p.at(3,0));
        assertEquals(3,wide.w);assertEquals(2,p.items.size());
        String before=b.encode();assertFalse(p.resize(2,2));assertEquals(before,b.encode());
        assertFalse(p.resize(7,3));assertFalse(p.resize(3,0));assertEquals(before,b.encode());
    }
    @Test public void fullHeightLegacyWidgetKeepsItsId(){
        Board b=Board.decode("{\"schema\":1,\"pages\":[{\"rows\":7,\"items\":[[\"widget\",\"test/A\",\"A\",90,0,0,6,7]]}]}");
        assertEquals(1,b.pages.size());assertEquals(90,b.page().at(0,0).widgetId);
        assertEquals(6,b.page().at(0,0).h);assertEquals(6,b.page().rows);
    }
    @Test public void randomizedMoves(){
        java.util.Random random=new java.util.Random(77);
        for(int n=1;n<=6;n++){
            Board.Page page=new Board.Page();page.rows(n);
            for(int j=0;j<800;j++){
                Board.Item t=page.items.size()<5 || random.nextInt(8)==0?make(j):page.items.get(random.nextInt(page.items.size()));
                int x=t.x,y=t.y,w=t.w,h=t.h;
                boolean ok=page.place(t,random.nextInt(6),random.nextInt(n),1+random.nextInt(6),1+random.nextInt(n),random.nextBoolean());
                if(!ok){assertEquals(x,t.x);assertEquals(y,t.y);assertEquals(w,t.w);assertEquals(h,t.h);}
                for(Board.Item i:page.items)assertTrue(page.fits(i,i.x,i.y,i.w,i.h));
            }
        }
    }
}
