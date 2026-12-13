// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.os.Looper;
import android.bluetooth.*;

/** For the disposable local Android emulator. No connect(), scanning or network access. */
public final class LocalSocketTest {
    @SuppressWarnings("deprecation")
    public static void main(String[] args) throws Exception {
        Looper.prepareMainLooper();
        BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
        if(adapter==null) {System.out.println("Emulator has no Bluetooth adapter");return;}
        BluetoothDevice dummy=adapter.getRemoteDevice("02:00:00:00:00:11");
        try(BluetoothSocket s=ClassicSocket.open(adapter,dummy)) {
            if(s.getConnectionType()!=BluetoothSocket.TYPE_L2CAP || s.isConnected())throw new AssertionError("Unexpected socket");
            System.out.println("PASS  Local classic L2CAP socket created without connecting");
        }
    }
}
