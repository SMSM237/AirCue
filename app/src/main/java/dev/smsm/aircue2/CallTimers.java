// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.Notification;
import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Chronometer;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only used for the current outgoing phone call, after package and category filtering.
 * No text, views, phone numbers, notification IDs or notification objects are saved here.
 * This object stores numeric timer evidence and a few short diagnostic codes only. */
final class CallTimers {
    static final String NOW_CLOCK="android.ongoingActivityNoti.chronometerRemoteView";
    private static final Pattern DURATION=Pattern.compile("(?:(\\d{1,3}):)?(\\d{1,2}):([0-5]\\d)");
    private static final String[] SLOTS={"나우 바","기본","펼침","팝업"};
    private long startWall, startElapsed;
    private int updates, rereads, standard, slots, hidden, invalid, errors, clocks;
    private int previousSeconds=-1;
    private long previousTime;
    private String trace="없음";

    void start(long wall,long elapsed) {
        startWall=wall;startElapsed=elapsed;
        updates=rereads=standard=slots=hidden=invalid=errors=clocks=0;
        previousSeconds=-1;previousTime=0;trace="대기";
    }
    String report() {
        if(updates==0)return "확인된 통화 알림 없음";
        StringBuilder kinds=new StringBuilder();
        for(int i=0;i<SLOTS.length;i++)if((slots & (1<<i))!=0){
            if(kinds.length()>0)kinds.append("·");
            kinds.append(SLOTS[i]);
        }
        return "알림 "+updates+"건 · 재확인 "+rereads+"회 · 표준 "+standard+"건 · 맞춤 "+(kinds.length()==0?"없음":kinds)
                +"\n타이머 확인  "+trace+" · 숨김 "+hidden+" · 제외 "+invalid+" · 표시 오류 "+errors;
    }
    // Accept a new count-up timer whose zero point belongs to this outgoing call.
    static boolean plausible(long base,long start,long now){
        return base>0 && base>=start-1200 && base<=now+500 && now>=start;
    }
    static int seconds(CharSequence value){
        if(value==null || value.length()<4 || value.length()>16)return -1;
        String clean=value.toString().replace("\u200e","").replace("\u200f","").trim();
        Matcher m=DURATION.matcher(clean);
        if(!m.matches())return -1;
        int mins=Integer.parseInt(m.group(2));
        if(m.group(1)!=null && mins>59)return -1;
        return (m.group(1)==null?0:Integer.parseInt(m.group(1))*3600)+mins*60+Integer.parseInt(m.group(3));
    }
    // Unlabelled wall times, a one-off value and static placeholders are never enough.
    boolean increment(int value,long when){
        if(value<0 || value*1000L>when-startElapsed+1500 || when<startElapsed)return false;
        int diff=value-previousSeconds;
        long gap=when-previousTime;
        boolean consistent=previousSeconds>=0 && diff>0 && gap>=400 && Math.abs(gap-1000L*diff)<=1400;
        if(previousSeconds<0 || (gap>=400 && value!=previousSeconds)){
            previousTime=when;previousSeconds=value;
        }
        return consistent;
    }

    @SuppressWarnings("deprecation")
    String examine(Context c,String pkg,Notification n,long posted,boolean refresh) {
        long wall=System.currentTimeMillis();
        if(n==null || startWall<=0 || posted<startWall || posted>wall+1000)return null;
        if(refresh)rereads++;else updates++;
        if(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER,false))standard++;
        if(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER,false) &&
                !n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN,false) &&
                plausible(n.when,startWall,wall) && n.when<=posted+1000){trace="표준 시간 확인";return "표준 통화 시간";}
        if(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN,false)){
            invalid++;trace="남은 시간 제외";return null;
        }
        if(pkg==null)return null;
        RemoteViews[] variants={null,n.contentView,n.bigContentView,n.headsUpContentView};
        try {variants[0]=n.extras.getParcelable(NOW_CLOCK,RemoteViews.class);}
        catch(RuntimeException ignored){errors++;}
        IdentityHashMap<RemoteViews,Boolean> seen=new IdentityHashMap<>();
        int before=clocks;
        for(int i=0;i<variants.length;i++){
            RemoteViews remote=variants[i];
            if(remote==null)continue;
            slots|=1<<i;
            if(seen.put(remote,true)!=null)continue;
            try {
                // Do not load a layout supplied by an unrelated package.
                String from=remote.getPackage();
                if(!pkg.equals(from) && !"android".equals(from) &&
                        !(PhoneClock.samsung(pkg) && PhoneClock.samsung(from))){errors++;continue;}
                if(inspect(c,remote)){
                    trace=SLOTS[i]+" 시간 확인";
                    return "전화 앱 "+trace;
                }
            } catch(RuntimeException|LinkageError ignored){errors++;}
        }
        if(clocks==before)trace="시간 표시 없음";
        return null;
    }

    private static final class Visible {
        final ArrayList<Chronometer> timers=new ArrayList<>();
        int visits;
        boolean increment;
    }
    private void scan(View v,boolean visible,Visible out,int depth) {
        if(v==null || depth>24 || ++out.visits>320)return;
        visible=visible && v.getVisibility()==View.VISIBLE && v.getAlpha()>0;
        if(v instanceof Chronometer time){
            clocks++;
            if(!visible || time.getText()==null || time.getText().toString().trim().isEmpty()){
                hidden++;trace="숨겨진 시간";return;
            }
            if(time.isCountDown()){invalid++;trace="남은 시간 제외";return;}
            out.timers.add(time);
        } else if(v instanceof ViewGroup group){
            for(int j=0;j<group.getChildCount() && out.visits<320;j++)
                scan(group.getChildAt(j),visible,out,depth+1);
        } else if(visible && v instanceof TextView label && isTimerLabel(label)) {
            // Only a field explicitly named for elapsed call time, never title/body/person.
            int value=seconds(label.getText());
            if(value>=0){
                clocks++;trace="시간 증가 대기";
                out.increment|=increment(value,SystemClock.elapsedRealtime());
            }
        }
    }
    private static boolean isTimerLabel(TextView v){
        if(v.getId()<=0)return false;
        try {
            String key=v.getResources().getResourceEntryName(v.getId()).toLowerCase(Locale.ROOT);
            return switch(key){
                case "chronometer","call_duration","call_timer","call_duration_text","call_time",
                     "elapsed_time","call_elapsed_time","call_chronometer","incall_chronometer",
                     "call_duration_view","call_duration_timer","ongoing_call_time" -> true;
                default -> false;
            };
        } catch(RuntimeException e){return false;}
    }
    private boolean inspect(Context c,RemoteViews rv){
        // Detached notification layout. No rendering on screen and no clicks or actions.
        long before=SystemClock.elapsedRealtime();
        View root=rv.apply(c,new FrameLayout(c));
        Visible result=new Visible();
        scan(root,true,result,0);
        if(result.increment)return true;
        if(result.timers.isEmpty())return false;
        // A freshly constructed Chronometer defaults to 'now'. Verify the source
        // actually supplies that base rather than accepting an empty layout.
        for(Chronometer t:result.timers) {
            long base=t.getBase();
            if(!plausible(base,startElapsed,SystemClock.elapsedRealtime())){
                invalid++;trace="다른 통화 시각";continue;
            }
            if(base>=before-1){
                t.setBase(0);
                rv.reapply(c,root);
                if(t.getBase()!=base || t.isCountDown() || t.getVisibility()!=View.VISIBLE){
                    invalid++;trace="초기 표시 제외";continue;
                }
            }
            trace="통화 시간 확인";
            return true;
        }
        return false;
    }
}
