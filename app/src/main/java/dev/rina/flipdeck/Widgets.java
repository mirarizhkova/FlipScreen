package dev.rina.flipdeck;

import android.appwidget.*;
import android.app.PendingIntent;
import android.content.*;
import android.os.Parcel;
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
    // RemoteViews dispatches clicks through the inflated view's context.
    // Forward the original sender (including collection fill-ins and display options).
    static class WidgetContext extends ContextWrapper {
        final Runnable activityStarted;
        WidgetContext(Context base,Runnable activityStarted){
            super(base);
            this.activityStarted=activityStarted;
        }
        PendingIntent pendingIntent(IntentSender sender){
            // Android 12–15 parcel both handles as the same binder. This is not
            // an SDK guarantee, so validate the round trip before classifying.
            Parcel p=Parcel.obtain();
            try{
                IntentSender.writeIntentSenderOrNullToParcel(sender,p);
                p.setDataPosition(0);
                PendingIntent action=PendingIntent.readPendingIntentOrNullFromParcel(p);
                return action!=null&&sender.equals(action.getIntentSender())?action:null;
            }finally{p.recycle();}
        }
        @Override public void startIntentSender(IntentSender sender,Intent fill,int mask,
                int values,int extra,Bundle options) throws IntentSender.SendIntentException {
            PendingIntent action=null;
            boolean opensWindow=false;
            try{
                action=pendingIntent(sender);
                opensWindow=action!=null&&action.isActivity();
            }catch(RuntimeException e){
                action=null;
                android.util.Log.w("FlipDeck","Unknown widget action",e);
            }
            try{
                super.startIntentSender(sender,fill,mask,values,extra,options);
            }catch(IntentSender.SendIntentException|RuntimeException e){
                record("Ошибка отправки · "+e.getClass().getSimpleName());
                throw e;
            }
            record(action==null?"Тип неизвестен":opensWindow?"Запрос открытия окна":"Команда без открытия окна");
            if(opensWindow)activityStarted.run();
        }
        private void record(String result){
            Ui.prefs(this).edit().putString("widgetAction",android.text.format.DateFormat.format(
                    "HH:mm:ss",System.currentTimeMillis())+" · "+result).apply();
        }
    }
    View view(Context c,Board.Item i,int width,int height,Runnable activityStarted){
        try{
            AppWidgetProviderInfo info=manager.getAppWidgetInfo(i.widgetId);
            if(info!=null){
                AppWidgetHostView v=host.createView(new WidgetContext(c,activityStarted),i.widgetId,info);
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
        t.setBackground(Ui.glass(c,0xBB23334A,0));return t;
    }
}
