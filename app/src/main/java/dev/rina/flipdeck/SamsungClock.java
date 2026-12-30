package dev.rina.flipdeck;

import android.appwidget.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.*;
import android.widget.FrameLayout;
import java.util.Locale;

final class SamsungClock {
    static boolean owns(AppWidgetProviderInfo p){
        if(p==null||p.provider==null)return false;
        String pkg=p.provider.getPackageName();
        return "com.sec.android.app.clockpackage".equals(pkg)||"com.samsung.android.app.clockpackage".equals(pkg);
    }
    static int rank(String component,String label){
        String n=(component+" "+label).toLowerCase(Locale.ROOT);
        if(n.contains("analog")||n.contains("аналог")||n.contains("стрелоч")||n.contains("dual")||
           n.contains("worldclock")||n.contains("двойн")||n.contains("будиль")||n.contains("alarm")||
           n.contains("timer")||n.contains("stopwatch")||n.contains("таймер")||n.contains("weather"))return 0;
        if(n.contains("digital")||n.contains("цифров"))return 10;
        return n.contains("clockwidget")||n.contains("часы")||n.contains("clock widget")?1:0;
    }
    static boolean digital(AppWidgetProviderInfo p,PackageManager pm){
        return owns(p)&&rank(p.provider.getShortClassName(),p.loadLabel(pm))>0;
    }
    static AppWidgetProviderInfo find(AppWidgetManager manager,PackageManager pm){
        AppWidgetProviderInfo best=null;int score=0;
        for(AppWidgetProviderInfo p:manager.getInstalledProviders()){
            if(!owns(p))continue;
            int value=rank(p.provider.getShortClassName(),p.loadLabel(pm));
            if(value==0)continue;
            if(p.configure==null||(p.widgetFeatures&AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL)!=0)value++;
            if(value>score){best=p;score=value;}
        }
        return best;
    }
    // Samsung may keep a fixed text size when its RemoteViews only receive new bounds.
    // Render one stable logical size and scale the live host and its touch targets together.
    static View fit(Context c,View host,int w,int h,int logicalW,int logicalH){
        FrameLayout bounds=new FrameLayout(c);
        float zoom=Math.min(w/(float)logicalW,h/(float)logicalH);
        host.setScaleX(zoom);host.setScaleY(zoom);
        bounds.addView(host,new FrameLayout.LayoutParams(logicalW,logicalH,Gravity.CENTER));
        return bounds;
    }
}
