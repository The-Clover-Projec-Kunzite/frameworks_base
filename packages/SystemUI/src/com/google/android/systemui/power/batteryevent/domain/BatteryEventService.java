/*
 * Copyright (C) 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.android.systemui.power.batteryevent.domain;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.PowerManager;
import android.os.RemoteException;
import android.util.Log;

public class BatteryEventService extends Service {

    private static final String TAG = "BatteryEventService";

    private static final String DESCRIPTOR =
            "com.google.android.systemui.power.batteryevent.aidl.IBatteryEventService";
    private static final String ACTION_BATTERY_EVENT = "PNW.batteryStatusChanged";
    private static final String INTELLIGENCE_PACKAGE = "com.google.android.settings.intelligence";
    private static final String EXTRA_BATTERY_CHANGED_INTENT = "battery_changed_intent";
    private static final String EXTRA_BATTERY_SAVE = "battery_save";

    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private BroadcastReceiver mReceiver;
    private int mLastLevel = -1;
    private int mLastStatus = -1;
    private int mLastPlugged = -1;

    private final Binder mBinder = new Binder() {
        {
            attachInterface(null, DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code >= Binder.FIRST_CALL_TRANSACTION && code <= Binder.LAST_CALL_TRANSACTION) {
                int uid = Binder.getCallingUid();
                if (!isIntelligenceUid(uid)) {
                    Log.w(TAG, "Ignoring call from uid=" + uid);
                    return true;
                }
                Log.d(TAG, "AIDL call code=" + code
                        + " dataSize=" + data.dataSize()
                        + " oneway=" + ((flags & Binder.FLAG_ONEWAY) != 0));
                mHandler.post(BatteryEventService.this::forceRefresh);
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "BatteryEventService created");

        mReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (action == null) return;

                switch (action) {
                    case Intent.ACTION_BATTERY_CHANGED:
                        handleBattery(intent, false);
                        break;
                    case PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED:
                        PowerManager pm = context.getSystemService(PowerManager.class);
                        if (pm != null && pm.isDeviceIdleMode()) return;
                        forceRefresh();
                        break;
                    default:
                        Log.d(TAG, "Wake/state event: " + action);
                        forceRefresh();
                        break;
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        filter.addAction(Intent.ACTION_BATTERY_LOW);
        filter.addAction(Intent.ACTION_BATTERY_OKAY);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED);
        filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);

        registerReceiver(mReceiver, filter, Context.RECEIVER_NOT_EXPORTED);

        startService(new Intent(this, BatteryEventService.class));

        forceRefresh();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "BatteryEventService started, intent=" + intent);
        forceRefresh();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }

    @Override
    public void onDestroy() {
        mHandler.removeCallbacksAndMessages(null);
        if (mReceiver != null) {
            unregisterReceiver(mReceiver);
            mReceiver = null;
        }
        mLastLevel = -1;
        mLastStatus = -1;
        mLastPlugged = -1;
        Log.d(TAG, "BatteryEventService destroyed");
        super.onDestroy();
    }

    private void forceRefresh() {
        Intent sticky = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) {
            handleBattery(sticky, true);
        } else {
            notifyWidget(null);
        }
    }

    private void handleBattery(Intent intent, boolean force) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level >= 0 && scale > 0 && scale != 100) {
            level = level * 100 / scale;
        }
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);

        boolean changed = level != mLastLevel
                || status != mLastStatus
                || plugged != mLastPlugged;

        if (!force && !changed) return;

        mLastLevel = level;
        mLastStatus = status;
        mLastPlugged = plugged;

        Log.d(TAG, "Battery event: level=" + level + "% status=" + status
                + " plugged=" + plugged + " force=" + force);
        notifyWidget(intent);
    }

    private void notifyWidget(Intent batteryIntent) {
        try {
            Intent notify = new Intent(ACTION_BATTERY_EVENT);
            notify.setPackage(INTELLIGENCE_PACKAGE);

            if (batteryIntent != null) {
                notify.putExtra(EXTRA_BATTERY_CHANGED_INTENT, batteryIntent);
            }
            PowerManager pm = getSystemService(PowerManager.class);
            if (pm != null) {
                notify.putExtra(EXTRA_BATTERY_SAVE, pm.isPowerSaveMode());
            }

            sendBroadcast(notify);
            Log.d(TAG, "Notified Intelligence widget");
        } catch (Exception e) {
            Log.e(TAG, "Failed to notify widget: " + e);
        }
    }

    private boolean isIntelligenceUid(int uid) {
        String[] pkgs = getPackageManager().getPackagesForUid(uid);
        if (pkgs == null) return false;
        for (String p : pkgs) {
            if (INTELLIGENCE_PACKAGE.equals(p)) return true;
        }
        return false;
    }
}
