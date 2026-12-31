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
        void open(Board.Item i);void widgetActivityStarted();void pages();void rows();
        default void interaction(){}
        default void windowReappeared(Deck showing){}
    }
    final Board board;
    final Actions actions;
    final Widgets widgets;
    final Context c;
    final Backdrop wall;
    final FrameLayout layer;
    final View dim;
    boolean edit,live;
    private boolean seenWindow,hiddenWindow;
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(!live)return;
        if(visibility==VISIBLE){
            boolean returning=seenWindow&&hiddenWindow;
            seenWindow=true;hiddenWindow=false;
            if(returning)post(()->{if(live&&!hiddenWindow)actions.windowReappeared(this);});
        }else if(seenWindow)hiddenWindow=true;
    }
    void firstGridPage(){
        resetSwipe();board.go(0);inbox=false;savePage();rebuild();
    }
    int left,top,right,bottom;
    boolean nativeBar;
    Grid grid;
    View currentView,neighbor,dots,handle;
    int direction,gx,gy,gw,gh,travel;
    boolean inbox;
    final android.util.SparseArray<Grid> ready=new android.util.SparseArray<>();
    final Runnable warm=this::preparePages;
    void preparePages(){
        if(!live||this.settling!=null||direction!=0||edit||!isAttachedToWindow())return;
        int n=index();
        for(int k=ready.size()-1;k>=0;k--)if(Math.abs(ready.keyAt(k)-n)!=1)ready.removeAt(k);
        for(int next:new int[]{n+1,n-1}){
            if(next>=0&&next<board.pages.size()&&ready.get(next)==null)
                ready.put(next,(Grid)makePage(next));
        }
    };
    void prefetch(){
        removeCallbacks(warm);
        if(!edit&&live)postOnAnimationDelayed(warm,65);
    }
    android.animation.ValueAnimator settling;
    int index(){return inbox?-1:board.current;}
    View makePage(int n){
        if(n<0)return new Inbox(this);
        Grid g=new Grid(this,gw,gh,board.pages.get(n));
        if(!edit&&g.page.items.isEmpty()){
            TextView tip=pill(c,"＋  Заполнить экран",false,actions::edit);
            put(g,tip,gw/5,gh/2-dp(c,20),gw*3/5,dp(c,40));
        }
        return g;
    }
    void place(View v){
        boolean news=v instanceof Inbox;
        int pad=news?Math.max(0,(travel-gw)/2-dp(c,6)):0;
        put(layer,v,gx-pad,gy,gw+pad*2,gh);
    }
    void resetSwipe(){
        if(settling!=null){settling.removeAllListeners();settling.cancel();settling=null;}
        if(neighbor!=null)layer.removeView(neighbor);
        neighbor=null;direction=0;
        if(currentView!=null)currentView.setTranslationX(0);
    }
    void offset(float x){
        currentView.setTranslationX(x);
        if(neighbor!=null)neighbor.setTranslationX(x+direction*travel);
    }
    void slide(float dx){
        if(settling!=null||currentView==null)return;
        int dir=dx<0?1:-1;
        if(dir!=direction){
            resetSwipe();direction=dir;int n=index()+dir;
            if(n>=(edit?0:-1)&&n<board.pages.size()){
                neighbor=ready.get(n);ready.remove(n);
                if(neighbor==null)neighbor=makePage(n);
                place(neighbor);
                currentView.bringToFront();
                if(handle!=null)handle.bringToFront();
            }
        }
        offset(Math.max(-travel,Math.min(travel,dx))*(neighbor==null?.12f:1f));
    }
    void releaseSwipe(boolean ok){
        if(settling!=null||currentView==null)return;
        float start=currentView.getTranslationX();
        boolean change=ok&&neighbor!=null&&Math.abs(start)>travel*.13f;
        float end=change?-direction*travel:0;
        if(change){
            int n=index()+direction;inbox=n<0;
            if(!inbox){board.go(n);savePage();}
            if(dots!=null)dots.invalidate();
        }
        settling=android.animation.ValueAnimator.ofFloat(start,end);
        settling.setDuration(145+(int)(135*Math.abs(end-start)/Math.max(1,travel)));
        settling.setInterpolator(new android.view.animation.PathInterpolator(.18f,.72f,.22f,1f));
        settling.addUpdateListener(a->offset((Float)a.getAnimatedValue()));
        settling.addListener(new android.animation.AnimatorListenerAdapter(){
            public void onAnimationEnd(android.animation.Animator a){
                settling=null;
                if(change){
                    if(!edit && currentView instanceof Grid)ready.put(index()-direction,(Grid)currentView);
                    layer.removeView(currentView);currentView=neighbor;neighbor=null;
                    handle.setVisibility(inbox?INVISIBLE:VISIBLE);
                    grid=currentView instanceof Grid?(Grid)currentView:null;
                }
                resetSwipe();
                if(change&&edit){rebuild();return;}
                if(change&&grid!=null&&handle!=null){
                    FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)handle.getLayoutParams();
                    lp.topMargin=handleY(lp.height);handle.setLayoutParams(lp);
                }
                prefetch();
            }
        });
        settling.start();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        // Observe interaction before children (including RemoteViews) consume it.
        actions.interaction();
        if(settling!=null&&e.getActionMasked()==MotionEvent.ACTION_DOWN)settling.end();
        return super.dispatchTouchEvent(e);
    }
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
    void pause(){live=false;seenWindow=hiddenWindow=false;removeCallbacks(warm);ready.clear();resetSwipe();layer.removeAllViews();currentView=null;grid=null;inbox=false;widgets.stop();wall.stop();}
    // The overlay only navigates; it never replaces the editor's saved data.
    void savePage(){
        if(c instanceof MainActivity){save(c,board);return;}
        Board latest=read(c);
        if(latest.go(board.current))save(c,latest);
    }
    void commit(){
        if(c instanceof MainActivity)save(c,board);
        else savePage();
        rebuild();
    }
    boolean turn(int delta){
        if(currentView==null||settling!=null)return false;
        int n=index()+delta;
        if(n<(edit?0:-1)||n>=board.pages.size())return false;
        slide(-delta*travel*.14f);releaseSwipe(true);return true;
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);post(this::rebuild);
    }
    int handleY(int size){
        return gy+(grid==null?gh/2:grid.oy+grid.cell*Math.min(grid.page.rows,grid.page.rows<5?1:2))-size/2;
    }
    void rebuild(){
        if(!live||getWidth()<=0||getHeight()<=0)return;
        if(!wall.active.equals(board.wall+board.uri))wall.show(board);
        ready.clear();resetSwipe();if(edit)inbox=false;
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
        gy=Y+Math.round(H*(edit?.048f:.026f));
        gh=Math.round(H*(edit?.755f:.91f));
        gw=W-2*pad;gx=X+pad;travel=W;
        if(!edit && !(c instanceof MainActivity)){
            float density=c.getResources().getDisplayMetrics().density;
            prefs(c).edit().putFloat("coverGridW",gw/density).putFloat("coverGridH",gh/density).apply();
        }
        currentView=makePage(index());place(currentView);
        grid=currentView instanceof Grid?(Grid)currentView:null;
        int size=Math.min(Math.round(W*(edit?.106f:.087f)),dp(c,47));
        handle=new Handle(c);handle.setVisibility(inbox?INVISIBLE:VISIBLE);prefetch();
        handle.setOnClickListener(v->actions.menu());
        handle.setOnLongClickListener(v->{actions.edit();return true;});
        // Place the shortcut between rows, so it leaves the first column accessible.
        int hy=handleY(size);
        put(layer,handle,X+(edit?Math.round(W*.017f):0),hy,size,size);
        dots=null;
        if(!edit||board.pages.size()>1){
            dots=new View(c){
                final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                protected void onDraw(Canvas canvas){
                    int posIndex=index()+(edit?0:1);int count=board.pages.size()+(edit?0:1),n=Math.min(count,9);
                    int start=Math.max(0,Math.min(count-n,posIndex-n/2));
                    float unit=Math.min(dp(c,10),getWidth()/(float)(n+1));
                    for(int i=0;i<n;i++){
                        boolean on=posIndex==start+i;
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
            put(layer,pill(c,board.page().cols+" × "+board.page().rows,false,actions::rows),bx+p+gap,by,r,bh);
            put(layer,pill(c,"Готово",true,()->{edit=false;commit();}),bx+p+r+2*gap,by,bw-r-p-2*gap,bh);
        }
    }
}
