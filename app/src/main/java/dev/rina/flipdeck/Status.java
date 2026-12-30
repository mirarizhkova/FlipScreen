package dev.rina.flipdeck;

import android.content.*;
import android.net.*;
import android.os.*;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Status extends LinearLayout {
    private final TextView clock,net,power;
    private final ConnectivityManager cm;
    private boolean listening;
    private final ConnectivityManager.NetworkCallback signal=new ConnectivityManager.NetworkCallback(){
        public void onCapabilitiesChanged(Network n,NetworkCapabilities cap){post(Status.this::refresh);}
        public void onLost(Network n){post(Status.this::refresh);}
    };
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){refresh();}
    };
    Status(Context c){
        super(c);setGravity(Gravity.CENTER_VERTICAL);setPadding(Ui.dp(c,11),0,Ui.dp(c,11),0);
        cm=c.getSystemService(ConnectivityManager.class);
        TextClock time=new TextClock(c);time.setTextSize(11);time.setTextColor(Ui.WHITE);
        time.setFormat24Hour("HH:mm");time.setFormat12Hour("h:mm");clock=time;net=Ui.label(c,"",10,Ui.WHITE);power=Ui.label(c,"",10,Ui.INK);
        clock.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);clock.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        net.setPadding(0,0,Ui.dp(c,7),0);
        power.setBackground(Ui.bg(0xE5F7FBFF,Ui.dp(c,10)));power.setPadding(Ui.dp(c,5),0,Ui.dp(c,5),0);
        addView(clock,new LayoutParams(0,-1,1));addView(net,-2,-1);addView(power,-2,Ui.dp(c,15));
    }
    protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        getContext().registerReceiver(receiver,filter);
        try{cm.registerDefaultNetworkCallback(signal);listening=true;}catch(RuntimeException ignored){}
        refresh();
    }
    protected void onDetachedFromWindow(){
        getContext().unregisterReceiver(receiver);
        if(listening)cm.unregisterNetworkCallback(signal);listening=false;
        super.onDetachedFromWindow();
    }
    static String battery(Context c){
        BatteryManager bm=c.getSystemService(BatteryManager.class);
        int level=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return (bm.isCharging()?"⚡":"")+(level<0||level>100?"—":level+"%");
    }
    void refresh(){
        power.setText(battery(getContext()));
        NetworkCapabilities cap=cm.getNetworkCapabilities(cm.getActiveNetwork());
        String type=cap==null?"Нет сети":cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":
               cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Моб. сеть":
               cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN":"Сеть";
        net.setText(type);
    }
}
