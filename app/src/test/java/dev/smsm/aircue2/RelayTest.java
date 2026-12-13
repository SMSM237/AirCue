// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.Application;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.*;
import android.os.Looper;
import android.telephony.TelephonyManager;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.android.controller.ServiceController;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class RelayTest {
    Application app;
    Prefs p;
    ShadowApplication shadow;
    ShadowBluetoothAdapter adapter;
    ShadowTelephonyManager phone;
    BluetoothDevice chosen;
    boolean connected=true;
    ServiceController<AirService> controller;
    AirService s;
    @Before public void setup() {
        app=RuntimeEnvironment.getApplication();
        shadow=Shadow.extract(app);
        shadow.grantPermissions("android.permission.READ_PHONE_STATE","android.permission.BLUETOOTH_CONNECT");
        p=new Prefs(app);
        p.device("02:00:00:00:00:11","AirPods Test");
        p.enabled(true);p.relay(true);
        BluetoothAdapter bt=app.getSystemService(BluetoothManager.class).getAdapter();
        adapter=Shadow.extract(bt);
        adapter.setEnabled(true);
        chosen=bt.getRemoteDevice(p.address());
        ((ShadowBluetoothDevice)Shadow.extract(chosen)).setBondState(BluetoothDevice.BOND_BONDED);
        adapter.setBondedDevices(Set.of(chosen));
        controller=Robolectric.buildService(AirService.class).create();
        s=controller.get();
        phone=Shadow.extract(s.getSystemService(TelephonyManager.class));
    }
    @After public void end(){controller.destroy();}
    static void install(Application app){
        ShadowPackageManager pm=Shadow.extract(app.getPackageManager());
        PackageInfo info=new PackageInfo();
        info.packageName=Libre.PACKAGE;info.applicationInfo=new ApplicationInfo();
        info.applicationInfo.enabled=true;info.applicationInfo.packageName=Libre.PACKAGE;
        pm.installPackage(info);
        assertTrue(Libre.installed(app));
    }
    private void launch(int which){
        adapter.setProfileProxy(which,new BluetoothProfile(){
            public int getConnectionState(BluetoothDevice d){return connected && d.equals(chosen)?STATE_CONNECTED:STATE_DISCONNECTED;}
            public List<BluetoothDevice> getConnectedDevices(){return connected?List.of(chosen):List.of();}
            public List<BluetoothDevice> getDevicesMatchingConnectionStates(int[] states){return getConnectedDevices();}
        });
        s.onStartCommand(new Intent(app,AirService.class),0,1);
        ((ShadowLooper)Shadow.extract(Looper.getMainLooper())).idle();
    }
    private String commands(){
        StringBuilder seq=new StringBuilder();
        for(Intent i:shadow.getBroadcastIntents()) if(Libre.ACTION.equals(i.getAction())) {
            assertEquals("me.kavishdevar.librepods.SET_ANC_MODE",i.getAction());
            assertEquals("me.kavishdevar.librepods",i.getPackage());
            assertEquals(Set.of("mode"),i.getExtras().keySet());
            assertTrue((i.getFlags() & Intent.FLAG_RECEIVER_REGISTERED_ONLY)!=0);
            seq.append(i.getIntExtra("mode",0));
        }
        return seq.toString();
    }
    @Test public void defaultHeldForClockThenRestored(){
        install(app);launch(BluetoothProfile.HEADSET);
        phone.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals("",commands());
        android.app.Notification n=new android.app.Notification();
        n.when=System.currentTimeMillis();
        n.category=android.app.Notification.CATEGORY_CALL;
        n.flags=android.app.Notification.FLAG_ONGOING_EVENT;
        s.clockPosted(n,n.when);
        assertEquals("",commands());
        n.extras.putBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER,true);
        s.clockPosted(n,n.when);s.clockPosted(n,n.when);
        assertEquals("3",commands());
        phone.setCallState(TelephonyManager.CALL_STATE_IDLE);
        assertEquals("32",commands());
    }
    @Test public void defaultSystemCancelThenNextCall(){
        p.systemSource(true);
        install(app);launch(BluetoothProfile.HEADSET);
        phone.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        phone.setCallState(TelephonyManager.CALL_STATE_IDLE);
        s.systemActive(System.currentTimeMillis());assertEquals("",commands());
        phone.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals("",commands());
        s.systemActive(System.currentTimeMillis());assertEquals("3",commands());
        phone.setCallState(TelephonyManager.CALL_STATE_IDLE);assertEquals("32",commands());
    }
    @Test public void outgoingHandsFree(){
        p.waitForPeer(false);
        install(app);launch(BluetoothProfile.HEADSET);
        assertEquals(s.diagnostics(),Headset.State.RELAY,s.state);
        phone.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals("3",commands());
        assertEquals(Aacp.UNKNOWN,s.flow.mode);
        phone.setCallState(TelephonyManager.CALL_STATE_IDLE);
        assertEquals("32",commands());
    }
    @Test public void mediaOnlyIncoming(){
        install(app);launch(BluetoothProfile.A2DP);
        assertEquals(s.diagnostics(),Headset.State.RELAY,s.state);
        phone.setCallState(TelephonyManager.CALL_STATE_RINGING);
        phone.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        phone.setCallState(TelephonyManager.CALL_STATE_IDLE);
        assertEquals("32",commands());
        assertTrue(s.diagnostics().contains("미디어만 연결"));
    }
    @Test public void missingPackage(){
        launch(BluetoothProfile.HEADSET);
        assertEquals(Headset.State.LIBRE_MISSING,s.state);
        phone.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals("",commands());
        assertFalse(Libre.request(app,Aacp.ANC));
    }
    @Test public void disconnectedBeforeCommand(){
        install(app);launch(BluetoothProfile.HEADSET);
        connected=false;
        phone.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        phone.setCallState(TelephonyManager.CALL_STATE_IDLE);
        assertEquals("",commands());
    }
    @Test public void refuseUnrelatedCommands(){
        install(app);
        assertFalse(Libre.request(app,0));assertFalse(Libre.request(app,4));
        assertEquals("",commands());
    }
}
