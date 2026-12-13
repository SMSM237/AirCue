// Emulator-only fixture. No test broadcast, server, or mock path exists in the distributed APK.
package dev.smsm.aircue2;

import android.app.Application;
import android.bluetooth.*;
import android.util.Log;

public final class Fixture extends Application {
    @Override public void onCreate(){
        super.onCreate();
        Prefs p=new Prefs(this);
        p.device("02:00:00:00:00:11","AirPods Pro 2");
        p.enabled(true);
        if(p.bluetooth()) new Thread(()->{
            // Only create the local socket. The test never attempts a radio connection.
            try {
                BluetoothAdapter bt=getSystemService(BluetoothManager.class).getAdapter();
                try(BluetoothSocket s=ClassicSocket.open(bt,bt.getRemoteDevice(p.address()))) {
                    Log.i("CueTest","Local classic socket type = "+s.getConnectionType());
                }
            } catch(Throwable e) {Log.e("CueTest","Socket constructor unavailable",e);}
        }).start();
    }
}
