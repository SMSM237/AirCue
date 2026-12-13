// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.Application;
import android.content.Intent;
import android.telephony.TelephonyManager;
import android.os.Looper;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.android.controller.ServiceController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class ServiceTest {
    Prefs prefs;
    Application app;
    AirService service;
    ServiceController<AirService> controller;
    ShadowTelephonyManager sim;

    @Before public void setUp() {
        app=RuntimeEnvironment.getApplication();
        ((ShadowApplication)Shadow.extract(app)).grantPermissions(
            "android.permission.READ_PHONE_STATE","android.permission.BLUETOOTH_CONNECT");
        prefs=new Prefs(app);
        prefs.device("02:00:00:00:00:11","AirPods Pro 2");
        prefs.enabled(true);
        controller=Robolectric.buildService(AirService.class).create();
        service=controller.get();
        sim=Shadow.extract(service.getSystemService(TelephonyManager.class));
    }
    void start() {
        service.onStartCommand(new Intent(app,AirService.class),0,1);
        assertSame(service,AirService.current);
        assertEquals("",AirService.fault);
        service.mode(Aacp.ANC);
    }
    @After public void tearDown() { controller.destroy(); AirService.fault=""; }
    @Test public void callsAndFeedback() {
        start();
        sim.setCallState(TelephonyManager.CALL_STATE_RINGING);
        assertEquals(CallFlow.Stage.OPENING,service.flow.stage);
        service.mode(Aacp.TRANSPARENT);
        sim.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals(CallFlow.Stage.OPEN,service.flow.stage);
        sim.setCallState(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(CallFlow.Stage.RESTORING,service.flow.stage);
        service.mode(Aacp.ANC);
        assertFalse(service.flow.busy());
    }
    @Test public void outgoingWithNoRingAndNormalHangup(){
        prefs.waitForPeer(false);start();
        assertTrue(prefs.outgoing());
        sim.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals(CallFlow.Stage.OPENING,service.flow.stage);
        assertTrue(service.diagnostics().contains("발신 감지"));
        service.mode(Aacp.TRANSPARENT);
        sim.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals(CallFlow.Stage.OPEN,service.flow.stage);
        sim.setCallState(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(CallFlow.Stage.RESTORING,service.flow.stage);
        service.mode(Aacp.ANC);
        assertFalse(service.flow.busy());
        String report=service.diagnostics();
        assertTrue(report.contains("발신 종료"));
        assertFalse(report.contains(prefs.address()));
        assertFalse(report.contains(prefs.name()));
    }
    @Test public void readyAtAnyPointBeforeEnd() {
        prefs.waitForPeer(false);start();
        service.status(Headset.State.WAITING);
        sim.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertFalse(service.flow.busy());
        service.mode(Aacp.ANC);
        assertEquals(CallFlow.Stage.OPENING,service.flow.stage);
    }
    @Test public void noOutgoingWhenDisabledAndNoSwitchAfterEnd(){
        prefs.outgoing(false);
        start();
        sim.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        assertFalse(service.flow.busy());
        sim.setCallState(TelephonyManager.CALL_STATE_IDLE);
        service.status(Headset.State.WAITING);
        sim.setCallState(TelephonyManager.CALL_STATE_RINGING);
        sim.setCallState(TelephonyManager.CALL_STATE_IDLE);
        service.mode(Aacp.ANC);
        assertFalse(service.flow.busy());
    }
    @Test public void testRestoresFiveSecondsAfterDeviceConfirmation() {
        start();
        service.test();
        assertTrue(service.flow.testing);
        service.mode(Aacp.TRANSPARENT);
        ShadowLooper looper=Shadow.extract(Looper.getMainLooper());
        looper.idleFor(java.time.Duration.ofMillis(4999));
        assertEquals(CallFlow.Stage.OPEN,service.flow.stage);
        looper.idleFor(java.time.Duration.ofMillis(1));
        assertEquals(CallFlow.Stage.RESTORING,service.flow.stage);
        service.mode(Aacp.ANC);
        assertFalse(service.flow.testing);
    }
    @Test public void pausedStopsFutureReactions(){
        start();
        service.pause();
        assertFalse(prefs.enabled());
        sim.setCallState(TelephonyManager.CALL_STATE_RINGING);
        assertFalse(service.flow.busy());
    }
    @Test public void doNotStartWithoutPhonePermission(){
        ((ShadowApplication)Shadow.extract(app)).denyPermissions("android.permission.READ_PHONE_STATE");
        assertEquals(android.app.Service.START_NOT_STICKY,service.onStartCommand(null,0,1));
        assertNull(AirService.current);
    }
}
