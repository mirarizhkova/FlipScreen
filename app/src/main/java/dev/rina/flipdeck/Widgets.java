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
    final Host host;
    final AppWidgetManager manager;
    boolean listening;
    Widgets(Context c){
        host=new Host(c);
        manager=AppWidgetManager.getInstance(c);
    }
    void start(){
        if(!listening)try{host.startListening();listening=true;}
        catch(RuntimeException e){/* Can be unavailable on a restricted profile. */}
    }
    void stop(){
        if(listening)try{host.stopListening();}catch(RuntimeException ignored){}
        listening=false;
    }
    void release(int id){
        if(id<=0)return;
        try{host.deleteAppWidgetId(id);}catch(RuntimeException ignored){}
    }
    void clear(){host.clear();}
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
        }catch(RuntimeException ignored){}
        TextView t=Ui.label(c,i.label+"\nДобавь заново",11,Ui.WHITE);
        t.setBackground(Ui.glass(c,0xBB23334A,16));return t;
    }
}
