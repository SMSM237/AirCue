// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import static dev.smsm.aircue2.Aacp.*;

/** Main-thread policy. Only an actual headset report can set the observed mode.
 * The opt-in LibrePods broadcast has no state feedback and never sets mode. */
final class CallFlow {
    interface Port {
        void change(int target);
        void refresh();
        boolean relay(int target);
    }
    enum Stage { IDLE, OPENING, OPEN, RELAY, RESTORING }
    private final Port port;
    Stage stage=Stage.IDLE;
    int mode=UNKNOWN;
    boolean inCall, ringing, incoming, testing, relayReady;
    boolean onAnswer, outgoing=true, restore=true, waitForPeer=true;
    private boolean needAnswer, connected;
    private boolean considered, endRequested, requestedRestore, testRestore, queried;
    private long deadline;
    String note="";

    CallFlow(Port port) { this.port=port; }
    boolean waitingForAnswer(){return inCall && incoming && onAnswer && ringing && !considered;}
    boolean waitingForPeer(){return inCall && !incoming && needAnswer && !connected && !considered;}
    boolean connected(){return connected;}
    void peerAnswered(long now) {
        if(!waitingForPeer() || ringing)return;
        connected=true;
        maybeOpen(now);
    }
    boolean activeTest(){return testing && (stage==Stage.OPEN || stage==Stage.RELAY);}

    void phone(boolean ringingNow, boolean offHookNow, long now) {
        boolean wasInCall=inCall, wasRinging=ringing;
        inCall=ringingNow || offHookNow;
        ringing=ringingNow;
        if (inCall && !wasInCall) {
            // A line that enters OFFHOOK without a preceding RINGING is normally dialing.
            // Latch the first event. Answering or a waiting call must not start a second session.
            incoming=ringingNow;
            considered=!incoming && !outgoing;
            connected=false;
            // Freeze the policy for this call even if the service reconfigures.
            needAnswer=!incoming && outgoing && waitForPeer;
            if(considered) {
                if(testing) finish(true,now);
                else note="발신 전화는 자동 전환이 꺼져 있어요.";
            } else if(testing && needAnswer) {
                // A manual test must not keep ANC disabled for the duration of dialing.
                finish(true,now);
            } else if(testing && stage!=Stage.RESTORING) {
                testing=false;
                considered=true;
                endRequested=false;
                if(stage==Stage.OPEN || stage==Stage.RELAY) deadline=0;
                note="통화가 시작되어 테스트 타이머를 멈췄어요.";
            } else note="";
        } else if (!inCall && wasInCall) {
            if(!considered && !busy()) note=needAnswer && !connected ?
                    "연결 신호가 없어 모드를 유지했어요." : onAnswer && incoming && wasRinging ?
                    "받기 전에 종료되어 모드를 유지했어요." : "통화 중 소음 제어가 준비되지 않았어요.";
            incoming=false;
            connected=needAnswer=false;
            considered=false;
            if(!testing) finish(restore,now);
        }
        maybeOpen(now);
    }

    private void maybeOpen(long now) {
        if(!inCall || considered || waitingForAnswer() || waitingForPeer() || stage!=Stage.IDLE) return;
        if(!relayReady && mode==UNKNOWN) return;
        considered=true;
        if(relayReady || mode==ANC) open(false,now);
        else note="노이즈 캔슬링이 아니어서 현재 모드를 유지했어요.";
    }

    boolean test(long now) {
        if(inCall || stage!=Stage.IDLE || (!relayReady && mode!=ANC)) return false;
        open(true,now);
        return true;
    }

    void readyToRelay(long now) {
        mode=UNKNOWN;
        relayReady=true;
        maybeOpen(now);
    }

    private void open(boolean isTest,long now) {
        testing=isTest;
        testRestore=false;
        endRequested=false;
        requestedRestore=false;
        note="";
        if(relayReady) {
            if(!port.relay(TRANSPARENT)) {
                reset("LibrePods 요청 실패 · 연결과 앱 실행 상태를 확인하세요.");
                return;
            }
            stage=Stage.RELAY;
            deadline=isTest?now+5000:0;
            note="주변음 허용을 요청했어요. 실제 모드는 LibrePods에서 확인하세요.";
        } else request(TRANSPARENT,now);
    }

    private void request(int target,long now) {
        stage=target==TRANSPARENT ? Stage.OPENING : Stage.RESTORING;
        deadline=now+1600;
        queried=false;
        port.change(target);
    }

    void report(int value,long now) {
        if(relayReady || value<OFF || value>ADAPTIVE) return;
        mode=value;
        if(stage==Stage.OPENING && value==TRANSPARENT) {
            stage=Stage.OPEN;
            deadline=testing ? now+5000 : 0;
            if(endRequested) finish(requestedRestore,now);
        } else if(stage==Stage.RESTORING && value==ANC) {
            reset(testRestore ? "테스트 완료 · 노이즈 캔슬링으로 돌아왔어요." : "노이즈 캔슬링으로 돌아왔어요.");
        } else if ((stage==Stage.OPEN && value!=TRANSPARENT) ||
                   (stage==Stage.OPENING && value!=ANC && value!=TRANSPARENT) ||
                   (stage==Stage.RESTORING && value!=TRANSPARENT && value!=ANC)) {
            reset("직접 변경한 모드를 유지해요.");
        }
        maybeOpen(now);
    }

    void finish(boolean shouldRestore,long now) {
        if(stage==Stage.OPENING) {
            endRequested=true;
            requestedRestore=shouldRestore || testing;
        } else if(stage==Stage.OPEN) {
            if((shouldRestore || testing) && mode==TRANSPARENT) {
                testRestore=testing;
                request(ANC,now);
            } else reset("주변음 허용을 유지했어요.");
        } else if(stage==Stage.RELAY) {
            if(!shouldRestore && !testing) reset("노이즈 캔슬링 복귀 요청을 생략했어요.");
            else reset(relayReady && port.relay(ANC) ?
                    "노캔 복귀를 요청했어요. 실제 모드는 LibrePods에서 확인하세요." :
                    "복귀 요청 실패 · 에어팟 모드를 확인해 주세요.");
        }
    }

    void tick(long now) {
        if(deadline==0 || now<deadline) return;
        if(activeTest()) finish(true,now);
        else if(stage==Stage.OPENING || stage==Stage.RESTORING) {
            if(!queried) {
                queried=true;
                deadline=now+2100;
                port.refresh();
            } else {
                boolean closing=stage==Stage.RESTORING;
                mode=UNKNOWN;
                reset(closing ? "복귀 응답이 없어요. 에어팟 모드를 확인해 주세요." :
                        "전환 응답이 없어요. 에어팟 모드를 확인해 주세요.");
                port.refresh();
            }
        }
    }

    long due() { return deadline; }
    boolean busy() { return stage!=Stage.IDLE; }
    int seconds(long now) { return (int)Math.max(0,(deadline-now+999)/1000); }

    // Keep an unanswered call and its proof alive across a transient Bluetooth
    // route change, but never replay a request or restoration that was sent.
    boolean unsent(){return inCall && !considered && stage==Stage.IDLE;}
    void radioGap(){
        if(!unsent()){lost();return;}
        mode=UNKNOWN;
        relayReady=false;
    }
    void lost() {
        mode=UNKNOWN;
        relayReady=false;
        if(inCall) considered=true;
        reset(busy() ? "연결이 끊겨 복귀 여부를 확인할 수 없어요." : "");
    }

    private void reset(String reason) {
        stage=Stage.IDLE;
        testing=testRestore=endRequested=requestedRestore=queried=false;
        deadline=0;
        note=reason;
    }
}
