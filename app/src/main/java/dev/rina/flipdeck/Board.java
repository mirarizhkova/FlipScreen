package dev.rina.flipdeck;

import java.util.ArrayList;
import java.util.List;
import org.json.*;

final class Board {
    static final int DEFAULT_COLS=6, DEFAULT_ROWS=5, MIN_DIM=1, MAX_DIM=6;
    static final int DEFAULT_RADIUS=24, MAX_RADIUS=48;
    static final String APP="app", WIDGET="widget", CLOCK="clock", POWER="power";
    static final class Item {
        final String type, key, label;
        final int widgetId;
        int x,y,w,h;
        int face=0,weight=30,zoom=100,color=0xffffffff;
        boolean date=true;
        void copyStyle(Item other){
            face=other.face;weight=other.weight;zoom=other.zoom;color=other.color;date=other.date;
        }
        Item(String type,String key,String label,int id,int x,int y,int w,int h) {
            this.type=type; this.key=key; this.label=label; widgetId=id;
            this.x=x;this.y=y;this.w=w;this.h=h;
        }
        boolean contains(int col,int row){return col>=x && col<x+w && row>=y && row<y+h;}
        boolean isApp(){return APP.equals(type);}
    }
    static final class Page {
        int cols=DEFAULT_COLS,rows=DEFAULT_ROWS;
        final List<Item> items=new ArrayList<>();
        Item at(int x,int y){for(Item i:items)if(i.contains(x,y))return i;return null;}
        boolean fits(Item self,int x,int y,int w,int h){
            if(w<1 || h<1 || x<0 || y<0 || x>cols-w || y>rows-h)return false;
            for(Item t:items)if(t!=self && x<t.x+t.w && y<t.y+t.h && x+w>t.x && y+h>t.y)return false;
            return true;
        }
        // Prefer the selected corner. At the edges grow towards the inside of the board.
        boolean place(Item t,int x,int y,int w,int h,boolean exact){
            int best=Integer.MAX_VALUE,bx=-1,by=-1;
            for(int r=0;r<=rows-h;r++)for(int c=0;c<=cols-w;c++){
                if(exact && (x!=c || y!=r))continue;
                if(!fits(t,c,r,w,h))continue;
                int dist=(x-c)*(x-c)+(y-r)*(y-r);
                if(dist<best){best=dist;bx=c;by=r;}
            }
            if(bx<0)return false;
            t.x=bx;t.y=by;t.w=w;t.h=h;
            if(!items.contains(t))items.add(t);
            return true;
        }
        boolean rows(int n) {
            if(n<MIN_DIM || n>MAX_DIM)return false;
            for(Item t:items)if(t.y+t.h>n)return false;
            rows=n;return true;
        }
        // Try the proposed dimensions on temporary items. Keep every original
        // position that still fits; relocate the rest, or leave this page intact.
        boolean resize(int columns,int lines){
            if(columns<MIN_DIM||columns>MAX_DIM||lines<MIN_DIM||lines>MAX_DIM)return false;
            if(columns==cols&&lines==rows)return true;
            Page draft=new Page();draft.cols=columns;draft.rows=lines;
            ArrayList<Item> pending=new ArrayList<>();
            java.util.Map<Item,Item> copies=new java.util.LinkedHashMap<>();
            for(Item t:items){
                Item copy=new Item(t.type,t.key,t.label,t.widgetId,t.x,t.y,t.w,t.h);
                if(copy.w>columns||copy.h>lines)return false;
                copies.put(t,copy);
                if(!draft.place(copy,copy.x,copy.y,copy.w,copy.h,true))pending.add(copy);
            }
            // Larger elements first improves the chance of a successful reflow.
            pending.sort((a,b)->Integer.compare(b.w*b.h,a.w*a.h));
            for(Item t:pending)if(!draft.place(t,t.x,t.y,t.w,t.h,false))return false;
            cols=columns;rows=lines;
            for(java.util.Map.Entry<Item,Item> pair:copies.entrySet()){
                pair.getKey().x=pair.getValue().x;pair.getKey().y=pair.getValue().y;
            }
            return true;
        }
    }
    final List<Page> pages=new ArrayList<>();
    int current;
    int radius=DEFAULT_RADIUS;
    String wall="system",uri="";
    Board(){pages.add(new Page());}
    void replaceWith(Board other){
        pages.clear();pages.addAll(other.pages);
        current=other.current;radius=other.radius;wall=other.wall;uri=other.uri;
    }
    boolean hasWidget(int id){
        if(id<=0)return false;
        for(Page p:pages)for(Item i:p.items)if(i.widgetId==id)return true;
        return false;
    }
    Page page(){return pages.get(current);}
    boolean go(int i){if(i<0||i>=pages.size())return false;current=i;return true;}
    void add(){Page p=new Page();p.cols=page().cols;p.rows=page().rows;pages.add(p);current=pages.size()-1;}
    boolean delete(){
        if(pages.size()==1)return false;
        pages.remove(current);current=Math.min(current,pages.size()-1);return true;
    }
    String encode(){
        try{
            JSONArray ps=new JSONArray();
            for(Page p:pages){
                JSONArray items=new JSONArray();
                for(Item i:p.items)items.put(new JSONArray().put(i.type).put(i.key).put(i.label)
                        .put(i.widgetId).put(i.x).put(i.y).put(i.w).put(i.h).put(i.face).put(i.weight).put(i.zoom).put(i.color).put(i.date));
                ps.put(new JSONObject().put("cols",p.cols).put("rows",p.rows).put("items",items));
            }
            return new JSONObject().put("schema",2).put("pages",ps).put("current",current).put("radius",radius)
                .put("wall",wall).put("uri",uri).toString();
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    private static List<Page> migrateRows(Page old){
        ArrayList<Page> result=new ArrayList<>();
        Page first=new Page();first.cols=old.cols;first.rows=MAX_DIM;result.add(first);
        ArrayList<Item> pending=new ArrayList<>();
        for(Item t:old.items){
            if(!first.place(t,t.x,t.y,t.w,t.h,true))pending.add(t);
        }
        for(Item t:pending){
            int w=Math.min(t.w,first.cols),h=Math.min(t.h,first.rows);
            boolean placed=false;
            for(Page page:result)if(page.place(t,t.x,t.y,w,h,false)){placed=true;break;}
            if(!placed){
                Page extra=new Page();extra.cols=first.cols;extra.rows=first.rows;
                extra.place(t,0,0,w,h,true);result.add(extra);
            }
        }
        return result;
    }
    static Board decode(String data){
        if(data==null)return new Board();
        try{
            JSONObject o=new JSONObject(data);
            Board b=new Board();b.pages.clear();
            JSONArray pages=o.getJSONArray("pages");
            int selected=o.optInt("current",0),mapped=0;
            b.radius=Math.max(0,Math.min(MAX_RADIUS,o.optInt("radius",DEFAULT_RADIUS)));
            for(int j=0;j<pages.length();j++){
                if(j==selected)mapped=b.pages.size();
                Page p=new Page();JSONObject json=pages.getJSONObject(j);
                p.cols=Math.max(MIN_DIM,Math.min(MAX_DIM,json.optInt("cols",DEFAULT_COLS)));
                // Load the historical seventh row before migrating; otherwise
                // valid old widgets would be rejected by the new 6-row limit.
                p.rows=Math.max(MIN_DIM,Math.min(7,json.optInt("rows",DEFAULT_ROWS)));
                JSONArray entries=json.getJSONArray("items");
                for(int k=0;k<entries.length();k++){
                    JSONArray a=entries.getJSONArray(k);
                    Item i=new Item(a.getString(0),a.getString(1),a.getString(2),a.getInt(3),
                            a.getInt(4),a.getInt(5),a.getInt(6),a.getInt(7));
                    i.face=Math.max(0,Math.min(4,a.optInt(8,0)));
                    i.weight=Math.max(0,Math.min(100,a.optInt(9,30)));
                    i.zoom=Math.max(40,Math.min(100,a.optInt(10,100)));
                    i.color=a.optInt(11,0xffffffff);i.date=a.optBoolean(12,true);
                    if(p.fits(i,i.x,i.y,i.w,i.h))p.items.add(i);
                }
                if(p.rows>MAX_DIM){
                    if(p.resize(p.cols,MAX_DIM))b.pages.add(p);
                    else b.pages.addAll(migrateRows(p));
                }else b.pages.add(p);
            }
            if(b.pages.isEmpty())b.pages.add(new Page());
            b.go(mapped);b.wall=o.optString("wall","system");b.uri=o.optString("uri","");
            return b;
        }catch(JSONException e){return new Board();}
    }
}
