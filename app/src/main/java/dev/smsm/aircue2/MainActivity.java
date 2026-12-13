// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.companion.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;
import static dev.smsm.aircue2.Headset.State;

public final class MainActivity extends Activity {
    private static final int BT=10,PHONE=11,NOTIFY=12,LINK=13;
    private Ui u;
    private Prefs p;
    private ScrollView root;
    private LinearLayout start,end;
    private boolean wide,setup,shortPhone;
    private int h;
    private PodsView pods;
    private TextView title,subtitle,device,action,message,ring,answer,instant,connected,skip,detector;
    private View dot,autoRow,restoreRow,settings;
    private Ui.Toggle auto,restore;
    private boolean accessReady, companionReady;
    private Dialog sheet;
    private boolean showPickerAfterSettings;
    private Runnable bluetoothGranted;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        u=new Ui(this);p=new Prefs(this);
        Window window=getWindow();
        window.setDecorFitsSystemWindows(false);
        window.setNavigationBarContrastEnforced(false);
        root=new ScrollView(this);
        root.setFillViewport(true);root.setVerticalScrollBarEnabled(false);
        root.setBackgroundColor(u.paper);
        root.setOnApplyWindowInsetsListener((v,i)->{
            Insets pad=i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(pad.left,pad.top,pad.right,pad.bottom);
            return i;
        });
        setContentView(root);
        WindowInsetsController controls=window.getInsetsController();
        int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(controls!=null) controls.setSystemBarsAppearance(0,mask);
        build();
    }
    @Override protected void onResume(){
        super.onResume();
        refreshAccess();
        AirService.listener=this::update;
        if(p.enabled() && !p.ready()) {p.enabled(false);if(live()!=null)live().pause();}
        if(p.enabled() && p.ready() && live()==null) AirService.launch(this);
        if(setup!=p.address().isEmpty()) build(); else update();
        if(showPickerAfterSettings && p.bluetooth()) {
            showPickerAfterSettings=false;
            root.post(()->{if(!isFinishing() && !isDestroyed()) chooseDevice();});
        }
    }
    @Override protected void onPause(){AirService.listener=null;super.onPause();}
    @Override protected void onDestroy(){closeSheet();super.onDestroy();}
    private AirService live(){return AirService.current;}
    private void refreshAccess(){
        accessReady=PhoneClock.allowed(this);
        companionReady=ActiveCallService.available(this,p.address());
    }
    private boolean hasDetector(){
        return p.systemSource()?companionReady:(accessReady || PhoneClock.bound);
    }
    private void build() {
        refreshAccess();
        int width=getResources().getConfiguration().screenWidthDp;
        h=getResources().getConfiguration().screenHeightDp;
        wide=width>=680;
        shortPhone=!wide && h<805;
        setup=p.address().isEmpty();
        int margin=wide?28:width<370?16:21;
        int content=Math.min(width-2*margin,wide?1000:454);
        root.removeAllViews();
        LinearLayout all=u.box(false);
        all.setPadding(u.dp(margin),u.dp(6),u.dp(margin),u.dp(24));
        root.addView(all,new ScrollView.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        LinearLayout bar=u.box(true);
        u.add(bar,u.mark("logo",u.accent),28,28,3,0);
        TextView brand=u.text("AirCue",24,780,u.ink);brand.setLetterSpacing(-.047f);
        u.flex(bar,brand,8);
        if(!setup && width>=330 && getResources().getConfiguration().fontScale<=1.2f) {
            TextView link=u.center("연결 진단",14,630,u.accent);
            link.setMinHeight(u.dp(48));u.pad(link,9,6);
            link.setBackground(u.touch(Color.TRANSPARENT,15));
            u.click(link,this::diagnostics);
            u.add(bar,link,WRAP_CONTENT,WRAP_CONTENT,0,0);
        }
        settings=u.badge("settings",u.card,u.ink,22);
        settings.setBackground(u.touch(u.card,100));
        settings.setContentDescription("설정 및 도움말");
        u.click(settings,this::settings);u.add(bar,settings,48,48,6,0);
        u.add(all,bar,content,WRAP_CONTENT,4,0);

        LinearLayout body=u.box(wide);
        if(wide) body.setGravity(Gravity.CENTER);
        start=u.box(false);end=u.box(false);
        if(wide) {
            u.add(body,start,0,WRAP_CONTENT,0,1);
            u.add(body,end,0,WRAP_CONTENT,24,1.18f);
        } else {
            u.row(body,start,0);u.row(body,end,shortPhone?13:19);
        }
        u.add(all,body,content,WRAP_CONTENT,wide?18:3,0);
        if(wide) {
            LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)body.getLayoutParams();
            lp.weight=1;
        }

        pods=new PodsView(this,true,u.accent);
        if(setup) intro(); else home();
        update();
    }
    private void intro() {
        int pic=wide?214:Math.max(158,Math.min(252,(int)(h*.285)));
        u.add(start,pods,MATCH_PARENT,pic,wide?0:Math.max(10,(h-740)/5),0);
        TextView lead=u.center("통화가 연결되면\n주변음 허용",wide?29:32,780,u.ink);
        lead.setLineSpacing(0,1.12f);
        u.row(start,lead,15);
        u.row(start,u.center("전화를 걸 때와 받을 때의 전환 시점을\n따로 설정할 수 있어요.",15,460,u.dim),13);
        LinearLayout card=u.card();
        step(card,"bt","에어팟 선택","블루투스에 페어링한 기기를 선택해요.");
        u.line(card,66);
        step(card,"phone","수신·발신 감지","전화번호나 통화 기록은 읽지 않아요.");
        u.row(end,card,wide?0:5);
        action=u.button("에어팟 선택하기",true,this::requestPicker);
        u.row(end,action,18);
        message=u.center("노이즈 캔슬링을 지원하는 에어팟이 필요해요.",13,450,u.dim);
        u.row(end,message,13);
    }

    private void step(LinearLayout card,String symbol,String label,String desc) {
        LinearLayout row=u.box(true);u.pad(row,17,17);
        u.add(row,u.badge(symbol,u.tint,u.accent,21),37,37,0,0);
        u.flex(row,u.words(label,desc),12);
        u.row(card,row,0);
    }

    private void home() {
        LinearLayout chip=u.box(true);chip.setGravity(Gravity.CENTER);
        chip.setBackground(u.touch(u.card,100));u.pad(chip,14,9);
        chip.setMinimumHeight(u.dp(44));
        dot=new View(this);
        u.add(chip,dot,8,8,0,0);
        device=u.center(p.name(),14,620,u.ink);device.setMaxLines(1);
        device.setMaxWidth(u.dp(204));device.setEllipsize(TextUtils.TruncateAt.END);
        u.add(chip,device,WRAP_CONTENT,WRAP_CONTENT,8,0);
        u.add(chip,u.mark("next",u.dim),14,14,6,0);
        u.click(chip,this::requestPicker);
        chip.setContentDescription(p.name()+", 기기 변경");
        u.add(start,chip,WRAP_CONTENT,WRAP_CONTENT,wide?0:shortPhone?2:9,0);
        int pic=wide?215:shortPhone?Math.max(90,Math.min(122,h-651)):Math.max(124,Math.min(186,(int)(h*.164)));
        u.add(start,pods,MATCH_PARENT,pic,wide?13:shortPhone?1:5,0);
        title=u.center("",26,760,u.ink);
        subtitle=u.center("",14,550,u.dim);
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.row(start,title,shortPhone?2:6);u.row(start,subtitle,shortPhone?4:6);

        LinearLayout first=u.card();
        auto=u.new Toggle(p.enabled());
        autoRow=u.switchRow("phone","통화 자동 전환",p.relay()?"LibrePods에 모드 변경을 요청해요.":"노캔 중에만 전환해요.",auto,this::toggle);
        u.row(first,autoRow,0);u.row(end,first,0);

        LinearLayout options=u.card();
        LinearLayout out=u.box(false);u.pad(out,18,shortPhone?7:9);
        LinearLayout outHeader=u.box(true);
        u.flex(outHeader,u.text("발신 전화",16,650,u.ink),0);
        detector=u.center("",13,640,u.accent);
        u.pad(detector,6,5);
        detector.setMinHeight(u.dp(40));
        detector.setBackground(u.touch(Color.TRANSPARENT,12));
        u.click(detector,this::detectionSetup);
        u.add(outHeader,detector,WRAP_CONTENT,WRAP_CONTENT,2,0);
        u.row(out,outHeader,0);
        LinearLayout when=u.box(true);when.setBackground(u.round(u.well,15));u.pad(when,4,4);
        instant=segment("걸 때",()->setOutgoing(true,false));
        connected=segment("연결될 때",()->setOutgoing(true,true));
        skip=segment("끔",()->setOutgoing(false,p.waitForPeer()));
        u.flex(when,instant,0);u.flex(when,connected,1);u.flex(when,skip,1);
        u.row(out,when,3);
        u.row(options,out,0);u.line(options,18);
        LinearLayout timing=u.box(false);u.pad(timing,18,shortPhone?11:14);
        u.row(timing,u.text("수신 전화",16,650,u.ink),0);
        LinearLayout segments=u.box(true);segments.setBackground(u.round(u.well,15));u.pad(segments,4,4);
        ring=segment("벨이 울릴 때",()->{p.answer(false);configure();});
        answer=segment("전화를 받을 때",()->{p.answer(true);configure();});
        u.flex(segments,ring,0);u.flex(segments,answer,1);
        u.row(timing,segments,11);
        u.row(options,timing,0);u.line(options,18);
        restore=u.new Toggle(p.restore());
        restoreRow=u.switchRow(null,"통화 후 노캔 복귀",p.relay()?"통화 중 직접 바꾼 모드도 덮어써요.":"직접 바꾼 모드는 그대로 유지해요.",restore,()->{
            p.restore(!p.restore());configure();
        });
        u.row(options,restoreRow,0);
        u.row(end,options,shortPhone?9:12);
        action=u.button("",true,this::primary);
        u.row(end,action,shortPhone?12:17);
        message=u.center("",13,460,u.dim);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.row(end,message,shortPhone?8:12);
        LinearLayout links=u.box(true);
        TextView route=u.center(p.relay()?"LibrePods 연동  ›":"직접 연결  ›",14,640,u.accent);
        TextView diagnosis=u.center("연결 도움말  ›",14,640,u.accent);
        for(TextView item:new TextView[]{route,diagnosis}){
            item.setBackground(u.touch(Color.TRANSPARENT,14));item.setMinHeight(u.dp(48));
            u.flex(links,item,0);
        }
        u.click(route,()->connection(false));u.click(diagnosis,this::help);
        u.row(end,links,6);
    }
    private void setOutgoing(boolean enabled,boolean wait) {
        if(locked())return;
        p.outgoing(enabled);
        p.waitForPeer(wait);
        configure();
        if(p.waitEnabled() && !hasDetector()) detectionSetup();
    }
    private TextView segment(String label,Runnable tap) {
        TextView v=u.center(label,14,620,u.ink);
        v.setMinHeight(u.dp(44));u.pad(v,4,9);
        u.click(v,tap);
        return v;
    }
    private void configure(){
        if(live()!=null) live().configure(); else update();
    }
    private void segmentState(TextView v,boolean selected,boolean enabled) {
        v.setBackground(u.touch(selected?u.selected:Color.TRANSPARENT,12));
        v.setTextColor(selected?u.ink:u.dim);v.setSelected(selected);
        v.setEnabled(enabled);v.setAlpha(enabled?1f:.85f);
    }
    private void update() {
        if(isDestroyed())return;
        if(setup) {
            if(!AirService.fault.isEmpty())message.setText(AirService.fault);
            return;
        }
        AirService service=live();
        boolean on=p.enabled() && p.ready();
        State state=service==null ? State.WAITING : service.state;
        CallFlow f=service==null?null:service.flow;
        boolean stopping=service!=null && service.stopping;
        boolean relay=state==State.RELAY && p.relay();
        boolean ready=on && f!=null && ((relay && f.relayReady) ||
                (!p.relay() && state==State.READY && f.mode!=Aacp.UNKNOWN));
        boolean testing=f!=null && f.testing;
        boolean idle=f==null || (!f.inCall && !f.busy());
        boolean active=ready && !relay && f.mode==Aacp.TRANSPARENT;
        boolean issue=state==State.FAILED || state==State.UNSUPPORTED || state==State.NOT_PAIRED ||
                state==State.OPEN_FAILED || state==State.NO_DATA || state==State.NO_MODE || state==State.LIBRE_MISSING;
        int tint=active ? u.mint : u.accent;
        auto.value(on);restore.value(p.restore());
        boolean missing=p.waitEnabled() && !hasDetector();
        segmentState(instant,p.outgoing() && !p.waitForPeer(),idle && !stopping);
        segmentState(connected,p.waitEnabled(),idle && !stopping);
        segmentState(skip,!p.outgoing(),idle && !stopping);
        detector.setVisibility(p.waitEnabled()?View.VISIBLE:View.GONE);
        detector.setText(missing?"연결 감지 설정  ›":p.systemSource()?"시스템 감지  ›":"통화 시간 감지  ›");
        detector.setTextColor(missing?u.warning:u.accent);
        detector.setEnabled(idle && !stopping);
        autoRow.setEnabled(!stopping);
        restoreRow.setEnabled(!testing);
        device.setText(p.name());
        dot.setBackground(u.round(ready ? u.mint : (issue?u.warning:u.dim),8));
        segmentState(ring,!p.answer(),idle);
        segmentState(answer,p.answer(),idle);
        pods.state(tint,active);
        title.setText(stopping ? "자동 전환 끄는 중" : !on ? "자동 전환 꺼짐" :
                service==null ? "연결 준비 중" : service.summary());
        String sub="통화 대기 중";
        String cta="5초 전환 테스트";
        String detail="주변음 허용으로 바꾼 뒤 자동으로 돌아와요.";
        boolean enabled=true;
        boolean muted=false;
        if(stopping) {
            sub="에어팟 상태를 확인하고 있어요.";cta="잠시만 기다려 주세요";enabled=false;detail="";
        } else if(!on) {
            sub=p.ready() ? "원할 때 자동 전환을 켜세요." : "자동 전환에 필요한 권한을 허용해 주세요.";
            cta="자동 전환 켜기";detail=AirService.fault.isEmpty()?"전화번호와 통화 기록은 읽지 않아요.":AirService.fault;
        } else if(!ready) {
            if(f!=null && !f.note.isEmpty()) detail=f.note;
            else detail="선택한 에어팟의 통화 또는 미디어 오디오를 켜세요.";
            switch(state) {
                case NO_BT:sub="블루투스를 켜고 에어팟을 연결해 주세요.";cta="블루투스 설정 열기";break;
                case NOT_PAIRED:sub="페어링한 기기 목록을 확인해 주세요.";cta="기기 다시 선택";detail="기기 이름을 눌러서도 변경할 수 있어요.";break;
                case WAITING:sub="에어팟이 연결되면 자동으로 시작해요.";cta="블루투스 설정 열기";break;
                case CONNECTING:sub="현재 소음 제어 모드를 확인하고 있어요.";cta="연결 중…";enabled=false;detail="LibrePods가 실행 중이면 아래에서 연결 방식을 바꿔 주세요.";break;
                case FAILED:case NO_DATA:case NO_MODE:case OPEN_FAILED:
                    sub=state==State.OPEN_FAILED?"오디오는 연결됐지만 제어 채널을 열지 못했어요.":
                            state==State.NO_DATA?"채널을 열었지만 데이터를 받지 못했어요.":
                            state==State.NO_MODE?"기기가 소음 제어 상태를 보내지 않았어요.":"에어팟을 착용하고 다시 시도해 주세요.";
                    cta=Libre.installed(this)?"연결 방식 선택":"다시 연결";
                    detail=Libre.installed(this)?"LibrePods에서 모드가 바뀐다면 연동을 선택하세요.":"다른 제어 앱을 종료한 뒤 다시 연결하세요.";break;
                case LIBRE_MISSING:sub="LibrePods 설치 및 사용 상태를 확인하세요.";cta="연결 방식 선택";detail="직접 연결을 선택해도 돼요.";break;
                case UNSUPPORTED:sub="이 기기에서 제어 채널을 열지 못했어요.";cta="연결 방식 선택";detail="LibrePods 연동을 선택하거나 설정에서 호환성을 확인하세요.";break;
                default:sub="에어팟의 응답을 기다리고 있어요.";cta="다시 연결";enabled=f==null || !f.busy();
            }
        } else if(testing) {
            sub=relay?"전환 테스트 중 · 모드 확인 불가":"전환 테스트 중";
            cta=f.activeTest() ? "테스트 끝내기  ·  "+f.seconds(AirService.now())+"초" : "모드 확인 중…";
            enabled=f.activeTest();
            detail=relay?"5초 후 노캔을 요청해요. 에어팟에서 직접 확인해 주세요.":"테스트가 끝나면 노이즈 캔슬링으로 돌아와요.";
        } else if(!idle) {
            sub=!f.inCall?"통화 종료":f.waitingForPeer()?"전화 앱에서 연결을 확인하고 있어요.":
                    !f.incoming?"발신 통화 중":f.ringing?"전화 수신 중":"수신 통화 중";
            enabled=service.canOpenNow();muted=!enabled;
            cta=enabled?"지금 주변음 허용":"5초 전환 테스트";
            detail=f.waitingForPeer()?(missing?"통화 후 발신 연결 감지를 설정하세요.":"자동 전환이 늦으면 위 버튼으로 바로 바꿀 수 있어요."):
                    !f.note.isEmpty()?f.note:relay?"실제 모드는 LibrePods에서 확인하세요.":
                    f.waitingForAnswer()?"전화를 받으면 전환해요.":
                    f.busy() && f.restore?"통화가 끝나면 노이즈 캔슬링으로 돌아와요.":"통화 중에는 테스트가 잠시 꺼져요.";
        } else if(relay) {
            sub=p.outgoing()?"수신·발신 대기 중 · 모드 확인 불가":"수신 대기 중 · 모드 확인 불가";
            detail=!f.note.isEmpty()?f.note:"LibrePods에서 같은 에어팟을 노캔으로 두고 테스트하세요.";
        } else if(f.mode!=Aacp.ANC) {
            sub="현재 모드를 유지하고 있어요.";
            cta="5초 전환 테스트";enabled=false;muted=true;
            detail="에어팟을 노이즈 캔슬링으로 바꾸면 테스트할 수 있어요.";
        } else {
            sub=p.waitEnabled()?(p.answer()?"통화가 연결되면 주변음을 허용해요.":"발신은 연결될 때, 수신은 벨이 울릴 때 전환해요."):
                    p.outgoing()?(p.answer()?"전화를 걸거나 받으면 주변음을 허용해요.":"전화를 걸 때와 벨이 울릴 때 전환해요.") :
                    (p.answer()?"전화를 받으면 주변음을 허용해요.":"벨이 울리면 주변음을 허용해요.");
            if(!f.note.isEmpty())detail=f.note;
        }
        if(on && ready && idle && missing) {
            sub="발신 연결 감지를 설정해 주세요.";
            detail="연결 신호를 받기 전까지 발신 시 모드를 유지해요.";
        }
        subtitle.setText(sub);subtitle.setTextColor((issue || (missing && idle)) && on?u.warning:ready?tint:u.dim);
        action.setText(cta);action.setEnabled(enabled);
        action.setBackground(u.touch(enabled ? (testing?u.mint:u.primary) : u.selected,18));
        action.setTextColor(enabled?(testing?u.paper:Color.WHITE):u.dim);
        message.setText(detail);message.setTextColor(issue && !muted?u.warning:u.dim);
    }
    private void primary() {
        if(!p.enabled() || !p.ready()){toggle();return;}
        AirService s=live();
        if(s==null){AirService.launch(this);return;}
        if(s.canOpenNow()){s.openNow();return;}
        switch(s.state) {
            case NO_BT: case WAITING:bluetoothSettings(false);break;
            case NOT_PAIRED:requestPicker();break;
            case UNSUPPORTED:case LIBRE_MISSING:connection(false);break;
            case OPEN_FAILED:case NO_MODE:case NO_DATA:case FAILED:
                if(Libre.installed(this))connection(false);else s.retry();break;
            case RELAY:s.test();break;
            case READY:if(s.flow.mode==Aacp.UNKNOWN)s.retry();else s.test();break;
            default:s.retry();
        }
    }

    private void toggle() {
        if(p.enabled() && p.ready()) {
            p.enabled(false);
            if(live()!=null) live().pause();
            else stopService(new Intent(this,AirService.class));
            update();return;
        }
        if(!p.bluetooth()){bluetoothGranted=this::enable;requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},BT);return;}
        enable();
    }
    private void enable() {
        if(p.address().isEmpty()) {requestPicker();return;}
        if(!p.phone()) {
            LinearLayout v=panel("전화 상태 확인");
            description(v,"수신, 발신, 통화 종료를 감지하려면 전화 권한이 필요해요. 전화번호, 통화 기록, 통화 내용은 읽거나 저장하지 않아요.");
            u.row(v,u.button("전화 권한 요청",true,()->{
                closeSheet();
                requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE},PHONE);
            }),18);showPanel();return;
        }
        if(!p.ready()){permissionHelp();return;}
        AirService.fault="";
        p.enabled(true);
        AirService.launch(this);
        update();
    }
    private boolean locked() {
        if(live()==null)return false;
        if(live().flow.busy() || live().flow.inCall || live().stopping) {
            toast("통화나 전환이 끝난 뒤 기기를 변경해 주세요.");return true;
        }
        return false;
    }
    private void requestPicker() {
        if(locked())return;
        if(p.bluetooth()) chooseDevice();
        else {
            bluetoothGranted=this::chooseDevice;
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},BT);
        }
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==NOTIFY) {settings();return;}
        if(results.length==0 || results[0]!=PackageManager.PERMISSION_GRANTED){
            permissionHelp();return;
        }
        if(request==BT) {
            if(bluetoothGranted==null)chooseDevice();
            else {Runnable action=bluetoothGranted;bluetoothGranted=null;action.run();}
        } else if(request==PHONE) enable();
    }
    private void permissionHelp() {
        LinearLayout v=panel("권한 확인");
        description(v,!p.bluetooth() ? "페어링한 에어팟을 찾으려면 주변 기기 권한이 필요해요. 앱 설정의 권한 메뉴에서 허용해 주세요." :
                "수신과 통화 종료를 감지하려면 전화 권한이 필요해요. 앱 설정에서 허용한 뒤 자동 전환을 켜 주세요.");
        u.row(v,u.button("앱 설정 열기",true,this::appSettings),18);
        showPanel();
    }

    private void chooseDevice() {
        if(locked())return;
        BluetoothManager bm=getSystemService(BluetoothManager.class);
        BluetoothAdapter a=bm==null?null:bm.getAdapter();
        try {
            LinearLayout v=panel("에어팟 선택");
            if(a==null || !a.isEnabled()) description(v,"블루투스를 켜고 에어팟을 연결한 뒤 돌아와 주세요.");
            else {
                ArrayList<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());
                devices.sort(Comparator.comparingInt((BluetoothDevice b)->rank(name(b))).thenComparing(b->name(b)));
                if(devices.isEmpty())description(v,"페어링된 기기가 없어요. 블루투스 설정에서 에어팟을 먼저 연결해 주세요.");
                else {
                    description(v,"페어링 목록에서 노이즈 캔슬링을 지원하는 에어팟을 선택해 주세요.");
                    u.gap(v,10);
                    for(BluetoothDevice b:devices) {
                        String address=b.getAddress();String label=name(b);
                        String suffix=address.length()>=5?address.substring(address.length()-5):"";
                        option(v,label,(address.equals(p.address())?"선택됨  ·  ":"")+suffix,
                                ()->select(address,label));
                    }
                }
            }
            u.row(v,u.button("블루투스 설정 열기",false,()->bluetoothSettings(true)),15);
            showPanel();
        } catch(SecurityException e){ permissionHelp(); }
    }
    private String name(BluetoothDevice b) {
        String name=b.getAlias();
        if(name==null || name.trim().isEmpty())name=b.getName();
        return name==null || name.trim().isEmpty()?"이름 없는 기기":name;
    }
    private int rank(String s){String n=s.toLowerCase(Locale.ROOT);return n.contains("airpods") || n.contains("에어팟")?0:1;}
    private void select(String id,String name) {
        if(locked())return;
        closeSheet();if(!p.address().equals(id))p.systemSource(false);
        p.device(id,name);build();
        if(!p.enabled() && Libre.installed(this)) connection(true);
        else enable();
    }

    private void connection(boolean first) {
        if(locked())return;
        LinearLayout v=panel("연결 방식 선택");
        boolean found=Libre.installed(this);
        if(found || p.relay()) {
            section(v,"LibrePods 연동");
            description(v,found?"LibrePods에서 같은 에어팟을 연결해 두세요. 다른 에어팟이 함께 연결돼 있으면 해제해 주세요.":
                    "이 휴대전화에서 실행 가능한 LibrePods를 찾지 못했어요.");
            description(v,"현재 모드를 읽을 수 없어 노캔이 아니어도 주변음을 요청해요. 복귀를 켜면 통화 중 직접 고른 모드도 노캔으로 바뀔 수 있어요.");
            if(found)u.row(v,u.button("LibrePods 연동 사용",true,()->route(true,first)),12);
            u.gap(v,6);
        }
        section(v,"직접 연결");
        description(v,"AirCue가 노캔을 확인한 경우에만 전환하고 직접 바꾼 모드를 유지해요. 다른 에어팟 제어 앱은 먼저 종료하세요.");
        u.row(v,u.button("직접 연결 사용",!found,()->route(false,first)),14);
        if(!found)description(v,"같은 휴대전화에 LibrePods가 설치되어 있으면 연동 방식도 선택할 수 있어요.");
        if(!first)option(v,"연결 진단","최근 감지 및 연결 상태 확인",this::diagnostics);
        showPanel();
    }
    private void route(boolean relay,boolean first) {
        if(locked())return;
        closeSheet();
        boolean same=p.relay()==relay;
        p.relay(relay);
        build();
        if(first || p.enabled()){
            if(same && live()!=null && p.enabled()) live().retry();
            else enable();
        }
    }
    private void detectionSetup() {
        if(locked())return;
        refreshAccess();
        LinearLayout v=panel("발신 연결 감지");
        description(v,"상대가 받기 전에는 노캔을 유지해요. 연결 신호가 없으면 통화 중에도 전환하지 않아요.");
        section(v,"전화 앱 통화 시간");
        description(v,"삼성 전화의 나우 바, 일반·펼친 알림, 팝업에서 통화 타이머를 확인해요. 전화 앱이 시간을 표시하지 않거나 일찍 표시하면 실제 연결과 다를 수 있어요.");
        description(v,"알림 접근은 다른 앱의 알림도 볼 수 있는 권한이에요. AirCue는 발신 대기 중 전화 앱의 통화 알림과 타이머 정보만 확인해요. 알림 본문은 읽거나 저장하지 않아요.");
        u.row(v,u.button(accessReady?"통화 시간 감지 사용":"알림 접근 설정",true,()->{
            if(locked())return;
            p.systemSource(false);p.outgoing(true);p.waitForPeer(true);
            closeSheet();configure();
            if(!PhoneClock.allowed(this)) notificationAccess();
        }),14);
        if(accessReady)option(v,"알림 접근 관리","휴대전화 설정에서 허용 또는 해제",this::notificationAccess);
        section(v,"시스템 통화 상태");
        int association=ActiveCallService.association(this,p.address());
        description(v,companionReady?"시스템이 통화 연결 상태를 알려줄 때 전환해요.":
                association>=0?"기기는 등록됐지만 갤럭시에서 통화 상태 접근을 허용하지 않았어요. 위의 통화 시간 감지를 사용하세요.":
                "에어팟을 동반 기기로 등록하면 휴대전화에 따라 통화 관리 권한이 제공돼요. 연결 상태만 확인하며 전화를 조작하지 않아요. 기기가 지원하지 않을 수 있어요.");
        if(companionReady || association<0)u.row(v,u.button(companionReady?"시스템 감지 사용":"시스템 감지 지원 확인",false,this::requestSystem),12);
        if(association>=0)option(v,"동반 기기 등록 해제","AirCue의 기기 등록만 해제",()->{
            if(locked())return;
            if(unlink(p.address())){
                p.systemSource(false);
                configure();detectionSetup();
            }else toast("등록을 해제할 수 없어요. 기기 설정을 확인하세요.");
        });
        showPanel();
    }
    private void notificationAccess() {
        closeSheet();
        Intent target=new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,PhoneClock.component(this).flattenToString());
        try {startActivity(target);}
        catch(RuntimeException unavailable){open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
    }
    private boolean unlink(String id){
        int association=ActiveCallService.association(this,id);
        if(association<0)return true;
        try {getSystemService(CompanionDeviceManager.class).disassociate(association);return true;}
        catch(RuntimeException e){return false;}
    }
    private void requestSystem() {
        if(locked())return;
        closeSheet();
        String address=p.address();
        if(ActiveCallService.available(this,address)){useSystem(address);return;}
        try {
            if(!p.bluetooth() || !BluetoothAdapter.checkBluetoothAddress(address)){toast("에어팟을 먼저 연결하세요.");return;}
            CompanionDeviceManager deviceManager=getSystemService(CompanionDeviceManager.class);
            if(deviceManager==null){unsupportedSystem();return;}
            // Filter the ordinary companion request to the selected physical headphones.
            BluetoothDeviceFilter filter=new BluetoothDeviceFilter.Builder().setAddress(address).build();
            AssociationRequest request=new AssociationRequest.Builder().addDeviceFilter(filter).setSingleDevice(true).build();
            deviceManager.associate(request,getMainExecutor(),new CompanionDeviceManager.Callback(){
                @Override public void onAssociationPending(IntentSender sender) {
                    if(isFinishing() || isDestroyed())return;
                    try{startIntentSenderForResult(sender,LINK,null,0,0,0);}
                    catch(IntentSender.SendIntentException | RuntimeException e){unsupportedSystem();}
                }
                @Override public void onAssociationCreated(AssociationInfo info){
                    if(info.getDeviceMacAddress()==null || !address.equalsIgnoreCase(info.getDeviceMacAddress().toString()))return;
                    root.postDelayed(()->useSystem(address),350);
                }
                @Override public void onFailure(CharSequence reason){unsupportedSystem();}
            });
        } catch(RuntimeException e){unsupportedSystem();}
    }
    private void unsupportedSystem(){
        if(isFinishing() || isDestroyed())return;
        toast("시스템 감지를 설정하지 못했어요. 전화 앱 통화 시간 감지를 사용할 수 있어요.");
        detectionSetup();
    }
    private void useSystem(String address){
        if(isFinishing() || isDestroyed() || !address.equals(p.address()) || locked())return;
        refreshAccess();
        if(!companionReady){unsupportedSystem();return;}
        p.systemSource(true);p.waitForPeer(true);p.outgoing(true);
        closeSheet();configure();
        toast("발신은 시스템의 통화 연결 신호를 기다려요.");
    }


    private void diagnostics() {
        LinearLayout v=panel("연결 진단");
        AirService service=live();
        String data=(service==null?"AirCue · 0.4.0 / Android "+Build.VERSION.RELEASE+
                "\n자동 전환 서비스 중지"+(AirService.fault.isEmpty()?"":"\n"+AirService.fault):service.diagnostics())+
                "\n주변 기기 권한  "+(p.bluetooth()?"허용":"꺼짐")+"    전화 권한  "+(p.phone()?"허용":"꺼짐");
        TextView report=u.text(data,14,500,u.ink);
        report.setLineSpacing(0,1.32f);report.setTextIsSelectable(true);
        report.setBackground(u.round(u.well,16));u.pad(report,15,13);u.row(v,report,8);
        description(v,"통화 시작과 연결 감지, 종료 시점의 상태를 따로 표시해요. 전화번호, 알림 본문, 기기 이름과 주소는 포함하지 않아요.");
        u.row(v,u.button("진단 내용 복사",true,()->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("AirCue",data));
            closeSheet();
        }),14);
        if(service!=null)option(v,"다시 확인","현재 상태로 새로고침",this::diagnostics);
        showPanel();
    }

    private void settings() {
        LinearLayout v=panel("설정");
        section(v,"연결");
        if(!p.address().isEmpty()) option(v,"연결 방식",p.relay()?"LibrePods 연동":"직접 연결",()->connection(false));
        if(!p.address().isEmpty())option(v,"발신 연결 감지",!p.waitEnabled()?"사용 안 함":
                !hasDetector()?"설정 필요":p.systemSource()?"시스템 통화 상태":"전화 앱 통화 시간",this::detectionSetup);
        option(v,"연결 진단","통화 감지와 모드 요청 확인",this::diagnostics);
        section(v,"기기와 권한");
        option(v,"에어팟 선택",p.address().isEmpty()?"선택 안 함":p.name(),()->{closeSheet();requestPicker();});
        option(v,"필수 권한",p.bluetooth() && p.phone()?"모두 허용됨":!p.bluetooth()?"주변 기기 권한 필요":"전화 권한 필요",()->{
            if(p.bluetooth() && p.phone())appSettings();
            else permissionHelp();
        });
        boolean notify=getSystemService(NotificationManager.class).areNotificationsEnabled();
        option(v,"상태 알림",notify?"켜짐":"꺼짐 · 선택 사항",()->{
            if(!p.granted(Manifest.permission.POST_NOTIFICATIONS) && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
               && !getPreferences(MODE_PRIVATE).getBoolean("asked",false)) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("asked",true).apply();
                closeSheet();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
            } else open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        });
        section(v,"도움말");
        option(v,"연결과 호환성","One UI 및 백그라운드 실행",this::help);
        option(v,"개인정보와 오픈소스","AirCue 0.4.0  ·  SMSM",this::about);
        if(!p.address().isEmpty()){
            TextView clear=u.button("선택한 기기 지우기",false,()->{
                if(locked())return;
                LinearLayout confirm=panel("기기 선택을 지울까요?");
                description(confirm,"AirCue의 자동 전환이 꺼지고 앱에 저장한 기기 정보와 동반 기기 등록을 지워요. 블루투스 페어링은 유지돼요.");
                u.row(confirm,u.button("기기 정보 지우기",true,()->{
                    if(locked())return;
                    if(!unlink(p.address())){toast("동반 기기 등록을 먼저 해제하세요.");return;}
                    closeSheet();if(live()!=null)live().pause();p.forget();AirService.fault="";build();
                }),20);showPanel();
            });
            clear.setTextColor(u.warning);u.row(v,clear,17);
        }
        showPanel();
    }
    private void help() {
        LinearLayout v=panel("연결과 호환성");
        section(v,"에어팟이 연결되지 않을 때");
        description(v,"갤럭시 블루투스에서 통화 오디오를 켜세요. 직접 연결에서는 다른 제어 앱을 종료하세요. 연동 방식에서는 LibrePods를 켜고 같은 에어팟을 선택하세요.");
        section(v,"지원 범위");
        description(v,"노이즈 캔슬링과 주변음 허용을 모두 지원하는 에어팟이 필요해요. Android 17을 권장해요. One UI 버전과 에어팟 펌웨어에 따라 제어가 제한될 수 있어요.");
        section(v,"통화 전에 테스트하기");
        description(v,"에어팟을 착용하고 노이즈 캔슬링을 켜세요. 5초 전환 테스트를 누르면 주변음 허용 후 노이즈 캔슬링으로 돌아와요. 응답이 없으면 에어팟에서 직접 모드를 확인하세요.");
        section(v,"화면이 꺼져 있을 때");
        description(v,"자동 전환이 자주 멈추면 갤럭시 앱 정보의 배터리 설정에서 제한 없음을 선택하고 절전 앱 목록을 확인하세요. 강제 종료 후에는 AirCue를 다시 열어 주세요.");
        section(v,"수신과 발신");
        description(v,"발신은 상대방이 받았을 때, 전화를 걸 때, 끔 중에서 선택해요. 연결될 때를 고른 뒤 연결 감지를 설정하세요. 연결 신호가 없을 때는 발신 중 앱이나 상태 알림의 ‘지금 주변음 허용’으로 바꿀 수 있어요. 통화가 끝나면 복귀 설정을 따라요. 수신은 벨이 울릴 때 또는 받을 때로 따로 설정해요. 일반 휴대전화 통화만 지원해요.");
        u.row(v,u.button("블루투스 설정",true,()->bluetoothSettings(false)),18);
        u.row(v,u.button("앱 정보",false,this::appSettings),9);showPanel();
    }
    private void about() {
        LinearLayout v=panel("AirCue 0.4.0");
        section(v,"개인정보");
        description(v,"기기 이름, 블루투스 주소와 설정을 이 휴대전화에만 저장해요. 수신·발신·종료 상태는 메모리에서만 처리해요. 연동을 선택하면 LibrePods에 소음 제어 모드 값만 보내요. 전화번호와 통화 기록, 마이크, 인터넷에는 접근하지 않아요.");
        section(v,"발신 연결 감지");
        description(v,"알림 접근을 허용하면 시스템에서 다른 알림도 전달할 수 있어요. 발신 연결 대기 중 전화 앱 알림의 종류와 타이머 정보만 확인해요. 알림 본문이나 상대방 이름은 읽지 않아요. 시스템 감지를 쓰면 통화 상태와 방향, 연결 시각만 확인하고 전화를 제어하지 않아요.");
        section(v,"오픈소스");
        description(v,"© 2026 SMSM. LibrePods의 에어팟 제어 코드를 수정해 사용했어요. 앱 전체는 GPL v3 이상으로 배포해요.\n\nLibrePods © 2025 LibrePods contributors\nAndroidHiddenApiBypass 6.2 © 2021–2025 LSPosed\n\n클래식 블루투스 소켓에 비공개 Android 인터페이스를 사용해요. OS 업데이트에 따라 연결이 제한될 수 있어요.");
        option(v,"GNU GPL v3","LibrePods",()->license("GPL-3.0.txt"));
        option(v,"Apache License 2.0","LSPosed",()->license("Apache-2.0.txt"));
        showPanel();
    }
    private void license(String file) {
        try(java.io.InputStream in=getAssets().open(file)) {
            LinearLayout v=panel(file);
            byte[] bytes=new byte[4096];
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            int n;while((n=in.read(bytes))>0)out.write(bytes,0,n);
            TextView body=u.text(new String(out.toByteArray(),StandardCharsets.UTF_8),12,400,u.dim);
            body.setTextIsSelectable(true);u.row(v,body,6);showPanel();
        } catch(java.io.IOException e){toast("문서를 열지 못했어요.");}
    }

    private void bluetoothSettings(boolean returnToPicker) {
        showPickerAfterSettings=returnToPicker;open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }
    private void appSettings(){open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    private void open(Intent intent) {
        closeSheet();
        try{startActivity(intent);}
        catch(RuntimeException e){toast("설정 앱에서 직접 확인해 주세요.");}
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private void closeSheet(){if(sheet!=null)sheet.dismiss();sheet=null;}
    private LinearLayout panel(String heading) {
        closeSheet();
        sheet=new Dialog(this,android.R.style.Theme_Material_Dialog_NoActionBar);
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        sheet.setCanceledOnTouchOutside(true);
        Window w=sheet.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.36f);
        w.setGravity(wide?Gravity.CENTER:Gravity.BOTTOM);
        LinearLayout card=u.card();
        card.setPadding(u.dp(21),u.dp(15),u.dp(21),u.dp(19));
        LinearLayout bar=u.box(true);
        u.flex(bar,u.text(heading,21,730,u.ink),0);
        View close=u.badge("close",u.well,u.dim,19);close.setContentDescription("닫기");
        close.setBackground(u.touch(u.well,100));u.click(close,this::closeSheet);
        u.add(bar,close,44,44,10,0);
        u.row(card,bar,0);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout v=u.box(false);u.gap(v,6);scroll.addView(v);
        u.add(card,scroll,MATCH_PARENT,WRAP_CONTENT,4,1);
        FrameLayout inset=new FrameLayout(this);u.pad(inset,9,12);
        inset.addView(card,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,Gravity.BOTTOM));
        sheet.setContentView(inset);
        return v;
    }
    private void showPanel(){
        sheet.show();
        int width=getWindowManager().getCurrentWindowMetrics().getBounds().width();
        sheet.getWindow().setLayout(Math.min(u.dp(532),width),WRAP_CONTENT);
    }
    private void option(LinearLayout box,String heading,String detail,Runnable run) {
        LinearLayout row=u.box(true);u.pad(row,3,13);
        row.setMinimumHeight(u.dp(60));row.setBackground(u.touch(Color.TRANSPARENT,14));
        u.flex(row,u.words(heading,detail),0);u.add(row,u.mark("next",u.dim),17,17,8,0);
        u.click(row,run);u.row(box,row,0);
    }
    private void section(LinearLayout box,String heading){u.row(box,u.text(heading,14,700,u.accent),14);}
    private void description(LinearLayout box,String body){
        TextView t=u.text(body,14,440,u.dim);t.setLineSpacing(0,1.31f);u.row(box,t,6);
    }
}
