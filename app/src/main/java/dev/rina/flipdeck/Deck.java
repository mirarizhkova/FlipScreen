package dev.rina.flipdeck;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import static dev.rina.flipdeck.Ui.*;

final class Deck extends FrameLayout {
    interface Actions{
        void edit();void menu();void add(int x,int y);void item(Board.Item i);void remove(Board.Item i);
        void open(Board.Item i);void widgetTapped();void pages();void rows();
    }
    final Board board;
    final Actions actions;
    final Widgets widgets;
    final Context c;
    final Backdrop wall;
    final FrameLayout layer;
    final View dim;
    boolean edit,live;
    int left,top,right,bottom;
    boolean nativeBar;
    Grid grid;
    Deck(Context c,Board b,Widgets widgets,Actions actions){
        super(c);this.c=c;this.board=b;this.widgets=widgets;this.actions=actions;
        wall=new Backdrop(c);addView(wall,-1,-1);
        dim=new View(c);addView(dim,-1,-1);
        layer=new FrameLayout(c);addView(layer,-1,-1);
        setOnApplyWindowInsetsListener((v,insets)->{
            Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            boolean sys=insets.isVisible(WindowInsets.Type.statusBars()) && insets.getInsets(WindowInsets.Type.statusBars()).top>0;
            if(safe.top!=top||safe.bottom!=bottom||safe.left!=left||safe.right!=right||nativeBar!=sys){
                top=safe.top;bottom=safe.bottom;left=safe.left;right=safe.right;nativeBar=sys;post(this::rebuild);
            }
            return insets;
        });
    }
    void start(){live=true;widgets.start();wall.show(board);rebuild();}
    void pause(){live=false;widgets.stop();wall.stop();}
    void commit(){save(c,board);rebuild();}
    boolean turn(int delta){
        if(!board.go(board.current+delta))return false;
        commit();
        if(grid!=null){
            grid.setTranslationX(delta*grid.width*.36f);grid.setAlpha(.45f);
            grid.animate().translationX(0).alpha(1).setDuration(175).start();
        }
        return true;
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);post(this::rebuild);
    }
    void rebuild(){
        if(!live||getWidth()<=0||getHeight()<=0)return;
        if(!wall.active.equals(board.wall+board.uri))wall.show(board);
        layer.removeAllViews();widgets.clear();
        GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            edit?new int[]{0x55122343,0x33101C32,0x5D131F35}:new int[]{0x45102343,0x0F101C32,0x30131F35});
        dim.setBackground(shade);
        int width=getWidth()-left-right,height=getHeight()-top-bottom;
        if(width<40||height<40)return;
        int bar=nativeBar?0:Math.min(height/9,dp(c,23));
        if(!nativeBar)put(layer,new Status(c),left,top,width,bar);
        height-=bar;
        int W=Math.min(width,(int)(height*1.36f)),H=Math.min(height,Math.round(W*.93f));
        int X=left+(width-W)/2,Y=top+bar+(height-H)/2;
        boolean large=height>H+dp(c,154);
        if(large){
            TextView title=label(c,edit?"Редактор экрана":"FlipDeck",22,WHITE);
            title.setTypeface(Typeface.create("sans-serif-medium",0));
            put(layer,title,X,Y-dp(c,61),W,dp(c,35));
            TextView help=label(c,edit?"Нажми на «+», чтобы добавить элемент.\nПеретащи его или нажми для настройки.":
                        "Удерживай свободное место для правки.\nКнопка слева открывает меню.",14,WHITE);
            help.setShadowLayer(5,0,1,0x99000000);
            put(layer,help,X,Y+H+dp(c,10),W,dp(c,56));
        }
        int pad=Math.round(W*(edit?.097f:.07f));
        int gy=Y+Math.round(H*(edit?.048f:.026f));
        int gh=Math.round(H*(edit?.755f:.91f));
        int gw=W-2*pad;
        grid=new Grid(this,gw,gh);
        put(layer,grid,X+pad,gy,gw,gh);
        int size=Math.min(Math.round(W*(edit?.106f:.087f)),dp(c,47));
        Handle handle=new Handle(c);
        handle.setOnClickListener(v->actions.menu());
        handle.setOnLongClickListener(v->{actions.edit();return true;});
        // Place the shortcut between rows, so it leaves the first column accessible.
        int hy=gy+Math.round(grid.ch*(board.page().rows<5?1:2))-size/2;
        put(layer,handle,X+(edit?Math.round(W*.017f):0),hy,size,size);
        if(!edit && board.page().items.isEmpty()){
            TextView tip=pill(c,"＋  Заполнить экран",false,actions::edit);
            put(layer,tip,X+W/4,Y+H/2-dp(c,20),W/2,dp(c,40));
        }
        if(board.pages.size()>1){
            View dots=new View(c){
                final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                protected void onDraw(Canvas canvas){
                    int count=board.pages.size(),n=Math.min(count,9);
                    int start=Math.max(0,Math.min(count-n,board.current-n/2));
                    float unit=Math.min(dp(c,10),getWidth()/(float)(n+1));
                    for(int i=0;i<n;i++){
                        boolean on=board.current==start+i;
                        p.setColor(on?WHITE:0x79FFFFFF);
                        float pos=getWidth()/2f+(i-(n-1)*.5f)*unit;
                        canvas.drawCircle(pos,getHeight()/2f,unit*(on?.28f:.19f),p);
                    }
                }
            };
            dots.setContentDescription("Страница "+(board.current+1)+" из "+board.pages.size());
            dots.setOnClickListener(v->actions.pages());
            put(layer,dots,X+W/4,gy+gh,W/2,Math.round(H*.05f));
        }
        if(edit){
            int bh=Math.min(dp(c,44),Math.round(H*.12f)),by=Y+Math.round(H*.86f);
            int bx=X+Math.round(W*.09f),bw=Math.round(W*.82f),gap=Math.round(W*.015f);
            int p=Math.round(bw*.375f),r=Math.round(bw*.318f);
            put(layer,pill(c,board.pages.size()==1?"Экраны":"Экраны  "+board.pages.size(),false,actions::pages),bx,by,p,bh);
            put(layer,pill(c,board.page().rows+" "+(board.page().rows<5?"ряда":"рядов"),false,actions::rows),bx+p+gap,by,r,bh);
            put(layer,pill(c,"Готово",true,()->{edit=false;commit();}),bx+p+r+2*gap,by,bw-r-p-2*gap,bh);
        }
    }
}
