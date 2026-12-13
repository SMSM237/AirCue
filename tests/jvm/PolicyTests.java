// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import java.util.*;
import static dev.smsm.aircue2.Aacp.*;

public final class PolicyTests {
    int count;
    String writes;
    boolean canRelay=true;
    CallFlow f;
    final CallFlow.Port port=new CallFlow.Port() {
        public void change(int target){writes+=target;}
        public boolean relay(int target){if(canRelay)writes+="r"+target;return canRelay;}
        public void refresh(){writes+="?";}
    };
    void check(String title,boolean ok){
        if(!ok) throw new AssertionError(title+" commands="+writes+" state="+f.stage);
        System.out.println("PASS  "+title);
        count++;
    }
    void start(int mode){writes="";f=new CallFlow(port);f.waitForPeer=false;f.report(mode,0);}
    void ring(){f.phone(true,false,100);}
    void answer(){f.phone(false,true,200);}
    void end(){f.phone(false,false,300);}
    void open(){f.report(TRANSPARENT,150);}
    void waitMode(int mode){start(mode);f.waitForPeer=true;}
    void connected(){f.peerAnswered(230);}
    void run(){
        {
            f=new CallFlow(port);writes="";f.report(ANC,0);answer();
            check("Default outgoing call keeps ANC while dialing",writes.isEmpty() && f.waitingForPeer());
        }
        f.tick(120000);f.report(ANC,120500);answer();
        check("No blind timeout or repeated OFFHOOK opens ANC",writes.isEmpty());
        end();connected();check("Canceled call ignores delayed connection",writes.isEmpty()&&!f.busy());
        waitMode(ANC);answer();connected();connected();open();end();end();
        check("Only one switch and one restore after confirmation",writes.equals("32"));
        waitMode(ANC);connected();answer();end();
        check("Signal from outside a call cannot arm the next call",writes.isEmpty());
        waitMode(ANC);answer();connected();end();f.report(TRANSPARENT,360);
        check("Peer hangs up before mode acknowledgement",writes.equals("32"));
        waitMode(ANC);answer();f.report(ADAPTIVE,210);connected();end();
        check("User switched during dialing",writes.isEmpty());
        waitMode(ANC);answer();connected();open();f.report(OFF,260);end();
        check("Manual change after answer is not overwritten",writes.equals("3"));
        waitMode(UNKNOWN);answer();connected();f.report(ANC,235);open();end();
        check("Mode report after confirmed answer",writes.equals("32"));
        waitMode(UNKNOWN);answer();f.report(ANC,235);end();
        check("Mode report during dialing is not an answer",writes.isEmpty());
        waitMode(ANC);answer();f.lost();f.report(ANC,215);connected();end();
        check("Disconnected headset cannot re-open on a stale signal",writes.isEmpty());
        waitMode(ANC);answer();f.radioGap();connected();
        check("A short gap before pickup can retain the connection signal",writes.isEmpty()&&f.connected());
        f.report(ANC,260);f.report(TRANSPARENT,270);end();
        check("Reconfirm ANC after a gap before requesting transparent mode",writes.equals("32"));
        waitMode(ANC);answer();f.radioGap();f.report(ANC,215);
        check("Bluetooth returning alone does not activate",writes.isEmpty()&&f.waitingForPeer());
        connected();open();end();check("Reconnected before answer",writes.equals("32"));
        waitMode(ANC);answer();f.radioGap();connected();end();f.report(ANC,350);
        check("No change when call ends before reconnection",writes.isEmpty());
        waitMode(ANC);answer();f.radioGap();connected();f.report(ADAPTIVE,250);end();
        check("Honor the newly reported ADAPTIVE mode",writes.isEmpty());
        waitMode(ANC);answer();connected();f.radioGap();f.report(ANC,255);connected();end();
        check("No replay after original write while waiting for feedback",writes.equals("3"));
        waitMode(ANC);answer();connected();open();f.radioGap();f.report(TRANSPARENT,245);end();
        check("Do not restore after losing control of an active call",writes.equals("3"));
        waitMode(ANC);f.onAnswer=true;ring();f.radioGap();answer();f.report(ANC,222);open();end();
        check("Incoming answer-only still works after route changes",writes.equals("32"));
        waitMode(UNKNOWN);f.readyToRelay(10);answer();f.radioGap();connected();f.readyToRelay(250);end();
        check("Relay survives gap without duplicate openings",writes.equals("r3r2"));
        waitMode(ANC);f.outgoing=false;answer();connected();end();
        check("Disabled outgoing ignores peer confirmation",writes.isEmpty());
        waitMode(ANC);ring();open();answer();end();
        check("Default incoming still reacts to ringing",writes.equals("32"));
        waitMode(ANC);f.onAnswer=true;ring();connected();
        check("Peer signal does not open incoming call",writes.isEmpty());
        answer();open();end();
        check("Incoming answer toggle works independently",writes.equals("32"));
        waitMode(ANC);f.onAnswer=true;ring();end();
        check("Missed incoming answer-only call stays untouched",writes.isEmpty());
        waitMode(UNKNOWN);f.readyToRelay(1);answer();f.tick(30000);
        check("Relay never changes before connection",writes.isEmpty());
        connected();connected();end();check("Relay confirmed sequence",writes.equals("r3r2"));
        answer();end();check("Prior confirmation is reset on the next call",writes.equals("r3r2"));
        waitMode(ANC);f.test(1);open();answer();
        check("Test timer ends when outgoing dialing starts",writes.equals("32"));
        f.report(ANC,225);connected();f.report(TRANSPARENT,230);end();
        check("A real call can open again after test restoration",writes.equals("3232"));
        waitMode(ANC);answer();f.waitForPeer=false;answer();end();
        check("Reconfiguration cannot force an in-progress dial to open",writes.isEmpty());
        waitMode(ANC);answer();f.phone(true,true,220);connected();answer();end();
        check("A separate ringing call is not confirmation",writes.isEmpty());
        waitMode(ANC);f.restore=false;answer();connected();open();end();
        check("Restoration disabled on confirmed outgoing",writes.equals("3")&&!f.busy());
        start(ANC);ring();ring();open();answer();answer();end();end();
        check("One open, one restore for an answered incoming call",writes.equals("32"));
        check("Never claim restoration before the device confirms",f.mode==TRANSPARENT && f.busy());
        f.report(ANC,370);
        check("Restoration confirmed",!f.busy() && f.mode==ANC);
        start(ANC);ring();open();end();
        check("Rejected / missed call",writes.equals("32"));
        start(ANC);ring();end();f.report(TRANSPARENT,410);
        check("Short ring, late confirmation",writes.equals("32"));
        start(ANC);answer();open();answer();end();end();
        check("Dialing starts one switch and an end starts one restore",writes.equals("32"));
        start(ANC);f.outgoing=false;answer();end();
        check("Optional incoming-only mode",writes.isEmpty());
        ring();open();answer();end();
        check("Incoming-only still handles received calls",writes.equals("32"));
        start(ANC);f.onAnswer=true;answer();open();end();
        check("Incoming timing setting never delays outgoing",writes.equals("32"));
        start(ANC);answer();end();open();
        check("Hanging up before mode confirmation",writes.equals("32"));
        start(ANC);answer();open();f.report(ADAPTIVE,210);end();
        check("Manual switch wins during outgoing calls",writes.equals("3"));
        start(ANC);answer();open();f.lost();f.report(ANC,220);end();
        check("Drop during outgoing cancels ownership",writes.equals("3"));
        start(ANC);answer();open();f.phone(true,true,225);answer();end();
        check("Incoming call waiting during outgoing never restarts automation",writes.equals("32"));
        start(UNKNOWN);answer();f.report(ANC,215);open();end();
        check("Headset ready after dialing",writes.equals("32"));
        start(UNKNOWN);answer();end();f.report(ANC,320);
        check("Late report after hangup never opens",writes.isEmpty());
        start(ANC);f.test(1);f.report(TRANSPARENT,10);answer();f.tick(5010);
        check("Outgoing takes over manual test without timer spin",writes.equals("3")&&f.due()==0&&!f.testing);
        end();check("Restore on outgoing takeover",writes.equals("32"));
        start(ANC);f.outgoing=false;f.test(1);open();answer();end();
        check("Excluded outgoing ends test",writes.equals("32"));
        start(OFF);answer();end();
        check("Do not switch disabled ANC on outgoing",writes.isEmpty());
        start(TRANSPARENT);answer();end();
        check("Do not restore original transparency on outgoing",writes.isEmpty());
        start(ADAPTIVE);answer();end();
        check("Keep adaptive audio during outgoing",writes.isEmpty());
        for(int i:new int[]{UNKNOWN,ADAPTIVE,OFF,TRANSPARENT}){
            start(i);ring();answer();end();
            check("No action for initial mode "+i,writes.isEmpty());
        }
        start(ANC);f.onAnswer=true;ring();end();
        check("Answer-only skips a missed call",writes.isEmpty());
        start(ANC);f.onAnswer=true;ring();boolean quiet=writes.isEmpty();answer();open();end();
        check("Answer-only waits until off-hook",quiet && writes.equals("32"));
        start(ANC);f.restore=false;ring();open();end();
        check("Restoration disabled",writes.equals("3")&&!f.busy());
        start(ANC);ring();open();f.report(ADAPTIVE,180);answer();f.report(TRANSPARENT,240);end();
        check("Manual override, including a return to transparency",writes.equals("3"));
        start(ANC);ring();open();f.report(ANC,180);answer();end();
        check("Manual ANC is never reopened during the call",writes.equals("3"));
        start(ANC);ring();open();f.lost();f.report(ANC,195);answer();end();
        check("Disconnect cancels ownership",writes.equals("3") && !f.busy());
        start(UNKNOWN);ring();f.report(ANC,135);open();end();
        check("Delayed initial device report during ringing",writes.equals("32"));
        start(ANC);ring();open();answer();f.phone(true,true,210);answer();end();
        check("Call waiting does not duplicate writes",writes.equals("32"));
        start(ANC);f.restore=false;f.test(10);open();f.tick(5149);
        check("Five seconds start at confirmation",writes.equals("3"));
        f.tick(5150);f.report(ANC,5200);
        check("Test restores even if call restore is disabled",writes.equals("32") && !f.testing);
        start(ANC);ring();check("Test blocked during a call",!f.test(116));
        start(ANC);f.test(20);f.report(TRANSPARENT,30);ring();f.tick(5050);answer();
        check("Incoming call takes over a test",writes.equals("3")&&!f.testing);
        end();check("Restore once after takeover",writes.equals("32"));
        start(ANC);ring();end();f.tick(1700);f.tick(3800);
        check("Timeout never claims success",writes.equals("3??") && !f.busy() && f.mode==UNKNOWN);
        start(ANC);ring();open();end();f.phone(true,false,315);f.report(ANC,320);
        check("Rapid second call queues behind restore",writes.equals("323"));
        start(ADAPTIVE);ring();f.report(ANC,160);answer();end();
        check("Do not overwrite a manual change after an initial skip",writes.isEmpty());
        start(ANC);f.test(20);f.finish(true,33);open();
        check("Stopping test before confirmation",writes.equals("32"));
        start(UNKNOWN);f.readyToRelay(0);answer();answer();
        check("Relay outgoing without inventing confirmation",writes.equals("r3") && f.mode==UNKNOWN && f.stage==CallFlow.Stage.RELAY);
        end();end();check("Relay restore on hangup once",writes.equals("r3r2") && !f.busy() && f.mode==UNKNOWN);
        start(UNKNOWN);f.readyToRelay(0);f.onAnswer=true;ring();end();
        check("Relay missed call respects answer-only",writes.isEmpty());
        start(UNKNOWN);f.readyToRelay(0);f.outgoing=false;answer();end();
        check("Relay incoming-only mode skips outgoing",writes.isEmpty());
        ring();answer();end();
        check("Relay incoming works in incoming-only mode",writes.equals("r3r2"));
        start(UNKNOWN);f.readyToRelay(0);f.restore=false;ring();end();
        check("Relay optional restoration",writes.equals("r3")&&!f.busy());
        start(UNKNOWN);f.readyToRelay(0);f.test(42);f.tick(5041);
        check("Relay manual test stays open for five seconds",writes.equals("r3")&&f.testing);
        f.tick(5042);
        check("Relay manual test requests ANC after five seconds",writes.equals("r3r2")&&!f.testing);
        start(UNKNOWN);f.readyToRelay(0);ring();f.lost();f.readyToRelay(140);end();
        check("Relay disconnected mid-call never sends stale restore",writes.equals("r3"));
        start(UNKNOWN);f.readyToRelay(0);canRelay=false;answer();canRelay=true;end();
        check("Failed relay never restores ANC",writes.isEmpty()&&!f.busy());
        start(UNKNOWN);f.readyToRelay(0);f.test(5);answer();f.tick(5005);end();
        check("Relay takeover prevents test timeout mid call",writes.equals("r3r2") && !f.busy());
        check("AACP frame sizes",HELLO.length==16 && FEATURES.length==14 && NOTIFY.length==10);
        byte[] tx=setMode(TRANSPARENT);
        check("Listening mode command",Arrays.equals(tx,new byte[]{4,0,4,0,9,0,13,3,0,0,0}));
        check("Parsing exact frames",readMode(tx,11)==3 && readMode(setMode(ANC),11)==2);
        check("Reject malformed packets",readMode(tx,3)==0 && readMode(null,0)==0 && readMode(tx,16)==0 && readMode(FEATURES,14)==0);
        tx[7]=9;check("Unknown values ignored",readMode(tx,11)==0);
        tx[6]=3;tx[7]=3;check("Ignore unrelated commands",readMode(tx,11)==0);
        check("Repeated AACP header",readMode(new byte[]{4,0,4,0,4,0,4,0,9,0,13,2,0,0,0},15)==2);
        boolean threw=false;
        try{setMode(OFF);}catch(IllegalArgumentException e){threw=true;}
        check("No command for unsupported target",threw);
        System.out.println(count+" checks passed");
    }
    public static void main(String[] args){new PolicyTests().run();}
}
