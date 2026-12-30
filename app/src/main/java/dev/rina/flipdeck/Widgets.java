package dev.rina.flipdeck;

import android.appwidget.*;
import android.content.Context;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.*;
import java.util.*;

final class Widgets {
    static final int HOST_ID=731;
    static class Host extends AppWidgetHost {
        Host(Context c){super(c,HOST_ID);}
        void clear(){super.clearViews();}
    }
    // Android identifies the host by package + HOST_ID. Only one owner may listen.
    private static Context app;
    private static Host shared;
    private static Widgets owner;
    final Host host;
    final AppWidgetManager manager;
    boolean listening;
    Widgets(Context c){
        Context application=c.getApplicationContext();
        if(application==null)application=c;
        if(shared==null||app!=application){
            if(owner!=null)owner.stop();
            app=application;shared=new Host(application);
        }
        host=shared;
        manager=AppWidgetManager.getInstance(application);
    }
    void start(){
        if(owner==this&&listening)return;
        if(owner!=null)owner.stop();
        try{host.startListening();listening=true;owner=this;}
        catch(RuntimeException e){android.util.Log.w("FlipDeck","Widget host start",e);}
    }
    void stop(){
        if(owner==this){
            owner=null;
            try{host.stopListening();host.clear();}
            catch(RuntimeException e){android.util.Log.w("FlipDeck","Widget host stop",e);}
        }
        listening=false;
    }
    void release(int id){
        if(id<=0)return;
        try{host.deleteAppWidgetId(id);}
        catch(RuntimeException e){android.util.Log.w("FlipDeck","Widget release "+id,e);}
    }
    void clear(){if(owner==this)host.clear();}
    View view(Context c,Board.Item i,int width,int height){
        try{
            AppWidgetProviderInfo info=manager.getAppWidgetInfo(i.widgetId);
            if(info!=null){
                AppWidgetHostView v=host.createView(c,i.widgetId,info);
                v.setPadding(0,0,0,0);
                float d=c.getResources().getDisplayMetrics().density;
                boolean digital=SamsungClock.digital(info,c.getPackageManager());
                int logicalW=digital?Ui.dp(c,112):width,logicalH=digital?Ui.dp(c,50):height;
                v.updateAppWidgetSize(new Bundle(),Collections.singletonList(
                        new SizeF(Math.max(1,logicalW/d),Math.max(1,logicalH/d))));
                return digital?SamsungClock.fit(c,v,width,height,logicalW,logicalH):v;
            }
        }catch(RuntimeException e){android.util.Log.w("FlipDeck","Widget view "+i.widgetId,e);}
        TextView t=Ui.label(c,i.label+"\nДобавь заново",11,Ui.WHITE);
        t.setBackground(Ui.glass(c,0xBB23334A,Grid.WIDGET_RADIUS_DP));return t;
    }
}
