// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;

final class Prefs {
    private final Context context;
    private final SharedPreferences p;
    Prefs(Context c) {
        context=c.getApplicationContext();
        p=context.getSharedPreferences("device",Context.MODE_PRIVATE);
    }
    String address(){return p.getString("address","");}
    String name(){return p.getString("name","AirPods");}
    void device(String id,String name){ p.edit().putString("address",id).putString("name",name).apply(); }
    boolean enabled(){return p.getBoolean("enabled",false);}
    void enabled(boolean on){p.edit().putBoolean("enabled",on).apply();}
    boolean answer(){return p.getBoolean("answer",false);}
    void answer(boolean on){p.edit().putBoolean("answer",on).apply();}
    boolean outgoing(){return p.getBoolean("outgoing",true);}
    void outgoing(boolean on){p.edit().putBoolean("outgoing",on).apply();}
    boolean waitForPeer(){return p.getBoolean("wait_for_peer",true);}
    void waitForPeer(boolean value){p.edit().putBoolean("wait_for_peer",value).apply();}
    boolean systemSource(){return p.getBoolean("use_telecom",false);}
    void systemSource(boolean value){p.edit().putBoolean("use_telecom",value).apply();}
    boolean waitEnabled(){return outgoing() && waitForPeer();}
    String outgoingLabel(){return !outgoing()?"끔":waitForPeer()?"연결될 때":"걸 때";}
    boolean relay(){return p.getBoolean("libre",false);}
    void relay(boolean on){p.edit().putBoolean("libre",on).apply();}
    boolean restore(){return p.getBoolean("restore",true);}
    void restore(boolean on){p.edit().putBoolean("restore",on).apply();}
    boolean granted(String permission){return context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    boolean bluetooth(){return granted(Manifest.permission.BLUETOOTH_CONNECT);}
    boolean phone(){return granted(Manifest.permission.READ_PHONE_STATE);}
    boolean ready(){return !address().isEmpty() && bluetooth() && phone();}
    void forget(){p.edit().remove("address").remove("name").remove("libre").remove("use_telecom").putBoolean("enabled",false).apply();}
}
