/*
 * AirCue. Adapted from LibrePods on 2026-12-13 by SMSM.
 * Copyright (C) 2025 LibrePods contributors
 * Copyright (C) 2026 SMSM
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Distributed without warranty. See assets/GPL-3.0.txt and NOTICE.md.
 */
package dev.smsm.aircue2;

import android.bluetooth.*;
import android.os.ParcelUuid;
import java.lang.reflect.Constructor;
import org.lsposed.hiddenapibypass.HiddenApiBypass;

/** Adapted from BluetoothConnectionManager.kt. The public LE channel is a different transport. */
final class ClassicSocket {
    private static final int PSM=0x1001;
    private static final ParcelUuid SERVICE=ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a");

    static BluetoothSocket open(BluetoothAdapter adapter, BluetoothDevice device) throws ReflectiveOperationException {
        int type=BluetoothSocket.TYPE_L2CAP;
        Object[][] specs={
            {adapter,device,type,true,true,PSM,SERVICE},
            {device,type,true,true,PSM,SERVICE},
            {device,type,1,true,true,PSM,SERVICE},
            {type,1,true,true,device,PSM,SERVICE},
            {type,true,true,device,PSM,SERVICE}
        };
        for(Object[] spec:specs) {
            Class<?>[] types=new Class<?>[spec.length];
            for(int i=0;i<types.length;i++){
                Object v=spec[i];
                types[i]=v instanceof Boolean ? boolean.class : v instanceof Integer ? int.class : v.getClass();
            }
            try {
                Constructor<BluetoothSocket> c=BluetoothSocket.class.getDeclaredConstructor(types);
                c.setAccessible(true);
                return c.newInstance(spec);
            } catch(NoSuchMethodException | IllegalAccessException | SecurityException ignored) { }
        }
        // Restrict compatibility handling to a single socket constructor in this process.
        for(Object[] spec:specs) {
            try { return (BluetoothSocket) HiddenApiBypass.newInstance(BluetoothSocket.class,spec); }
            catch(NoSuchMethodException ignored) { }
        }
        throw new NoSuchMethodException("Classic Bluetooth socket not available");
    }
}
