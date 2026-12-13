// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.content.*;
import android.content.pm.PackageManager;

/** LibrePods accepts this command on its running service. There is no result callback.
 * Never pass a number, device identifier, or call state to the companion. */
final class Libre {
    static final String PACKAGE="me.kavishdevar.librepods";
    static final String ACTION=PACKAGE+".SET_ANC_MODE";
    static boolean installed(Context c) {
        try {return c.getPackageManager().getApplicationInfo(PACKAGE, 0).enabled;}
        catch(PackageManager.NameNotFoundException | RuntimeException missing){return false;}
    }
    static boolean request(Context c,int target){
        if((target!=Aacp.ANC && target!=Aacp.TRANSPARENT) || !installed(c)) return false;
        try {
            c.sendBroadcast(new Intent(ACTION).setPackage(PACKAGE)
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY).putExtra("mode",target));
            return true;
        } catch(RuntimeException denied) {return false;}
    }
}
