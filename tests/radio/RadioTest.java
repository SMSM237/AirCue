// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
// Use with build-apk.sh emulator classes and the normal APK resource table.
package dev.smsm.aircue2;

import static org.junit.Assert.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.shadow.api.Shadow;
import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.telephony.TelephonyManager;
import java.time.Duration;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37,application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class RadioTest {
    private ServiceController<AirService> owner;
    private AirService app;
    private ShadowTelephonyManager tel;
    private ShadowLooper main;
    @Before public void prepare(){
        Application context=RuntimeEnvironment.getApplication();
        ((ShadowApplication)Shadow.extract(context)).grantPermissions(
            "android.permission.READ_PHONE_STATE","android.permission.BLUETOOTH_CONNECT");
        Prefs p=new Prefs(context);
        p.device("02:00:00:00:00:11","AirPods Pro 2");p.enabled(true);
        owner=Robolectric.buildService(AirService.class).create();
        app=owner.get();
        tel=Shadow.extract(app.getSystemService(TelephonyManager.class));
        main=Shadow.extract(Looper.getMainLooper());
        app.onStartCommand(new Intent(context,AirService.class),0,1);
        advance(200);
        assertEquals(Aacp.ANC,app.flow.mode);
    }
    private void advance(int ms){main.idleFor(Duration.ofMillis(ms));}
    private void call(int state){tel.setCallState(state);advance(200);}
    @After public void cleanup(){owner.destroy();}
    @Test public void noAnswerNoChange(){
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        advance(60000);
        assertEquals(Aacp.ANC,app.flow.mode);
        assertTrue(app.flow.waitingForPeer());
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
        assertFalse(app.flow.busy());
    }
    @Test public void clockChangesOnlyOnAnswer(){
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        advance(12000);
        assertEquals(Aacp.ANC,app.flow.mode);
        android.app.Notification n=new android.app.Notification();
        n.category=android.app.Notification.CATEGORY_CALL;
        n.flags=android.app.Notification.FLAG_ONGOING_EVENT;
        n.when=System.currentTimeMillis();
        app.clockPosted(n,n.when);
        advance(1000);assertEquals(Aacp.ANC,app.flow.mode);
        n.when=System.currentTimeMillis();
        n.extras.putBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER,true);
        app.clockPosted(n,n.when);
        advance(200);assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
    }
    @SuppressWarnings("deprecation")
    private void samsungNotification(boolean connected){
        String source="com.samsung.android.incallui";
        android.content.res.Resources res=android.content.res.Resources.getSystem();
        int layout=res.getIdentifier("notification_template_part_chronometer","layout","android");
        int clock=res.getIdentifier("chronometer","id","android");
        // Framework resources have the test application's package in Robolectric.
        android.widget.RemoteViews rv=new android.widget.RemoteViews("android",layout){
            @Override public String getPackage(){return "android";}
        };
        rv.setViewVisibility(clock,connected?android.view.View.VISIBLE:android.view.View.GONE);
        rv.setChronometer(clock,android.os.SystemClock.elapsedRealtime(),null,true);
        android.app.Notification n=new android.app.Notification();
        n.category=android.app.Notification.CATEGORY_CALL;
        n.flags=android.app.Notification.FLAG_ONGOING_EVENT;
        n.when=0;
        n.contentView=rv;
        new PhoneClock().onNotificationPosted(new android.service.notification.StatusBarNotification(
            source,source,13,null,10000,0,0,n,android.os.Process.myUserHandle(),System.currentTimeMillis()));
    }
    @Test public void samsungVisibleClockSwitchAndRestore(){
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        samsungNotification(false);
        advance(15500);
        assertTrue(app.flow.waitingForPeer());
        assertEquals(Aacp.ANC,app.flow.mode);
        samsungNotification(true);advance(200);
        assertEquals(app.diagnostics(),Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
        assertFalse(app.flow.busy());
        app.status(Headset.State.FAILED);app.status(Headset.State.WAITING);
        assertTrue(app.diagnostics().contains("통화 종료 후"));
    }
    @Test public void noAnswerNoSwitchAfterHiddenClock(){
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        samsungNotification(false);advance(40000);
        call(TelephonyManager.CALL_STATE_IDLE);
        samsungNotification(true);advance(1000);
        assertTrue(app.diagnostics().contains("이번 통화에 요청 없음"));
        assertFalse(app.flow.busy());
        assertEquals(Aacp.ANC,app.flow.mode);
    }
    @Test public void restoreAfterManualAssist(){
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        app.openNow();advance(200);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
        assertFalse(app.flow.busy());
    }
    @Test public void systemChangesOnlyOnAnswer(){
        new Prefs(app).systemSource(true);app.configure();
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        advance(25000);assertEquals(Aacp.ANC,app.flow.mode);
        app.systemActive(System.currentTimeMillis());
        advance(200);assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);assertFalse(app.flow.busy());
    }
    @Test public void outgoingAndHangUp(){
        new Prefs(app).waitForPeer(false);app.configure();
        assertTrue(new Prefs(app).outgoing());
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        advance(30000);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
        assertFalse(app.flow.busy());
    }
    @Test public void cancelBeforeAnswer(){
        new Prefs(app).waitForPeer(false);app.configure();
        tel.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);
        advance(20);
        tel.setCallState(TelephonyManager.CALL_STATE_IDLE);
        advance(500);
        assertEquals(Aacp.ANC,app.flow.mode);assertFalse(app.flow.busy());
    }
    @Test public void outgoingDisabled(){
        new Prefs(app).outgoing(false);app.configure();
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals(Aacp.ANC,app.flow.mode);
        assertFalse(app.flow.busy());
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
    }
    @Test public void answered(){
        call(TelephonyManager.CALL_STATE_RINGING);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        advance(30000);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);assertFalse(app.flow.busy());
    }
    @Test public void rejected(){
        call(TelephonyManager.CALL_STATE_RINGING);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
    }
    @Test public void waitingForAnswer(){
        new Prefs(app).answer(true);app.configure();
        call(TelephonyManager.CALL_STATE_RINGING);
        assertEquals(Aacp.ANC,app.flow.mode);
        call(TelephonyManager.CALL_STATE_OFFHOOK);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        call(TelephonyManager.CALL_STATE_IDLE);
        assertEquals(Aacp.ANC,app.flow.mode);
    }
    @Test public void fiveSecondCheck(){
        app.test();advance(180);
        assertEquals(Aacp.TRANSPARENT,app.flow.mode);
        advance(4999);assertEquals(CallFlow.Stage.OPEN,app.flow.stage);
        advance(181);assertEquals(Aacp.ANC,app.flow.mode);assertFalse(app.flow.testing);
    }
}
