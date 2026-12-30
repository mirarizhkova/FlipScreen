package dev.rina.flipdeck;

import android.service.notification.*;
import java.util.*;

public final class NoticeService extends NotificationListenerService {
    static NoticeService connected;
    static final Set<Inbox> views=Collections.newSetFromMap(new WeakHashMap<>());
    static final Map<String,Long> hidden=new HashMap<>();
    static void changed(){for(Inbox v:new ArrayList<>(views))v.queue();}
    public void onListenerConnected(){connected=this;changed();}
    public void onListenerDisconnected(){if(connected==this){connected=null;hidden.clear();changed();}}
    public void onDestroy(){onListenerDisconnected();super.onDestroy();}
    public void onNotificationPosted(StatusBarNotification n){hidden.remove(n.getKey());changed();}
    public void onNotificationRemoved(StatusBarNotification n){hidden.remove(n.getKey());changed();}
}
