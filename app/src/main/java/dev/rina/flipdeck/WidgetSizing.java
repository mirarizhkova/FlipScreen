package dev.rina.flipdeck;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.SizeF;
import android.view.Display;
import java.util.ArrayList;

/** Widget size options are expressed in dp for the actual cover grid. */
final class WidgetSizing {
    private static float[] cells(Context c,int rows){
        float width=Ui.prefs(c).getFloat("coverGridW",0);
        float height=Ui.prefs(c).getFloat("coverGridH",0);
        if(width<=0||height<=0){
            // Until the cover grid is drawn, estimate from its display rather
            // than from the much taller editor on the unfolded phone.
            float dw=374,dh=360;
            DisplayManager dm=c.getSystemService(DisplayManager.class);
            if(dm!=null)for(Display display:dm.getDisplays()){
                if(!CoverService.isCover(display))continue;
                DisplayMetrics m=new DisplayMetrics();display.getRealMetrics(m);
                if(m.density>0){dw=m.widthPixels/m.density;dh=m.heightPixels/m.density;}
                break;
            }
            float available=Math.max(1,dh-23);
            float w=Math.min(dw,available*1.36f),h=Math.min(available,w*.93f);
            width=w*.86f;height=h*.91f;
        }
        return new float[]{Math.max(1,width/Board.COLS),Math.max(1,height/rows)};
    }
    private static int clamp(int n,int min,int max){return Math.max(min,Math.min(max,n));}
    private static int span(int px,float density,float cell,int max){
        return clamp((int)Math.ceil((Math.max(0,px)/density+Grid.WIDGET_GAP_DP)/cell),1,max);
    }
    private static int minSpan(int min,int fallback,float density,float cell,int limit){
        return span(min>0?min:fallback,density,cell,limit);
    }
    private static int maxSpan(int px,float density,float cell,int min,int limit){
        if(px<=0)return limit;
        return clamp((int)Math.floor((px/density+Grid.WIDGET_GAP_DP)/cell),min,limit);
    }
    static int[] initial(Context c,AppWidgetProviderInfo p,int rows){
        float[] cell=cells(c,rows);
        float d=c.getResources().getDisplayMetrics().density;
        int w=span(p.minWidth,d,cell[0],Board.COLS),h=span(p.minHeight,d,cell[1],rows);
        w=clamp(Math.max(w,p.targetCellWidth),1,Board.COLS);
        h=clamp(Math.max(h,p.targetCellHeight),1,rows);
        int[] limits=limits(c,p,rows,w,h);
        return new int[]{clamp(w,limits[0],limits[1]),clamp(h,limits[2],limits[3])};
    }
    static int[] limits(Context c,AppWidgetProviderInfo p,int rows,int existingW,int existingH){
        if(p==null)return new int[]{1,Board.COLS,1,rows};
        float[] cell=cells(c,rows);
        float d=c.getResources().getDisplayMetrics().density;
        boolean horizontal=(p.resizeMode&AppWidgetProviderInfo.RESIZE_HORIZONTAL)!=0;
        boolean vertical=(p.resizeMode&AppWidgetProviderInfo.RESIZE_VERTICAL)!=0;
        int minW=horizontal?minSpan(p.minResizeWidth,p.minWidth,d,cell[0],Board.COLS):existingW;
        int minH=vertical?minSpan(p.minResizeHeight,p.minHeight,d,cell[1],rows):existingH;
        int maxW=horizontal?maxSpan(p.maxResizeWidth,d,cell[0],minW,Board.COLS):existingW;
        int maxH=vertical?maxSpan(p.maxResizeHeight,d,cell[1],minH,rows):existingH;
        return new int[]{minW,maxW,minH,maxH};
    }
    static Bundle options(Context c,AppWidgetProviderInfo p,int rows){
        int[] size=initial(c,p,rows);float[] cell=cells(c,rows);
        int width=Math.max(1,Math.round(size[0]*cell[0]-Grid.WIDGET_GAP_DP));
        int height=Math.max(1,Math.round(size[1]*cell[1]-Grid.WIDGET_GAP_DP));
        Bundle options=new Bundle();
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,width);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,width);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,height);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,height);
        ArrayList<SizeF> sizes=new ArrayList<>();sizes.add(new SizeF(width,height));
        options.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,sizes);
        return options;
    }
}
