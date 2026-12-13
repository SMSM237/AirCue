// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.telecom.TelecomManager;

/**
 * Optional dialer-specific proxy for call connection. Android sends all kinds of
 * notifications to this service. Inspect only the posting app, call classification
 * and count-up timer fields during the selected phone's outgoing session.
 */
public final class PhoneClock extends NotificationListenerService {
    static boolean bound;
    private static PhoneClock instance;
    private final Handler main=new Handler(Looper.getMainLooper());
    private String pendingKey;
    private long session;
    private int attempt;
    private final int[] delays={500,1500,3000,5000,10000,16000};
    private final Runnable check=this::checkSameCall;
    static void clear(){
        if(instance!=null)instance.cancel();
    }
    private void cancel(){
        main.removeCallbacks(check);pendingKey=null;session=0;attempt=0;
    }
    static ComponentName component(Context c){return new ComponentName(c,PhoneClock.class);}
    static boolean allowed(Context c) {
        try {return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(component(c));}
        catch(RuntimeException ignored){return false;}
    }
    static String dialer(Context c) {
        try{return c.getSystemService(TelecomManager.class).getDefaultDialerPackage();}
        catch(RuntimeException ignored){return null;}
    }

    static boolean acceptsPackage(String pkg,String dialer) {
        if(pkg==null || pkg.isEmpty())return false;
        if(pkg.equals(dialer))return true;
        return switch(pkg) {
            case "com.samsung.android.incallui", "com.samsung.android.dialer", "com.samsung.android.app.telephonyui",
                 "com.android.incallui", "com.android.phone", "com.android.server.telecom",
                 "com.android.dialer", "com.google.android.dialer" -> true;
            default -> false;
        };
    }
    static boolean samsung(String pkg){
        return "com.samsung.android.incallui".equals(pkg) || "com.samsung.android.dialer".equals(pkg)
                || "com.samsung.android.app.telephonyui".equals(pkg);
    }
    static boolean candidate(String pkg,Notification n) {
        if(callNotification(n))return true;
        if(n==null || n.extras==null || !samsung(pkg))return false;
        // Some Samsung layouts change template or ongoing flags at pickup.
        if(n.extras.getInt(Notification.EXTRA_CALL_TYPE,0)!=0)return false;
        boolean custom=n.contentView!=null || n.bigContentView!=null || n.headsUpContentView!=null
                || n.extras.containsKey(CallTimers.NOW_CLOCK);
        return (Notification.CATEGORY_CALL.equals(n.category) && custom) ||
                (n.category==null && "com.samsung.android.incallui".equals(pkg)
                 && (n.flags & Notification.FLAG_ONGOING_EVENT)!=0);
    }
    static boolean callNotification(Notification n) {
        if(n==null || n.extras==null)return false;
        int type=n.extras.getInt(Notification.EXTRA_CALL_TYPE,Notification.CallStyle.CALL_TYPE_UNKNOWN);
        if(type==Notification.CallStyle.CALL_TYPE_ONGOING)return true;
        if(type!=Notification.CallStyle.CALL_TYPE_UNKNOWN)return false;
        return Notification.CATEGORY_CALL.equals(n.category) && (n.flags & Notification.FLAG_ONGOING_EVENT)!=0;
    }
    @Override public void onListenerConnected(){
        super.onListenerConnected();instance=this;bound=true;AirService.signal();
    }
    @Override public void onListenerDisconnected(){
        detach();super.onListenerDisconnected();
    }
    private void detach(){
        cancel();
        if(instance==this){instance=null;bound=false;AirService.signal();}
    }
    @Override public void onDestroy(){detach();super.onDestroy();}
    @Override public void onNotificationPosted(StatusBarNotification item) {
        AirService owner=AirService.current;
        if(item==null || owner==null || !owner.awaitingClock())return;
        if(!Process.myUserHandle().equals(item.getUser()))return;
        try {
            String pkg=item.getPackageName();
            if(!acceptsPackage(pkg,owner.dialer))return;
            Notification n=item.getNotification();
            if(!candidate(pkg,n) || item.getPostTime()<owner.dialStarted)return;
            owner.clockPosted(n,item.getPostTime(),pkg);
            if(bound && instance==this && owner.awaitingClock() && samsung(pkg)){
                // Ask for the full version of this one call notification only.
                // Never enumerate other notifications or poll phone state to assume an answer.
                if(session!=owner.dialStarted){cancel();session=owner.dialStarted;}
                pendingKey=item.getKey();
                if(attempt<delays.length && !main.hasCallbacks(check))
                    main.postDelayed(check,delays[attempt]);
            }
        } catch(RuntimeException ignored){ /* Ignore malformed vendor extras. */ }
    }

    private void checkSameCall(){
        AirService owner=AirService.current;
        if(pendingKey==null || !bound || instance!=this || owner==null ||
                !owner.awaitingClock() || owner.dialStarted!=session){cancel();return;}
        try {
            StatusBarNotification[] list=getActiveNotifications(new String[]{pendingKey});
            if(list!=null)for(StatusBarNotification item:list){
                if(item==null || !pendingKey.equals(item.getKey()) || !Process.myUserHandle().equals(item.getUser()))continue;
                if(!samsung(item.getPackageName()))continue;
                owner.clockPosted(item.getNotification(),item.getPostTime(),item.getPackageName(),true);
                break;
            }
        } catch(RuntimeException ignored){}
        if(owner.awaitingClock() && ++attempt<delays.length) main.postDelayed(check,delays[attempt]);
        else pendingKey=null;
    }
}
