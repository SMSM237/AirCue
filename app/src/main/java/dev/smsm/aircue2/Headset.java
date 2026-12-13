// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.bluetooth.*;
import android.content.*;
import android.os.*;

/** Only act while the selected, paired device is connected for calls or music. */
final class Headset implements PodLink.Listener {
    enum State { WAITING, NO_BT, NOT_PAIRED, CONNECTING, READY, UNSUPPORTED, FAILED, DENIED,
        OPEN_FAILED, NO_DATA, NO_MODE, RELAY, LIBRE_MISSING }
    interface Events { void status(State state); void mode(int mode); }
    private final Context context;
    private final String id;
    private final BluetoothAdapter adapter;
    private final Events events;
    private final boolean relay;
    private BluetoothProfile hfp,media;
    private final Handler main=new Handler(Looper.getMainLooper());
    private PodLink link;
    private boolean stopped,registered,requestingHfp,requestingMedia;
    private int retries;
    private final Runnable check=this::inspect;
    private final Runnable noResponse=()->{ if(link!=null) fail(link,State.NO_MODE); };
    String audio="확인 전";

    Headset(Context c,String address,Events e) {
        context=c;
        id=address;
        events=e;
        relay=new Prefs(c).relay();
        BluetoothManager manager=c.getSystemService(BluetoothManager.class);
        adapter=manager==null ? null : manager.getAdapter();
    }

    private final BluetoothProfile.ServiceListener profiles=new BluetoothProfile.ServiceListener() {
        public void onServiceConnected(int profile,BluetoothProfile proxy) {
            if(stopped) {closeProfile(profile,proxy);return;}
            if(profile==BluetoothProfile.HEADSET){hfp=proxy;requestingHfp=false;}
            if(profile==BluetoothProfile.A2DP){media=proxy;requestingMedia=false;}
            inspect();
        }
        public void onServiceDisconnected(int profile) {
            if(profile==BluetoothProfile.HEADSET){hfp=null;requestingHfp=false;}
            if(profile==BluetoothProfile.A2DP){media=null;requestingMedia=false;}
            if(!stopped) retryIn(500);
        }
    };
    private final BroadcastReceiver changes=new BroadcastReceiver() {
        public void onReceive(Context c, Intent intent) {
            // Re-query the OS, never accept a device or mode in another app's intent.
            if(!stopped) inspect();
        }
    };
    void start() {
        try {
            IntentFilter filter=new IntentFilter(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
            filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
            filter.addAction(BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED);
            filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            context.registerReceiver(changes,filter,Context.RECEIVER_EXPORTED);
            registered=true;
            inspect();
        } catch(SecurityException e) {reset(State.DENIED);}
    }
    private void profiles() {
        if(hfp==null && !requestingHfp) {
            requestingHfp=true;
            try {requestingHfp=adapter.getProfileProxy(context,profiles,BluetoothProfile.HEADSET);}
            catch(RuntimeException e){requestingHfp=false;}
        }
        if(media==null && !requestingMedia) {
            requestingMedia=true;
            try {requestingMedia=adapter.getProfileProxy(context,profiles,BluetoothProfile.A2DP);}
            catch(RuntimeException e){requestingMedia=false;}
        }
    }
    private boolean connected(BluetoothProfile p,BluetoothDevice chosen){
        try {return p!=null && p.getConnectionState(chosen)==BluetoothProfile.STATE_CONNECTED;}
        catch(SecurityException restricted){throw restricted;}
        catch(RuntimeException unavailable){return false;}
    }
    private boolean audioConnected(BluetoothDevice chosen) {
        boolean call=connected(hfp,chosen),music=connected(media,chosen);
        audio=call?(music?"통화 + 미디어":"통화"):music?"미디어만 연결":"연결 대기";
        return call || music;
    }
    private void inspect() {
        if(stopped) return;
        try {
            if(adapter==null || !adapter.isEnabled()) {audio="블루투스 꺼짐";reset(State.NO_BT);return;}
            if(!BluetoothAdapter.checkBluetoothAddress(id)) {reset(State.NOT_PAIRED);return;}
            BluetoothDevice chosen=adapter.getRemoteDevice(id);
            if(chosen.getBondState()!=BluetoothDevice.BOND_BONDED) {audio="페어링 필요";reset(State.NOT_PAIRED);return;}
            profiles();
            if(!audioConnected(chosen)) {
                reset(State.WAITING);
                if(hfp==null || media==null) retryIn(6000);
                return;
            }
            main.removeCallbacks(check);
            if(relay) {
                events.status(Libre.installed(context)?State.RELAY:State.LIBRE_MISSING);
            } else if(link==null) {
                link=new PodLink(this);
                events.status(State.CONNECTING);
                link.connect(adapter,chosen);
            }
        } catch(SecurityException e) {reset(State.DENIED);}
          catch(RuntimeException e) {reset(State.FAILED);retryIn(15000);}
    }
    boolean relay(int mode){
        if(!relay || stopped || adapter==null) return false;
        try {
            BluetoothDevice chosen=adapter.getRemoteDevice(id);
            if(!adapter.isEnabled() || chosen.getBondState()!=BluetoothDevice.BOND_BONDED ||
                    !audioConnected(chosen)) return false;
            return Libre.request(context,mode);
        } catch(RuntimeException e){return false;}
    }
    void checkNow(){inspect();}
    private void reset(State state) {
        main.removeCallbacksAndMessages(null);
        retries=0;
        drop();
        events.status(state);
    }
    private void drop() {
        PodLink old=link;
        link=null;
        if(old!=null) old.close();
    }
    private void retryIn(long delay) {
        main.removeCallbacks(check);
        main.postDelayed(check,delay);
    }
    void retry() {
        reset(State.WAITING);
        inspect();
    }
    @Override public void packet(PodLink source,int mode) {
        if(stopped || source!=link) return;
        retries=0;
        main.removeCallbacks(noResponse);
        events.mode(mode);
    }
    @Override public void fail(PodLink source,State reason) {
        if(stopped || source!=link) return;
        main.removeCallbacks(noResponse);
        drop();
        events.status(reason);
        if(reason!=State.UNSUPPORTED) {
            long[] backoff={3000,8000,18000,60000,180000};
            retryIn(backoff[Math.min(retries,backoff.length-1)]);
            if(retries<backoff.length-1) retries++;
        }
    }
    void change(int mode) {if(link!=null) link.send(Aacp.setMode(mode));}
    void refresh() {
        if(link==null) return;
        link.send(Aacp.NOTIFY);
        main.removeCallbacks(noResponse);
        main.postDelayed(noResponse,4000);
    }
    private void closeProfile(int which,BluetoothProfile p) {
        try { if(adapter!=null && p!=null) adapter.closeProfileProxy(which,p); }
        catch(RuntimeException ignored) {}
    }
    void stop() {
        stopped=true;
        main.removeCallbacksAndMessages(null);
        drop();
        if(registered) context.unregisterReceiver(changes);
        closeProfile(BluetoothProfile.HEADSET,hfp);
        closeProfile(BluetoothProfile.A2DP,media);
        hfp=media=null;
    }
}
