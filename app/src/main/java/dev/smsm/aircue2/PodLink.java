/*
 * AirCue. Adapted from LibrePods on 2026-12-13 by SMSM.
 * Copyright (C) 2025 LibrePods contributors
 * Copyright (C) 2026 SMSM
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Distributed without warranty. See assets/GPL-3.0.txt and NOTICE.md.
 */
package dev.smsm.aircue2;

import android.bluetooth.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;
import static dev.smsm.aircue2.Headset.State;

/** One socket per session. I/O never blocks the main thread. */
final class PodLink implements Closeable {
    interface Listener {
        void packet(PodLink source, int mode);
        void fail(PodLink source, State reason);
    }
    private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService writer=Executors.newSingleThreadExecutor();
    private volatile BluetoothSocket socket;
    private volatile boolean closed,connected,received;
    private boolean gotMode;
    private final Runnable limit=()->fail(!connected?State.OPEN_FAILED:
            received?State.NO_MODE:State.NO_DATA);

    PodLink(Listener listener) { this.listener=listener; }
    void connect(BluetoothAdapter adapter, BluetoothDevice device) {
        main.postDelayed(limit,9000);
        new Thread(()->{
            try {
                BluetoothSocket s=ClassicSocket.open(adapter,device);
                socket=s;
                if(closed) { s.close(); return; }
                s.connect();
                if(closed) return;
                connected=true;
                InputStream in=s.getInputStream();
                main.post(()->{
                    if(closed) return;
                    main.removeCallbacks(limit);
                    main.postDelayed(limit,8200);
                    handshake();
                    // Allow the first exchange to settle. Repeat each setup step separately.
                    retry(Aacp.HELLO,200);
                    retry(Aacp.FEATURES,400);
                    retry(Aacp.NOTIFY,600);
                    retry(Aacp.NOTIFY,2600);
                    main.postDelayed(()->{if(!closed && !gotMode) handshake();},5900);
                });
                byte[] packet=new byte[4096];
                while(!closed) {
                    int n=in.read(packet);
                    if(n<=0) break;
                    received=true;
                    int mode=Aacp.readMode(packet,n);
                    if (mode==Aacp.UNKNOWN) continue;
                    main.post(()->{
                        if(closed) return;
                        gotMode=true;
                        main.removeCallbacks(limit);
                        listener.packet(this,mode);
                    });
                }
                main.post(()->fail(State.FAILED));
            } catch(ReflectiveOperationException | LinkageError | SecurityException e) {
                main.post(()->fail(State.UNSUPPORTED));
            } catch(IOException | RuntimeException e) {
                main.post(()->fail(connected?State.FAILED:State.OPEN_FAILED));
            }
        },"AirCue-reader").start();
    }
    private void retry(byte[] frame,long ms){
        main.postDelayed(()->{if(!closed && !gotMode) send(frame);},ms);
    }
    private void handshake() {
        send(Aacp.HELLO);
        send(Aacp.FEATURES);
        send(Aacp.NOTIFY);
    }
    void send(byte[] bytes) {
        if(closed || socket==null) return;
        writer.execute(()->{
            if(closed) return;
            try {
                OutputStream out=socket.getOutputStream();
                out.write(bytes);
                out.flush();
            } catch(IOException | RuntimeException e) {
                main.post(()->fail(State.FAILED));
            }
        });
    }
    private void fail(State state) {
        if(!closed) listener.fail(this,state);
    }
    @Override public void close() {
        closed=true;
        main.removeCallbacksAndMessages(null);
        writer.shutdownNow();
        BluetoothSocket s=socket;
        if(s!=null) new Thread(()->{try{s.close();}catch(Exception ignored){}}, "AirCue-close").start();
    }
}
