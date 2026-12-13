// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.*;
import android.bluetooth.*;
import android.os.*;
import org.robolectric.shadows.*;
import org.robolectric.shadow.api.Shadow;
import static org.junit.Assert.*;
import android.view.*;
import android.content.*;
import android.graphics.*;
import android.widget.*;
import java.io.*;

import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.*;
import org.junit.*;
import org.junit.runner.RunWith;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37, qualifiers="ko-rKR-w412dp-h875dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class UiTests {
    Application app;
    Prefs p;
    @Before public void prep() {
        app=RuntimeEnvironment.getApplication();
        p=new Prefs(app);
        ((org.robolectric.shadows.ShadowApplication)org.robolectric.shadow.api.Shadow.extract(app)).grantPermissions("android.permission.READ_PHONE_STATE","android.permission.BLUETOOTH_CONNECT");
        p.forget();
        PhoneClock.bound=false;
        AirService.current=null;
        AirService.listener=null;
        AirService.fault="";
    }
    File outputFile(String name){
        File out=new File(System.getProperty("aircue.screens","build/test-screens"));
        out.mkdirs();
        return new File(out,name+".png");
    }
    void capture(MainActivity a,String filename)throws Exception{
        View root=a.findViewById(android.R.id.content);
        int width=app.getResources().getDisplayMetrics().widthPixels,height=app.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        assertEquals("Pure black at the upper edge",Color.BLACK,bitmap.getPixel(2,2));
        assertEquals("Pure black at the lower edge",Color.BLACK,bitmap.getPixel(width-3,height-3));
        try(FileOutputStream stream=new FileOutputStream(outputFile(filename))){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}
        System.out.println(filename+" "+width+"x"+height);
    }
    @Test public void intro()throws Exception{
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            capture(ctrl.get(),"intro");
        }
    }
    private void allowClock(){
        ShadowNotificationManager nm=Shadow.extract(app.getSystemService(NotificationManager.class));
        nm.setNotificationListenerAccessGranted(PhoneClock.component(app),true);
        assertTrue(PhoneClock.allowed(app));
    }
    void device(boolean ambient,String name)throws Exception{
        if(!"setup".equals(name))allowClock();
        p.device("02:00:00:00:00:11","AirPods Pro 2");
        p.enabled(true);
        AirService s=Robolectric.buildService(AirService.class).create().get();
        AirService.current=s;
        s.state=Headset.State.READY;
        s.flow.report(ambient?3:2,0);
        if (ambient){s.flow.inCall=true;s.flow.incoming=true;s.flow.stage=CallFlow.Stage.OPEN;}
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            capture(ctrl.get(),name);
        }
        s.onDestroy();
    }
    @Test public void idle()throws Exception{device(false,"idle");}
    @Test @Config(qualifiers="ko-rKR-w412dp-h875dp-port-night-xhdpi")
    public void call()throws Exception{device(true,"call");}
    @Test @Config(qualifiers="ko-rKR-w802dp-h730dp-land-xhdpi")
    public void wide()throws Exception{device(false,"fold");}
    @Test @Config(qualifiers="ko-rKR-w350dp-h735dp-port-xhdpi")
    public void compact()throws Exception{device(false,"compact");}

    private View match(View v,String name) {
        if(name.contentEquals(String.valueOf(v.getContentDescription())) ||
                (v instanceof TextView && name.contentEquals(((TextView)v).getText())))return v;
        if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View child=match(((ViewGroup)v).getChildAt(i),name);
            if(child!=null)return child;
        }
        return null;
    }
    private void click(View root,String name){
        View v=match(root,name);
        assertNotNull(name,v);
        while(!v.isClickable() && v.getParent() instanceof View)v=(View)v.getParent();
        assertTrue(v.isEnabled());assertTrue(v.performClick());
    }
    @Test public void settingsAndPermissions(){
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=ctrl.get().findViewById(android.R.id.content);
            click(content,"설정 및 도움말");
            Dialog d=ShadowDialog.getLatestDialog();
            assertTrue(d.isShowing());
            click(d.getWindow().getDecorView(),"개인정보와 오픈소스");
            Dialog info=ShadowDialog.getLatestDialog();
            click(info.getWindow().getDecorView(),"GNU GPL v3");
            assertTrue(ShadowDialog.getLatestDialog().isShowing());
            click(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"닫기");
            assertTrue(p.address().isEmpty());
        }
    }
    @Test public void selectAndConfigure(){
        BluetoothAdapter bt=app.getSystemService(BluetoothManager.class).getAdapter();
        ShadowBluetoothAdapter adapter=Shadow.extract(bt);
        adapter.setEnabled(true);
        BluetoothDevice pods=bt.getRemoteDevice("02:00:00:00:00:11");
        ShadowBluetoothDevice fake=Shadow.extract(pods);
        fake.setBondState(BluetoothDevice.BOND_BONDED);
        fake.setName("AirPods Pro 2");
        adapter.setBondedDevices(java.util.Set.of(pods));
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=ctrl.get().findViewById(android.R.id.content);
            click(content,"에어팟 선택하기");
            Dialog d=ShadowDialog.getLatestDialog();
            assertTrue(d.isShowing());
            click(d.getWindow().getDecorView(),"AirPods Pro 2");
            assertTrue(p.enabled());
            assertTrue(p.ready());
            assertEquals(pods.getAddress(),p.address());
            click(content,"전화를 받을 때");assertTrue(p.answer());
            click(content,"벨이 울릴 때");assertFalse(p.answer());
            click(content,"통화 후 노캔 복귀");assertFalse(p.restore());
            assertTrue(p.outgoing());
            assertTrue(p.waitForPeer());
            click(content,"끔");assertFalse(p.outgoing());
            click(content,"걸 때");assertTrue(p.outgoing());assertFalse(p.waitForPeer());
            click(content,"연결될 때");assertTrue(p.waitForPeer());
            Dialog access=ShadowDialog.getLatestDialog();
            assertTrue(access.isShowing());
            assertNotNull(match(access.getWindow().getDecorView(),"알림 접근 설정"));
            click(access.getWindow().getDecorView(),"닫기");
            click(content,"통화 자동 전환");assertFalse(p.enabled());
        }
    }
    @Test public void relayOptInAndDiagnostics()throws Exception{
        RelayTest.install(app);
        p.device("02:00:00:00:00:11","AirPods Pro 2");
        assertFalse(p.relay());
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=ctrl.get().findViewById(android.R.id.content);
            click(content,"직접 연결  ›");
            click(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"LibrePods 연동 사용");
            assertTrue(p.relay());
            click(content,"연결 진단");
            click(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"진단 내용 복사");
            ClipboardManager clipboard=app.getSystemService(ClipboardManager.class);
            String copied=clipboard.getPrimaryClip().getItemAt(0).getText().toString();
            assertTrue(copied.contains("AirCue"));assertFalse(copied.contains(p.address()));
            assertFalse(copied.contains(p.name()));
            click(content,"LibrePods 연동  ›");
            click(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"직접 연결 사용");
            assertFalse(p.relay());
        }
    }
    @Test public void relayOutgoing()throws Exception{
        p.device("02:00:00:00:00:11","AirPods Pro 2");p.relay(true);p.enabled(true);
        AirService s=Robolectric.buildService(AirService.class).create().get();
        AirService.current=s;s.state=Headset.State.RELAY;
        s.flow.readyToRelay(0);s.flow.inCall=true;
        s.flow.stage=CallFlow.Stage.RELAY;
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=ctrl.get().findViewById(android.R.id.content);
            assertNotNull(match(content,"발신 통화 중"));assertNotNull(match(content,"주변음 허용 요청"));
            capture(ctrl.get(),"relay");
        }finally{s.onDestroy();}
    }
    @Test public void dialing()throws Exception{
        p.device("02:00:00:00:00:11","AirPods Pro 2");p.enabled(true);allowClock();
        AirService s=Robolectric.buildService(AirService.class).create().get();
        AirService.current=s;s.state=Headset.State.READY;
        s.flow.report(Aacp.ANC,0);
        s.flow.phone(false,true,100);
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=ctrl.get().findViewById(android.R.id.content);
            assertNotNull(match(content,"발신 중 · 연결 대기"));
            assertNotNull(match(content,"지금 주변음 허용"));
            assertEquals(Aacp.ANC,s.flow.mode);
            assertFalse(match(content,"걸 때").isEnabled());
            capture(ctrl.get(),"dial");
        }finally{s.onDestroy();}
    }
    @Test public void outgoingActive()throws Exception{
        p.device("02:00:00:00:00:11","AirPods Pro 2");p.enabled(true);allowClock();
        AirService s=Robolectric.buildService(AirService.class).create().get();
        AirService.current=s;s.state=Headset.State.READY;
        s.flow.report(Aacp.TRANSPARENT,10);
        s.flow.inCall=true;s.flow.incoming=false;s.flow.stage=CallFlow.Stage.OPEN;
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=ctrl.get().findViewById(android.R.id.content);
            assertNotNull(match(content,"발신 통화 중"));
            assertNotNull(match(content,"주변음 허용"));
            capture(ctrl.get(),"active");
        }finally{s.onDestroy();}
    }
    @Test public void clockSetup()throws Exception{device(false,"setup");}
    @Test public void existingPreferencesAndNewSetting(){
        p.device("02:00:00:00:00:11","AirPods Pro 2");
        p.relay(true);p.restore(false);p.answer(true);
        allowClock();
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=c.get().findViewById(android.R.id.content);
            assertNotNull(match(content,"AirCue"));
            assertNotNull(match(content,"통화 시간 감지  ›"));
            assertTrue(match(content,"연결될 때").isSelected());
            assertTrue(match(content,"전화를 받을 때").isSelected());
            click(content,"걸 때");click(content,"연결될 때");
            assertTrue(p.relay());assertTrue(p.answer());assertFalse(p.restore());
            assertTrue(p.waitEnabled());
        }
    }
    @Test public void accessIsExplicit(){
        p.device("02:00:00:00:00:11","AirPods Pro 2");
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=c.get().findViewById(android.R.id.content);
            ShadowActivity screen=Shadow.extract(c.get());
            assertNull(screen.getNextStartedActivity());
            click(content,"연결 감지 설정  ›");
            click(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"알림 접근 설정");
            Intent destination=screen.getNextStartedActivity();
            assertEquals(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS,destination.getAction());
            assertEquals(PhoneClock.component(app).flattenToString(),
                destination.getStringExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME));
        }
    }
    @Test public void nearbyPermissionOnDemand(){
        ((ShadowApplication)Shadow.extract(app)).denyPermissions("android.permission.BLUETOOTH_CONNECT");
        try(ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup()){
            ShadowActivity screen=Shadow.extract(ctrl.get());
            assertNull(screen.getLastRequestedPermission());
            click(ctrl.get().findViewById(android.R.id.content),"에어팟 선택하기");
            assertArrayEquals(new String[]{"android.permission.BLUETOOTH_CONNECT"},screen.getLastRequestedPermission().requestedPermissions);
            assertFalse(p.enabled());
        }
    }
}
