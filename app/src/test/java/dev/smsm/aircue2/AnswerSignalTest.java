// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.Application;
import android.app.Notification;
import android.content.Intent;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import android.telecom.Call;
import android.telephony.TelephonyManager;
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
public class AnswerSignalTest {
    Application app;
    Prefs prefs;
    ServiceController<AirService> owner;
    AirService service;
    PhoneClock reader;
    ShadowTelephonyManager sim;
    private static final String SAMSUNG="com.samsung.android.incallui";
    @Before public void setup(){
        app=RuntimeEnvironment.getApplication();
        ((ShadowApplication)Shadow.extract(app)).grantPermissions(
             "android.permission.READ_PHONE_STATE","android.permission.BLUETOOTH_CONNECT");
        prefs=new Prefs(app);
        prefs.device("02:00:00:00:00:77","AirPods Test");
        prefs.enabled(true);
        owner=Robolectric.buildService(AirService.class).create();service=owner.get();
        sim=Shadow.extract(service.getSystemService(TelephonyManager.class));
        service.onStartCommand(new Intent(app,AirService.class),0,1);
        service.mode(Aacp.ANC);
        reader=new PhoneClock();
    }
    @After public void stop(){owner.destroy();}
    void dial(){sim.setCallState(TelephonyManager.CALL_STATE_OFFHOOK);}
    void idle(){sim.setCallState(TelephonyManager.CALL_STATE_IDLE);}
    Notification entry(boolean clock){
        Notification n=new Notification();
        n.when=System.currentTimeMillis();
        n.flags=Notification.FLAG_ONGOING_EVENT;
        n.category=Notification.CATEGORY_CALL;
        n.extras.putBoolean(Notification.EXTRA_SHOW_CHRONOMETER,clock);
        n.extras.putString(Notification.EXTRA_TEXT,"private demo text");
        return n;
    }
    void send(String pkg,Notification n){
        reader.onNotificationPosted(new StatusBarNotification(pkg,pkg,1,null,10000,0,0,n,
                Process.myUserHandle(),System.currentTimeMillis()));
    }
    @Test public void defaultAfterUpgrade(){
        assertTrue(prefs.waitEnabled());
        dial();assertTrue(service.flow.waitingForPeer());
        send(SAMSUNG,entry(false));
        assertEquals(CallFlow.Stage.IDLE,service.flow.stage);
        send(SAMSUNG,entry(true));
        assertEquals(CallFlow.Stage.OPENING,service.flow.stage);
        assertFalse(service.diagnostics().contains("private demo text"));
        service.mode(Aacp.TRANSPARENT);
        send(SAMSUNG,entry(true));assertEquals(CallFlow.Stage.OPEN,service.flow.stage);
        idle();assertEquals(CallFlow.Stage.RESTORING,service.flow.stage);
        service.mode(Aacp.ANC);assertFalse(service.flow.busy());
    }
    @Test public void noTimerAfterHangup(){
        dial();idle();send(SAMSUNG,entry(true));
        assertFalse(service.flow.busy());
        assertTrue(service.diagnostics().contains("연결 미확인"));
    }
    @Test public void timeWithoutCallOrWrongApp(){
        dial();
        send("org.example.other",entry(true));
        Notification timer=entry(true);timer.category=Notification.CATEGORY_ALARM;send(SAMSUNG,timer);
        assertTrue(service.flow.waitingForPeer());assertFalse(service.flow.busy());
    }
    @Test public void missedCallsAndCountdown(){
        dial();
        Notification n=entry(true);n.flags=0;send(SAMSUNG,n);
        n=entry(true);n.extras.putBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN,true);send(SAMSUNG,n);
        n=entry(true);n.extras.putInt(Notification.EXTRA_CALL_TYPE,Notification.CallStyle.CALL_TYPE_INCOMING);send(SAMSUNG,n);
        assertTrue(service.flow.waitingForPeer());
    }
    @Test public void freshOngoingStyle(){
        dial();
        Notification n=entry(false);
        n.flags=0;n.category=null;
        n.extras.putInt(Notification.EXTRA_CALL_TYPE,Notification.CallStyle.CALL_TYPE_ONGOING);
        send(SAMSUNG,n);assertFalse(service.flow.busy());
        n.extras.putBoolean(Notification.EXTRA_SHOW_CHRONOMETER,true);
        send(SAMSUNG,n);assertTrue(service.flow.busy());
    }
    @Test public void staleFutureAndPrecall(){
        Notification n=entry(true);send(SAMSUNG,n);
        dial();
        n.when=service.dialStarted-30000;send(SAMSUNG,n);
        n.when=System.currentTimeMillis()+60000;send(SAMSUNG,n);
        n.when=0;send(SAMSUNG,n);
        service.clockPosted(entry(true),service.dialStarted-20);
        assertTrue(service.flow.waitingForPeer());
    }
    @Test public void systemActiveAndOnlySelectedMethod(){
        prefs.systemSource(true);service.configure();dial();
        send(SAMSUNG,entry(true));assertTrue(service.flow.waitingForPeer());
        service.systemActive(service.dialStarted-20000);assertTrue(service.flow.waitingForPeer());
        service.systemActive(service.dialStarted+10);
        assertEquals(CallFlow.Stage.OPENING,service.flow.stage);
        assertTrue(service.diagnostics().contains("시스템 통화 연결"));
    }
    @Test public void acceptedSystemStates(){
        int outgoing=Call.Details.DIRECTION_OUTGOING;
        for(int state:new int[]{Call.STATE_DIALING,Call.STATE_CONNECTING,Call.STATE_HOLDING,Call.STATE_DISCONNECTED})
            assertFalse(ActiveCallService.eligible(outgoing,state,false,false));
        assertFalse(ActiveCallService.eligible(Call.Details.DIRECTION_INCOMING,Call.STATE_ACTIVE,false,false));
        assertFalse(ActiveCallService.eligible(outgoing,Call.STATE_ACTIVE,true,false));
        assertFalse(ActiveCallService.eligible(outgoing,Call.STATE_ACTIVE,false,true));
        assertTrue(ActiveCallService.eligible(outgoing,Call.STATE_ACTIVE,false,false));
    }
    @Test public void incomingUnchanged(){
        prefs.answer(true);service.configure();
        sim.setCallState(TelephonyManager.CALL_STATE_RINGING);
        send(SAMSUNG,entry(true));assertFalse(service.flow.busy());
        dial();assertTrue(service.flow.busy());
    }
    private android.widget.RemoteViews remote(long base,boolean visible,boolean backwards){
        android.content.res.Resources r=android.content.res.Resources.getSystem();
        int layout=r.getIdentifier("notification_template_part_chronometer","layout","android");
        int id=r.getIdentifier("chronometer","id","android");
        assertTrue("Android timer layout",layout!=0 && id!=0);
        android.widget.RemoteViews view=new android.widget.RemoteViews("android",layout){
            // Robolectric tags framework layouts with the harness package. Only
            // restore package metadata. Real layout inflation and timers run below.
            @Override public String getPackage(){return "android";}
        };
        view.setViewVisibility(id,visible?android.view.View.VISIBLE:android.view.View.GONE);
        if(base>=0)view.setChronometer(id,base,null,true);
        if(backwards)view.setChronometerCountDown(id,true);
        return view;
    }
    private void elapsed(long ms){
        ((org.robolectric.shadows.ShadowLooper)Shadow.extract(android.os.Looper.getMainLooper()))
                .idleFor(java.time.Duration.ofMillis(ms));
    }
    @Test public void samsungCustomAnswerAfterHiddenDialingClock(){
        dial();
        Notification outgoing=entry(false);
        outgoing.when=0;
        outgoing.contentView=remote(android.os.SystemClock.elapsedRealtime(),false,false);
        send(SAMSUNG,outgoing);
        assertTrue(service.diagnostics(),service.flow.waitingForPeer());
        elapsed(12000);
        assertFalse(service.flow.busy());
        Notification answered=entry(false);answered.when=0;
        answered.contentView=remote(android.os.SystemClock.elapsedRealtime(),true,false);
        send(SAMSUNG,answered);
        assertEquals(service.diagnostics(),CallFlow.Stage.OPENING,service.flow.stage);
        assertTrue(service.diagnostics().contains("기본 시간 확인"));
        service.mode(Aacp.TRANSPARENT);idle();
        assertEquals(CallFlow.Stage.RESTORING,service.flow.stage);
        service.mode(Aacp.ANC);
        service.status(Headset.State.FAILED);service.status(Headset.State.WAITING);
        String data=service.diagnostics();
        assertTrue(data,data.contains("통화 종료 후"));
        assertTrue(data,data.contains("시작 READY / 감지 READY / 종료 READY"));
        assertFalse(data.contains("private demo text"));
    }
    @Test public void nowBarWithoutStandardTimer(){
        dial();elapsed(5100);
        Notification n=entry(false);n.when=0;n.flags=0;
        n.extras.putParcelable(CallTimers.NOW_CLOCK,remote(android.os.SystemClock.elapsedRealtime()-200,true,false));
        send(SAMSUNG,n);
        assertEquals(service.diagnostics(),CallFlow.Stage.OPENING,service.flow.stage);
        assertTrue(service.diagnostics().contains("나우 바 시간 확인"));
    }
    @Test public void popupWithStaleCollapsedTimer(){
        elapsed(30000);dial();elapsed(1800);
        Notification n=entry(false);n.when=0;
        n.contentView=remote(android.os.SystemClock.elapsedRealtime()-15000,true,false);
        n.bigContentView=remote(android.os.SystemClock.elapsedRealtime(),true,true);
        n.headsUpContentView=remote(android.os.SystemClock.elapsedRealtime(),true,false);
        send(SAMSUNG,n);
        assertTrue(service.diagnostics(),service.flow.connected());
        assertTrue(service.diagnostics().contains("팝업 시간 확인"));
    }
    @Test public void noActivationForHiddenDefaultExpiredAndBackwardTime(){
        elapsed(10000);dial();elapsed(2000);
        Notification n=entry(false);
        n.contentView=remote(-1,true,false);
        n.bigContentView=remote(android.os.SystemClock.elapsedRealtime()-8000,true,false);
        n.headsUpContentView=remote(android.os.SystemClock.elapsedRealtime(),true,true);
        n.extras.putParcelable(CallTimers.NOW_CLOCK,remote(android.os.SystemClock.elapsedRealtime(),false,false));
        send(SAMSUNG,n);
        assertTrue(service.diagnostics(),service.flow.waitingForPeer());
        assertFalse(service.flow.busy());idle();assertFalse(service.flow.busy());
    }
    @Test public void headsetReadyAfterRemoteTimer(){
        dial();service.status(Headset.State.FAILED);
        Notification n=entry(false);n.when=0;
        n.bigContentView=remote(android.os.SystemClock.elapsedRealtime(),true,false);
        send(SAMSUNG,n);
        assertTrue(service.diagnostics(),service.flow.connected());assertFalse(service.flow.busy());
        service.mode(Aacp.ANC);
        assertEquals(CallFlow.Stage.OPENING,service.flow.stage);
        assertTrue(service.diagnostics().contains("펼침 시간 확인"));
    }
    @Test public void manualBackupOnlyForOngoingDialAndOnce(){
        assertFalse(service.canOpenNow());
        dial();assertTrue(service.canOpenNow());service.openNow();service.openNow();
        assertEquals(CallFlow.Stage.OPENING,service.flow.stage);
        assertFalse(service.canOpenNow());service.mode(Aacp.TRANSPARENT);idle();
        assertEquals(CallFlow.Stage.RESTORING,service.flow.stage);
        service.mode(Aacp.ANC);service.openNow();assertFalse(service.flow.busy());
        assertTrue(service.diagnostics().contains("직접 전환"));
    }
    @Test public void durationRequiresProgress(){
        assertEquals(9,CallTimers.seconds("00:09"));
        assertEquals(3650,CallTimers.seconds("01:00:50"));
        assertEquals(-1,CallTimers.seconds("010 7766 9988"));
        assertEquals(-1,CallTimers.seconds("통화 연결 중"));
        assertEquals(-1,CallTimers.seconds("00:67"));
        assertEquals(-1,CallTimers.seconds("12:42 PM"));
        CallTimers timer=new CallTimers();timer.start(1717171700000L,10000L);
        assertFalse(timer.increment(21,12000));assertFalse(timer.increment(0,13000));
        assertFalse(timer.increment(0,13100));assertTrue(timer.increment(1,14000));
    }
}
