// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.content.Context;
import android.telecom.Call;
import android.telecom.InCallService;
import android.telecom.TelecomManager;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Optional non-UI companion. Does not replace the dialer, operate on a call,
 * inspect caller identities or request a watch / glasses profile for headphones.
 * A plain association does not guarantee the MANAGE_ONGOING_CALLS app-op.
 */
public final class ActiveCallService extends InCallService {
    private static ActiveCallService live;
    private final Set<Call> tracked=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Call.Callback callback=new Call.Callback() {
        @Override public void onStateChanged(Call call,int state) {
            if(state==Call.STATE_ACTIVE)check(call);
        }
        @Override public void onDetailsChanged(Call call,Call.Details details){check(call);}
        @Override public void onCallDestroyed(Call call){remove(call);}
    };
    static int association(Context c,String address) {
        if(address==null || address.isEmpty())return -1;
        try {
            CompanionDeviceManager manager=c.getSystemService(CompanionDeviceManager.class);
            if(manager!=null)for(AssociationInfo a:manager.getMyAssociations())
                if(a.getDeviceMacAddress()!=null && address.equalsIgnoreCase(a.getDeviceMacAddress().toString()))return a.getId();
        } catch(RuntimeException ignored) {}
        return -1;
    }
    static boolean available(Context c,String device) {
        try {
            TelecomManager m=c.getSystemService(TelecomManager.class);
            return m!=null && m.hasManageOngoingCallsPermission() && association(c,device)>=0;
        } catch(RuntimeException ignored){return false;}
    }
    static boolean eligible(int direction,int state,boolean external,boolean selfManaged) {
        return direction==Call.Details.DIRECTION_OUTGOING && state==Call.STATE_ACTIVE && !external && !selfManaged;
    }
    private void check(Call call) {
        AirService owner=AirService.current;
        if(owner==null || !owner.awaitingSystem() || !tracked.contains(call))return;
        Call.Details d=call.getDetails();
        if(d!=null && eligible(d.getCallDirection(),d.getState(),
                d.hasProperty(Call.Details.PROPERTY_IS_EXTERNAL_CALL),d.hasProperty(Call.Details.PROPERTY_SELF_MANAGED)))
            owner.systemActive(d.getConnectTimeMillis());
    }
    static void checkCurrent() {
        if(live!=null) for(Call c:live.tracked)live.check(c);
    }
    @Override public void onCallAdded(Call call) {
        live=this;
        if(call!=null && tracked.add(call)){
            call.registerCallback(callback);
            check(call);
        }
    }
    private void remove(Call call){if(tracked.remove(call))call.unregisterCallback(callback);}
    @Override public void onCallRemoved(Call call){remove(call);}
    @Override public void onDestroy(){
        for(Call call:tracked)call.unregisterCallback(callback);
        tracked.clear();
        if(live==this)live=null;
        super.onDestroy();
    }
}
