/*
 * AirCue. Adapted from LibrePods on 2026-12-13 by SMSM.
 * Copyright (C) 2025 LibrePods contributors
 * Copyright (C) 2026 SMSM
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Distributed without warranty. See assets/GPL-3.0.txt and NOTICE.md.
 */
package dev.smsm.aircue2;

/** Minimal listening-mode subset of LibrePods AACPManager.kt. One classic L2CAP SDU per read. */
final class Aacp {
    static final int UNKNOWN=0, OFF=1, ANC=2, TRANSPARENT=3, ADAPTIVE=4;
    static final byte[] HELLO = {0,0,4,0,1,0,2,0,0,0,0,0,0,0,0,0};
    static final byte[] FEATURES = {4,0,4,0,0x4d,0,(byte)0xd7,0,0,0,0,0,0,0};
    static final byte[] NOTIFY = {4,0,4,0,0x0f,0,-1,-1,-1,-1};

    static byte[] setMode(int value) {
        if (value != ANC && value != TRANSPARENT) throw new IllegalArgumentException("Unsupported target");
        return new byte[]{4,0,4,0,9,0,0x0d,(byte)value,0,0,0};
    }

    static int readMode(byte[] data, int length) {
        if (data == null || length > data.length || length < 11) return UNKNOWN;
        int i=0;
        while (i+4<=length && data[i]==4 && data[i+1]==0 && data[i+2]==4 && data[i+3]==0) i+=4;
        if (i==0 || length-i<7 || data[i]!=9 || data[i+1]!=0 || data[i+2]!=0x0d) return UNKNOWN;
        int mode=data[i+3]&255;
        return mode>=OFF && mode<=ADAPTIVE ? mode : UNKNOWN;
    }

    static String label(int mode) {
        switch (mode) {
            case ANC: return "노이즈 캔슬링";
            case TRANSPARENT: return "주변음 허용";
            case ADAPTIVE: return "적응형 오디오";
            case OFF: return "소음 제어 끔";
            default: return "모드 확인 중";
        }
    }
}
