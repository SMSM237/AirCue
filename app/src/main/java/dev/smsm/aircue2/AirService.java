// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import static dev.smsm.aircue2.Headset.State;

public final class AirService extends Service implements Headset.Events, Calls.Events, CallFlow.Port {
    private static final String CHANNEL="monitor";
    private static final int ID=145;
    private static final String OPEN_NOW="dev.smsm.aircue2.OPEN_NOW";
    private static final String PAUSE="dev.smsm.aircue2.PAUSE";
    // UI, callbacks and domain state all run in one process on the main looper.
    static AirService current;
    static Runnable listener;
    static String fault="";
    private final Handler main=new Handler(Looper.getMainLooper());
    final CallFlow flow=new CallFlow(this);
    private Prefs prefs;
    private NotificationManager notifications;
    private String id="",lastText="";
    private Headset headset;
    private Calls calls;
    private boolean started, usingRelay;
    private String lastPhone="아직 없음", lastRequest="없음", lastError="없음", lastReport="없음";
    private boolean sawCall, systemProof;
    private final CallTimers timers=new CallTimers();
    private String startState="없음",proofState="없음",endState="없음",errorPeriod="";
    private int recoveries, retryCount;
    private final Runnable recheck=this::probeAudio;
    private void probeAudio(){
        if(stopping || !flow.unsent() || headset==null || state==State.READY || state==State.RELAY
                || state==State.UNSUPPORTED || state==State.NO_BT || state==State.NOT_PAIRED)return;
        if(state!=State.CONNECTING)headset.checkNow();
        if(!stopping && flow.unsent() && retryCount++<5 && state!=State.READY && state!=State.RELAY){
            main.removeCallbacks(recheck);
            main.postDelayed(recheck,Math.min(5000,750L<<retryCount));
        }
    }
    private void scheduleProbe(){
        if(!stopping && flow.unsent() && retryCount<6 && !main.hasCallbacks(recheck)
                && state!=State.READY && state!=State.RELAY)main.postDelayed(recheck,700);
    }
    String dialer;
    long dialStarted;
    String proof="아직 없음";
    boolean awaitingClock(){
        return !stopping && !systemProof && flow.waitingForPeer() && !flow.ringing && dialStarted>0;
    }
    boolean awaitingSystem(){
        return !stopping && systemProof && flow.waitingForPeer() && !flow.ringing && dialStarted>0;
    }
    void clockPosted(Notification n,long posted){clockPosted(n,posted,null,false);}
    void clockPosted(Notification n,long posted,String pkg){clockPosted(n,posted,pkg,false);}
    void clockPosted(Notification n,long posted,String pkg,boolean refresh){
        if(!awaitingClock() || !PhoneClock.candidate(pkg,n) || posted<dialStarted)return;
        String match=timers.examine(this,pkg,n,posted,refresh);
        if(match==null){proof="전화 알림 수신 · 통화 시간 미확인";return;}
        confirm(match);
    }
    boolean canOpenNow(){
        return !stopping && flow.waitingForPeer() && !flow.ringing && !flow.busy()
                && ((state==State.READY && flow.mode==Aacp.ANC) || (state==State.RELAY && flow.relayReady));
    }
    void openNow(){
        if(canOpenNow()){confirm("통화 중 직접 전환");lastPhone="발신 · 직접 전환";}
    }
    void systemActive(long connectedAt){
        if(!awaitingSystem() || (connectedAt>0 && connectedAt<dialStarted-1500L))return;
        confirm("시스템 통화 연결");
    }
    private void confirm(String source){
        proofState=state.name();
        flow.peerAnswered(now());
        if(flow.connected()){
            PhoneClock.clear();
            lastPhone="발신 연결 감지";
            proof=source;
            if(flow.unsent() && state!=State.READY && state!=State.RELAY) {
                retryCount=0;main.removeCallbacks(recheck);probeAudio();
            }
            publish();
        }
    }
    String diagnostics() {
        String mode=usingRelay ? "LibrePods 연동 · 모드 확인 불가" : "직접 연결";
        return "AirCue · 0.4.0 / Android "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")"
            +"\n연결 방식  "+mode+"\n오디오  "+(headset==null?"확인 전":headset.audio)
            +"\n현재 상태  "+summary()+" ("+state+")"
            +"\n발신 전환  "+prefs.outgoingLabel()
            +"\n연결 감지 방식  "+(prefs.systemSource()?"시스템 통화 상태":"전화 앱 통화 시간")
            +"\n알림 접근  "+(PhoneClock.bound?"연결됨":PhoneClock.allowed(this)?"허용 · 연결 대기":"꺼짐")
            +"\n최근 발신 신호  "+proof
            +"\n통화 알림  "+timers.report()
            +"\n통화 중 제어 상태  시작 "+startState+" / 감지 "+proofState+" / 종료 "+endState
            +"\n통화 중 제어 연결 끊김  "+recoveries+"회"
            +"\n수신 전환  "+(prefs.answer()?"받을 때":"벨이 울릴 때")
            +"\n전화 감지  "+(calls==null?0:calls.registeredLines())+"개 회선 등록"
            +"\n마지막 통화  "+lastPhone+"\n최근 요청  "+lastRequest
            +"\n최근 모드 응답  "+(usingRelay?"확인 불가":lastReport)
            +"\n최근 연결 오류  "+lastError+errorPeriod+(flow.note.isEmpty()?"":"\n"+flow.note);
    }
    void resetDiagnostic(){lastRequest=lastReport=lastError=lastPhone=proof="없음";sawCall=false;
        startState=proofState=endState="없음";errorPeriod="";recoveries=0;timers.start(0,0);}
    boolean stopping;
    State state=State.WAITING;
    private final Runnable timer=()->{flow.tick(now());publish();};
    static long now(){return SystemClock.elapsedRealtime();}
    static void signal(){if(listener!=null) listener.run();}
    static void launch(Context c) {
        try { c.startForegroundService(new Intent(c,AirService.class)); }
        catch(RuntimeException ex) {
            fault="자동 전환을 시작하지 못했어요. 앱을 열고 권한을 확인해 주세요.";
            new Prefs(c).enabled(false);
            signal();
        }
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onCreate(){
        super.onCreate();
        prefs=new Prefs(this);
        notifications=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"자동 전환",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        channel.setSound(null,null);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null && OPEN_NOW.equals(intent.getAction())){
            if(!started){stopSelf();return START_NOT_STICKY;}
            if(dialStarted!=0 && dialStarted==intent.getLongExtra("session",0))openNow();
            return START_STICKY;
        }
        if(intent!=null && PAUSE.equals(intent.getAction())) {
            prefs.enabled(false);
            pause();
            return START_NOT_STICKY;
        }
        if(!prefs.ready() || !prefs.enabled()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if(stopping) return START_NOT_STICKY;
        if(!started){
            try {
                startForeground(ID,notification("에어팟 연결 확인 중"),ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            } catch(RuntimeException e) {
                fail("백그라운드 실행이 차단됐어요. 주변 기기 권한을 확인해 주세요.");
                return START_NOT_STICKY;
            }
            started=true;
            current=this;
            fault="";
            id=prefs.address();
            usingRelay=prefs.relay();
            configure();
            headset=new Headset(this,id,this);
            headset.start();
            if(!stopping) {
                calls=new Calls(this,this);
                calls.start();
            }
        } else if((!id.equals(prefs.address()) || usingRelay!=prefs.relay()) && !flow.busy() && !flow.inCall) {
            headset.stop();
            flow.lost();
            resetDiagnostic();
            id=prefs.address();
            usingRelay=prefs.relay();
            headset=new Headset(this,id,this);
            headset.start();
        }
        if(!stopping) configure();
        return stopping ? START_NOT_STICKY : START_STICKY;
    }
    void configure() {
        flow.onAnswer=prefs.answer();
        flow.outgoing=prefs.outgoing();
        flow.waitForPeer=prefs.waitForPeer();
        flow.restore=prefs.restore();
        publish();
    }
    void test() {
        if(stopping || (state!=State.READY && state!=State.RELAY)) return;
        if(flow.testing) flow.finish(true,now());
        else flow.test(now());
        publish();
    }
    void retry() {
        if(headset!=null && !stopping && !flow.busy()) headset.retry();
    }
    void pause() {
        stopping=true;
        prefs.enabled(false);
        if(calls!=null) {calls.stop();calls=null;}
        flow.finish(flow.restore,now());
        publish();
        if(flow.busy()) main.postDelayed(this::stopSelf,4800);
    }
    private void fail(String reason) {
        fault=reason;
        stopping=true;
        prefs.enabled(false);
        stopSelf();
        signal();
    }
    @Override public void phone(boolean ring,boolean hook) {
        if(stopping) return;
        boolean starting=!flow.inCall && (ring || hook);
        if(starting) {
            PhoneClock.clear();
            main.removeCallbacks(recheck);
            retryCount=recoveries=0;
            sawCall=true;
            dialStarted=ring?0:System.currentTimeMillis();
            timers.start(dialStarted,now());
            startState=state.name();endState="진행 중";proofState="없음";
            if(!lastError.equals("없음"))errorPeriod=" · 통화 전";
            if(ring)proof="수신 전화";
            systemProof=prefs.systemSource();
            dialer=ring || systemProof || !prefs.waitEnabled()?null:PhoneClock.dialer(this);
            if(!ring)proof=!prefs.waitEnabled()?"감지 안 함":systemProof?"시스템 연결 대기":
                    (PhoneClock.bound?"전화 앱 통화 시간 대기":"알림 접근 연결 안 됨");
            lastPhone=ring?"수신 중":"발신 감지";
            lastRequest="이번 통화에 요청 없음";
        } else if(flow.inCall && !ring && !hook && sawCall) {
            lastPhone=flow.incoming?"수신 종료":"발신 종료";
            if(flow.waitingForPeer())lastPhone+=" · 연결 미확인";
            endState=state.name();
            main.removeCallbacks(recheck);PhoneClock.clear();
            dialStarted=0;
            dialer=null;
        } else if(flow.inCall && hook && flow.incoming) lastPhone="수신 통화 중";
        if(starting && headset!=null && state!=State.READY && state!=State.RELAY
              && state!=State.CONNECTING && state!=State.UNSUPPORTED) headset.checkNow();
        if(stopping)return;
        flow.phone(ring,hook,now());
        if(awaitingSystem())ActiveCallService.checkCurrent();
        scheduleProbe();
        publish();
    }
    @Override public void noPhone(){fail("통화 상태를 읽을 수 없어요. 전화 권한과 SIM 상태를 확인해 주세요.");}
    @Override public void status(State next) {
        state=next;
        if(next==State.DENIED) {fail("주변 기기 권한을 확인해 주세요.");return;}
        if(next==State.RELAY){flow.readyToRelay(now());main.removeCallbacks(recheck);}
        else if(next!=State.READY) {
            if(flow.mode!=Aacp.UNKNOWN || flow.relayReady || flow.busy()){
                if(flow.inCall)recoveries++;
                if(next==State.NOT_PAIRED || next==State.NO_BT || next==State.LIBRE_MISSING)flow.lost();
                else flow.radioGap();
            }
            scheduleProbe();
        }
        if(next==State.FAILED || next==State.NO_DATA || next==State.NO_MODE || next==State.OPEN_FAILED ||
                next==State.UNSUPPORTED || next==State.LIBRE_MISSING) {
            lastError=summary()+" ("+next+")";
            errorPeriod=flow.inCall?" · 통화 중":sawCall?" · 통화 종료 후":" · 통화 전";
        }
        publish();
    }
    @Override public void mode(int value) {
        if(usingRelay)return;
        main.removeCallbacks(recheck);retryCount=0;
        state=State.READY;
        lastReport=Aacp.label(value);
        flow.report(value,now());
        publish();
    }
    @Override public void change(int target) {
        lastRequest=Aacp.label(target);
        headset.change(target);
    }
    @Override public boolean relay(int target){
        boolean sent=usingRelay && headset!=null && headset.relay(target);
        lastRequest=Aacp.label(target)+(sent?" · LibrePods 요청":" · 요청 실패");
        return sent;
    }
    @Override public void refresh() {headset.refresh();}
    String summary() {
        if(stopping) return "자동 전환을 끄는 중";
        if(flow.waitingForPeer() && (state==State.READY || state==State.RELAY))return "발신 중 · 연결 대기";
        switch(state) {
            case WAITING:return "에어팟 연결 대기 중";
            case NO_BT:return "블루투스 꺼짐";
            case NOT_PAIRED:return "기기 다시 선택 필요";
            case CONNECTING:return "소음 제어 연결 중";
            case FAILED:return "소음 제어 연결 끊김";
            case OPEN_FAILED:return "제어 채널 연결 실패";
            case NO_DATA:return "에어팟 응답 없음";
            case NO_MODE:return "소음 제어 모드 미확인";
            case LIBRE_MISSING:return "LibrePods 확인 필요";
            case RELAY:return flow.stage==CallFlow.Stage.RELAY ? "주변음 허용 요청" : "LibrePods 연동";
            case UNSUPPORTED:return "소음 제어 연결 불가";
            case DENIED:return "주변 기기 권한 필요";
            default:
                if(flow.stage==CallFlow.Stage.RESTORING) return "노이즈 캔슬링 복귀 중";
                if(flow.stage==CallFlow.Stage.OPENING) return "주변음 허용 전환 중";
                return Aacp.label(flow.mode);
        }
    }
    private void publish() {
        main.removeCallbacks(timer);
        if(stopping && !flow.busy()) {
            stopSelf();
            signal();
            return;
        }
        if(flow.due()!=0) {
            long delay=Math.max(1,flow.due()-now());
            if(flow.activeTest()) delay=(delay-1)%1000+1;
            main.postDelayed(timer,delay);
        }
        String message=summary();
        String notificationKey=message+(canOpenNow()?" #"+dialStarted:"");
        if(!notificationKey.equals(lastText) && started) {
            lastText=notificationKey;
            try {notifications.notify(ID,notification(message));}catch(SecurityException ignored){}
        }
        signal();
    }
    private Notification notification(String message) {
        int flags=PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),flags);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,AirService.class).setAction(PAUSE),flags);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.notification).setContentTitle("AirCue · 자동 전환")
                .setContentText(message).setContentIntent(open).setOnlyAlertOnce(true)
                .setOngoing(true).setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE);
        if(canOpenNow()){
            Intent request=new Intent(this,AirService.class).setAction(OPEN_NOW).putExtra("session",dialStarted);
            PendingIntent once=PendingIntent.getService(this,(int)(dialStarted & 0x7fffffffL),request,flags);
            builder.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"지금 주변음 허용",once).build());
        }
        return builder.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"자동 전환 끄기",stop).build())
                .build();
    }
    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if(calls!=null) calls.stop();
        if(headset!=null) headset.stop();
        if(current==this) {PhoneClock.clear();current=null;}
        if(started) stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
        signal();
    }
}
