// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.content.Context;
import android.telephony.*;
import java.util.*;

/** A per-SIM listener prevents an idle second line from ending the current call. */
final class Calls {
    interface Events { void phone(boolean ringing, boolean offHook); void noPhone(); }
    private final Context context;
    private final TelephonyManager telephony;
    private final SubscriptionManager subscriptions;
    private final Events events;
    private final Map<Integer,Line> lines=new HashMap<>();
    private boolean stopped, listening;
    private final SubscriptionManager.OnSubscriptionsChangedListener changes =
        new SubscriptionManager.OnSubscriptionsChangedListener() {
            @Override public void onSubscriptionsChanged(){sync();}
        };

    Calls(Context c,Events e) {
        context=c;
        events=e;
        telephony=c.getSystemService(TelephonyManager.class);
        subscriptions=c.getSystemService(SubscriptionManager.class);
    }
    private final class Line extends TelephonyCallback implements TelephonyCallback.CallStateListener {
        final TelephonyManager manager;
        int state;
        Line(TelephonyManager manager) {this.manager=manager;}
        public void onCallStateChanged(int state) {
            if(stopped || !lines.containsValue(this)) return;
            this.state=state;
            report();
        }
        void close(){try {manager.unregisterTelephonyCallback(this);} catch(RuntimeException ignored){}}
    }
    void start() {
        if(telephony==null){events.noPhone();return;}
        sync();
        if(!stopped && subscriptions!=null) try {
            subscriptions.addOnSubscriptionsChangedListener(context.getMainExecutor(),changes);
            listening=true;
        } catch(RuntimeException ignored) { /* initial snapshot is still registered */ }
    }
    private void sync() {
        if(stopped) return;
        Set<Integer> ids=new HashSet<>();
        try {
            List<SubscriptionInfo> all=subscriptions==null ? null : subscriptions.getActiveSubscriptionInfoList();
            if(all!=null) for(SubscriptionInfo line:all) ids.add(line.getSubscriptionId());
        } catch(RuntimeException ignored) {}
        if(ids.isEmpty()) ids.add(-1);
        if(ids.equals(lines.keySet())) return;
        for(int remove:new HashSet<>(lines.keySet())) if(!ids.contains(remove)) lines.remove(remove).close();
        for(int id:ids) if(!lines.containsKey(id)) {
            try {
                Line line=new Line(id<0 ? telephony : telephony.createForSubscriptionId(id));
                lines.put(id,line);
                line.manager.registerTelephonyCallback(context.getMainExecutor(),line);
            } catch(RuntimeException e) {
                lines.remove(id);
            }
        }
        if(lines.isEmpty()) events.noPhone();
        else report();
    }
    private void report() {
        boolean ring=false,hook=false;
        for(Line line:lines.values()) {
            ring|=line.state==TelephonyManager.CALL_STATE_RINGING;
            hook|=line.state==TelephonyManager.CALL_STATE_OFFHOOK;
        }
        events.phone(ring,hook);
    }
    int registeredLines(){return lines.size();}
    void stop() {
        stopped=true;
        if(listening) try{subscriptions.removeOnSubscriptionsChangedListener(changes);}catch(RuntimeException ignored){}
        for(Line line:lines.values()) line.close();
        lines.clear();
    }
}
