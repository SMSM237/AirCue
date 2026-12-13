// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.content.*;

public final class StartReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) &&
           !Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;
        Prefs p=new Prefs(c);
        if(p.enabled() && p.ready()) AirService.launch(c);
    }
}
