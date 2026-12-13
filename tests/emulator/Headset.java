// Test source-set replacement for the radio. Regular APK builds never include this file.
package dev.smsm.aircue2;

import android.content.Context;
import android.os.*;
import android.util.Log;

final class Headset {
    enum State { WAITING, NO_BT, NOT_PAIRED, CONNECTING, READY, UNSUPPORTED, FAILED, DENIED,
        OPEN_FAILED, NO_DATA, NO_MODE, RELAY, LIBRE_MISSING }
    interface Events {void status(State state); void mode(int mode);}
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Events events;
    private int mode=Aacp.ANC;
    Headset(Context context,String address,Events e){events=e;}
    void start(){events.status(State.CONNECTING);refresh();}
    String audio="테스트";
    void checkNow(){}
    boolean relay(int value){return false;}
    void retry(){start();}
    void change(int value){
        Log.i("CueTest","Write "+value);
        mode=Aacp.readMode(Aacp.setMode(value),11);
        refresh();
    }
    void refresh(){main.postDelayed(()->{
        Log.i("CueTest","Report "+mode);
        events.mode(mode);
    },180);}
    void stop(){main.removeCallbacksAndMessages(null);}
}
