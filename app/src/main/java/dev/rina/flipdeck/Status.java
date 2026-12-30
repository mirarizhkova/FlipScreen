package dev.rina.flipdeck;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.*;
import android.net.wifi.*;
import android.nfc.NfcAdapter;
import android.os.*;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.telephony.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Status extends LinearLayout {
    private final TextView clock;
    private final LinearLayout notificationIcons;
    private final Symbols symbols;
    private final ConnectivityManager cm;
    private boolean listening,registered;
    private String notificationKey="";
    private final Runnable tick=new Runnable(){
        public void run(){if(isAttachedToWindow()){refresh();postDelayed(this,4000);}}
    };
    private final ConnectivityManager.NetworkCallback signal=new ConnectivityManager.NetworkCallback(){
        public void onCapabilitiesChanged(Network n,NetworkCapabilities cap){post(Status.this::refresh);}
        public void onLost(Network n){post(Status.this::refresh);}
    };
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){refresh();}
    };
    Status(Context c){
        super(c);setGravity(Gravity.CENTER_VERTICAL);setPadding(Ui.dp(c,9),0,Ui.dp(c,9),0);
        cm=c.getSystemService(ConnectivityManager.class);
        TextClock time=new TextClock(c);time.setTextSize(12);time.setTextColor(Ui.WHITE);
        time.setFormat24Hour("HH:mm");time.setFormat12Hour("h:mm");clock=time;
        clock.setTypeface(Typeface.create("sans-serif-medium",0));clock.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        clock.setIncludeFontPadding(false);clock.setShadowLayer(Ui.dp(c,2),0,0,0x99000000);
        notificationIcons=new LinearLayout(c);notificationIcons.setGravity(Gravity.CENTER_VERTICAL);
        notificationIcons.setPadding(Ui.dp(c,5),0,0,0);notificationIcons.setClipChildren(true);
        symbols=new Symbols(c);
        addView(clock,new LayoutParams(-2,-1));
        addView(notificationIcons,new LayoutParams(0,-1,1));
        addView(symbols,new LayoutParams(-2,-1));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    @Override protected void onMeasure(int w,int h){
        int available=Math.max(0,MeasureSpec.getSize(w)-getPaddingLeft()-getPaddingRight()-Ui.dp(getContext(),52));
        symbols.widthLimit=available;
        super.onMeasure(w,h);
    }
    protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        filter.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        filter.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        try{
            if(Build.VERSION.SDK_INT>=33)getContext().registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
            else getContext().registerReceiver(receiver,filter);
            registered=true;
        }catch(RuntimeException ignored){}
        try{cm.registerDefaultNetworkCallback(signal);listening=true;}catch(RuntimeException ignored){}
        refresh();removeCallbacks(tick);postDelayed(tick,4000);
    }
    protected void onDetachedFromWindow(){
        removeCallbacks(tick);
        if(registered)try{getContext().unregisterReceiver(receiver);}catch(RuntimeException ignored){}
        registered=false;
        if(listening)try{cm.unregisterNetworkCallback(signal);}catch(RuntimeException ignored){}
        listening=false;super.onDetachedFromWindow();
    }
    private static int batteryLevel(Context c){
        BatteryManager bm=c.getSystemService(BatteryManager.class);
        int level=bm==null?-1:bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return level<0||level>100?-1:level;
    }
    private static boolean charging(Context c){
        BatteryManager bm=c.getSystemService(BatteryManager.class);return bm!=null&&bm.isCharging();
    }
    static String battery(Context c){
        int level=batteryLevel(c);
        return (charging(c)?"⚡":"")+(level<0?"—":level+"%");
    }
    static final class Mark {
        final String kind,description,text;
        final int level;
        Mark(String k,String d){this(k,d,-1,"");}
        Mark(String k,String d,int l,String t){kind=k;description=d;level=l;text=t;}
    }
    private void updateNotifications(){
        ArrayList<StatusBarNotification> list=new ArrayList<>();
        NoticeService service=NoticeService.connected;
        if(service!=null)try{
            StatusBarNotification[] all=service.getActiveNotifications();
            if(all!=null){
                Arrays.sort(all,(a,b)->Long.compare(b.getPostTime(),a.getPostTime()));
                Set<String> packages=new HashSet<>();
                for(StatusBarNotification n:all){
                    if(n.getPackageName().equals(getContext().getPackageName())||!Inbox.visible(n,false,false))continue;
                    if(n.getNotification().getSmallIcon()==null||!packages.add(n.getPackageName()))continue;
                    list.add(n);if(list.size()==3)break;
                }
            }
        }catch(RuntimeException ignored){}
        StringBuilder key=new StringBuilder();for(StatusBarNotification n:list)key.append(n.getKey()).append(n.getPostTime());
        if(key.toString().equals(notificationKey))return;
        notificationKey=key.toString();notificationIcons.removeAllViews();
        for(StatusBarNotification n:list)try{
            Drawable icon=n.getNotification().getSmallIcon().loadDrawable(getContext());
            if(icon==null)continue;icon=icon.mutate();icon.setTint(Ui.WHITE);
            ImageView v=new ImageView(getContext());v.setImageDrawable(icon);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            v.setContentDescription("Уведомление");int side=Ui.dp(getContext(),12);
            LayoutParams lp=new LayoutParams(side,side);lp.rightMargin=Ui.dp(getContext(),3);
            notificationIcons.addView(v,lp);
        }catch(RuntimeException ignored){}
    }
    private boolean allowed(String permission){
        return getContext().checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;
    }
    private static String generation(int type){
        switch(type){
            case TelephonyManager.NETWORK_TYPE_NR:return "5G";
            case TelephonyManager.NETWORK_TYPE_LTE:return "4G";
            case TelephonyManager.NETWORK_TYPE_HSPAP:return "H+";
            case TelephonyManager.NETWORK_TYPE_HSPA:case TelephonyManager.NETWORK_TYPE_HSDPA:case TelephonyManager.NETWORK_TYPE_HSUPA:return "H";
            case TelephonyManager.NETWORK_TYPE_UMTS:case TelephonyManager.NETWORK_TYPE_EVDO_0:
            case TelephonyManager.NETWORK_TYPE_EVDO_A:case TelephonyManager.NETWORK_TYPE_EVDO_B:case TelephonyManager.NETWORK_TYPE_EHRPD:return "3G";
            case TelephonyManager.NETWORK_TYPE_EDGE:return "E";
            case TelephonyManager.NETWORK_TYPE_GPRS:return "G";
            case TelephonyManager.NETWORK_TYPE_GSM:case TelephonyManager.NETWORK_TYPE_CDMA:case TelephonyManager.NETWORK_TYPE_1xRTT:return "2G";
            default:return "";
        }
    }
    private void addCellular(ArrayList<Mark> marks,boolean airplane,boolean cellData){
        if(airplane)return;
        Context c=getContext();TelephonyManager tm=c.getSystemService(TelephonyManager.class);
        if(tm==null)return;
        boolean any=false;
        if(allowed(Manifest.permission.READ_PHONE_STATE))try{
            SubscriptionManager sm=c.getSystemService(SubscriptionManager.class);
            List<SubscriptionInfo> subs=sm==null?null:sm.getActiveSubscriptionInfoList();
            int dataId=SubscriptionManager.getDefaultDataSubscriptionId();
            if(subs!=null){
                subs=new ArrayList<>(subs);
                subs.sort(Comparator.comparingInt(SubscriptionInfo::getSimSlotIndex));
                for(SubscriptionInfo sub:subs){
                    if(sub.getSimSlotIndex()<0)continue;
                    TelephonyManager t=tm.createForSubscriptionId(sub.getSubscriptionId());
                    SignalStrength ss=t.getSignalStrength();int level=ss==null?-1:ss.getLevel();
                    String gen=cellData && sub.getSubscriptionId()==dataId?generation(t.getDataNetworkType()):"";
                    if(!gen.isEmpty())marks.add(new Mark("text","Мобильная сеть "+gen,-1,gen));
                    String name="SIM "+(sub.getSimSlotIndex()+1);
                    marks.add(new Mark("cell",name+(level<0?" · сигнал недоступен":" · сигнал "+level+" из 4"),level,subs.size()>1?String.valueOf(sub.getSimSlotIndex()+1):""));
                    any=true;
                }
            }
        }catch(RuntimeException ignored){}
        if(!any)try{
            int state=tm.getSimState();
            if(cellData||state==TelephonyManager.SIM_STATE_READY){
                SignalStrength ss=null;try{ss=tm.getSignalStrength();}catch(RuntimeException ignored){}
                int level=ss==null?-1:ss.getLevel();
                String gen="";if(cellData)try{gen=generation(tm.getDataNetworkType());}catch(RuntimeException ignored){}
                if(!gen.isEmpty())marks.add(new Mark("text","Мобильная сеть "+gen,-1,gen));
                marks.add(new Mark("cell",level<0?"Мобильная сеть · уровень сигнала недоступен":"Мобильная сеть · сигнал "+level+" из 4",level,""));
            }
        }catch(RuntimeException ignored){}
    }
    private static int wifiLevel(int rssi){
        if(rssi<=-127||rssi>=0)return -1;
        return WifiManager.calculateSignalLevel(rssi,5);
    }
    void refresh(){
        Context c=getContext();ArrayList<Mark> marks=new ArrayList<>();
        boolean airplane=Settings.Global.getInt(c.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)==1;
        boolean wifi=false,vpn=false,cellData=false,ethernet=false;int wifiStrength=-1;
        try{
            NetworkCapabilities active=cm.getNetworkCapabilities(cm.getActiveNetwork());
            if(active!=null){
                vpn=active.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                cellData=active.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                wifi=active.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                ethernet=active.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
            }
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities cap=cm.getNetworkCapabilities(n);if(cap==null)continue;
                vpn|=cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                if(cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                    wifi=true;int level=wifiLevel(cap.getSignalStrength());
                    if(level<0&&cap.getTransportInfo() instanceof WifiInfo)
                        level=wifiLevel(((WifiInfo)cap.getTransportInfo()).getRssi());
                    wifiStrength=Math.max(wifiStrength,level);
                }
                if(vpn&&!wifi&&cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))cellData=true;
            }
        }catch(RuntimeException ignored){}
        if(wifi&&wifiStrength<0)try{
            WifiManager wm=c.getApplicationContext().getSystemService(WifiManager.class);
            WifiInfo info=wm==null?null:wm.getConnectionInfo();if(info!=null)wifiStrength=wifiLevel(info.getRssi());
        }catch(RuntimeException ignored){}
        // Optional state indicators; many system-only icons have no public read API.
        if(airplane)marks.add(new Mark("airplane","Авиарежим"));
        try{
            AlarmManager alarm=c.getSystemService(AlarmManager.class);
            if(alarm!=null&&alarm.getNextAlarmClock()!=null)marks.add(new Mark("alarm","Будильник включён"));
        }catch(RuntimeException ignored){}
        try{
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            int filter=nm==null?NotificationManager.INTERRUPTION_FILTER_UNKNOWN:nm.getCurrentInterruptionFilter();
            if(filter!=NotificationManager.INTERRUPTION_FILTER_UNKNOWN&&filter!=NotificationManager.INTERRUPTION_FILTER_ALL)marks.add(new Mark("dnd","Не беспокоить"));
            AudioManager audio=c.getSystemService(AudioManager.class);
            if(audio!=null){
                if(audio.getRingerMode()==AudioManager.RINGER_MODE_VIBRATE)marks.add(new Mark("vibrate","Вибрация"));
                else if(audio.getRingerMode()==AudioManager.RINGER_MODE_SILENT)marks.add(new Mark("mute","Без звука"));
            }
        }catch(RuntimeException ignored){}
        if(allowed(Manifest.permission.BLUETOOTH_CONNECT))try{
            BluetoothManager bm=c.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter=bm==null?null:bm.getAdapter();
            if(adapter!=null&&adapter.isEnabled())marks.add(new Mark("bluetooth","Bluetooth включён"));
        }catch(RuntimeException ignored){}
        try{
            NfcAdapter nfc=NfcAdapter.getDefaultAdapter(c);
            if(nfc!=null&&nfc.isEnabled())marks.add(new Mark("text","NFC включён",-1,"N"));
        }catch(RuntimeException ignored){}
        if(vpn)marks.add(new Mark("key","VPN"));
        if(ethernet)marks.add(new Mark("text","Ethernet",-1,"LAN"));
        if(wifi)marks.add(new Mark("wifi",wifiStrength<0?"Wi-Fi · сигнал недоступен":"Wi-Fi · сигнал "+wifiStrength+" из 4",wifiStrength,""));
        addCellular(marks,airplane,cellData&&!wifi);
        try{PowerManager pm=c.getSystemService(PowerManager.class);if(pm!=null&&pm.isPowerSaveMode())marks.add(new Mark("saving","Энергосбережение"));}catch(RuntimeException ignored){}
        int level=batteryLevel(c);boolean charge=charging(c);
        marks.add(new Mark("battery","Аккумулятор "+(level<0?"неизвестен":level+"%")+(charge?" · зарядка":""),level,charge?"charge":""));
        StringBuilder description=new StringBuilder("Строка состояния");
        for(Mark mark:marks)description.append(" · ").append(mark.description);
        setContentDescription(description.toString());symbols.setMarks(marks);
        updateNotifications();
    }

    /** Compact vector status icons use only measured Android state. Battery stays rightmost. */
    static final class Symbols extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private ArrayList<Mark> marks=new ArrayList<>();
        int widthLimit=Integer.MAX_VALUE;
        final float density;
        Symbols(Context c){super(c);density=c.getResources().getDisplayMetrics().density;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void setMarks(ArrayList<Mark> value){
            int before=desiredWidth();marks=value;
            if(before!=desiredWidth())requestLayout();invalidate();
        }
        int width(Mark m){
            if("battery".equals(m.kind))return Ui.dp(getContext(),35);
            if("text".equals(m.kind))return Ui.dp(getContext(),Math.max(14,7*m.text.length()+2));
            if("cell".equals(m.kind)&&!m.text.isEmpty())return Ui.dp(getContext(),19);
            return Ui.dp(getContext(),15);
        }
        int desiredWidth(){int w=0;for(Mark m:marks)w+=width(m);return w;}
        @Override protected void onMeasure(int ws,int hs){
            setMeasuredDimension(resolveSize(Math.min(widthLimit,desiredWidth()),ws),resolveSize(Ui.dp(getContext(),20),hs));
        }
        private void line(Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,p);}
        private void stroke(int alpha){p.setColor(Ui.WHITE);p.setAlpha(alpha);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.45f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
        private void fill(int alpha){p.setColor(Ui.WHITE);p.setAlpha(alpha);p.setStyle(Paint.Style.FILL);}
        private void string(Canvas c,String t,float x,float y,float size,int color){
            p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTypeface(Typeface.create("sans-serif-medium",0));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(size);c.drawText(t,x,y,p);
        }
        @Override protected void onDraw(Canvas c){
            float x=getWidth(),cy=getHeight()/2f;
            for(int i=marks.size()-1;i>=0;i--){
                Mark m=marks.get(i);int w=width(m);
                if(x-w<0)continue;
                x-=w;c.save();c.translate(x,cy);c.scale(density,density);c.translate(1,-7);
                glyph(c,m,w/density-2);c.restore();
            }
        }
        private void glyph(Canvas c,Mark m,float w){
            stroke(255);
            switch(m.kind){
                case "text":string(c,m.text,w/2,10.5f,10,Ui.WHITE);break;
                case "battery":{
                    fill(255);c.drawRoundRect(0,1.8f,w-2,12.2f,5.2f,5.2f,p);c.drawRoundRect(w-1.6f,5f,w,9f,.6f,.6f,p);
                    String value=m.level<0?"?":m.level+"%";
                    if("charge".equals(m.text)){
                        string(c,value,(w-5)/2,10.2f,8.5f,0xFF13233C);
                        p.setColor(0xFF13233C);Path bolt=new Path();bolt.moveTo(w-7,3);bolt.lineTo(w-11,7.5f);bolt.lineTo(w-8.5f,7.5f);bolt.lineTo(w-9.5f,11.3f);bolt.lineTo(w-5,6.1f);bolt.lineTo(w-7.5f,6.1f);bolt.close();c.drawPath(bolt,p);
                    }else string(c,value,(w-2)/2,10.3f,9,0xFF13233C);
                    break;
                }
                case "cell":{
                    for(int i=0;i<4;i++){fill(m.level>=i+1?255:65);float h=3+2.7f*i;c.drawRoundRect(.5f+2.9f*i,12.5f-h,2.7f+2.9f*i,12.5f,.5f,.5f,p);}
                    if(m.level<0)string(c,"?",6.5f,10.5f,9,Ui.WHITE);
                    if(!m.text.isEmpty())string(c,m.text,w-2,6f,6.5f,Ui.WHITE);
                    break;
                }
                case "wifi":{
                    for(int i=0;i<3;i++){float radius=7.1f-i*2.35f;stroke(m.level>=3-i?255:65);c.drawArc(6.5f-radius,11-radius,6.5f+radius,11+radius,230,80,false,p);}
                    fill(m.level>0?255:65);c.drawCircle(6.5f,11.8f,1.15f,p);
                    if(m.level<0)string(c,"?",6.5f,10.4f,8.5f,Ui.WHITE);
                    break;
                }
                case "key":c.drawCircle(4,5.5f,3.2f,p);line(c,7,5.5f,12,10.5f);line(c,10,8.8f,12,6.8f);line(c,11.9f,10.5f,13,9.3f);break;
                case "alarm":c.drawCircle(6.6f,7.4f,4.8f,p);line(c,6.6f,7.4f,6.6f,4.6f);line(c,6.6f,7.4f,9,8.7f);line(c,1,3,3,1);line(c,10,1,12,3);break;
                case "dnd":c.drawCircle(6.5f,7,5.3f,p);line(c,3,7,10,7);break;
                case "bluetooth":line(c,6.5f,1,6.5f,13);line(c,6.5f,1,10.5f,4.5f);line(c,10.5f,4.5f,3.2f,10.8f);line(c,3.2f,3.2f,10.5f,9.5f);line(c,10.5f,9.5f,6.5f,13);break;
                case "vibrate":c.drawRoundRect(4,2,9,12,1,1,p);line(c,1.5f,4,1.5f,10);line(c,11.5f,4,11.5f,10);break;
                case "mute":line(c,1,5,4,5);line(c,4,5,7,2);line(c,7,2,7,12);line(c,7,12,4,9);line(c,4,9,1,9);line(c,1,9,1,5);line(c,9,5,13,9);line(c,13,5,9,9);break;
                case "airplane":fill(255);Path a=new Path();a.moveTo(6.2f,.4f);a.lineTo(7.6f,.4f);a.lineTo(7.6f,5.3f);a.lineTo(13,9.1f);a.lineTo(13,10.6f);a.lineTo(7.6f,8);a.lineTo(7.6f,11.7f);a.lineTo(10,13);a.lineTo(10,13.7f);a.lineTo(6.9f,13.1f);a.lineTo(3.8f,13.7f);a.lineTo(3.8f,13);a.lineTo(6.2f,11.7f);a.lineTo(6.2f,8);a.lineTo(.8f,10.6f);a.lineTo(.8f,9.1f);a.lineTo(6.2f,5.3f);a.close();c.drawPath(a,p);break;
                case "saving":c.drawOval(1,2,12,10,p);line(c,2,12,10,4);break;
            }
        }
    }
}
