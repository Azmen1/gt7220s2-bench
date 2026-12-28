package com.pitter.benchlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Date;

/** Fixed slim top bar displaying back/title, Wi-Fi, battery, clock, and settings gear. */
public class TopBarView extends LinearLayout {
    private final TextView titleTv;
    private final VectorIconView wifiIcon;
    private final TextView wifiTv;
    private final VectorIconView batteryIcon;
    private final TextView batteryTv;
    private final TextView clockTv;
    private final View gearBtn;
    private final View leftBtn;

    private boolean registered = false;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_TIME_TICK.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
                updateClock();
            } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                updateBatteryFromIntent(intent);
            } else {
                updateWifi();
            }
        }
    };

    public TopBarView(Context context, String titleText, boolean showBack, OnClickListener backListener, OnClickListener gearListener) {
        this(context, titleText, showBack, false, backListener, gearListener);
    }

    public TopBarView(Context context, String titleText, boolean showBack, boolean compact, OnClickListener backListener, OnClickListener gearListener) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundColor(0xFF121821);
        setPadding(0, 0, 0, 0);

        int titleSp = compact ? 17 : 19;
        int backSz = UiHelper.dp(context, compact ? 22 : 24);
        int wifiSz = UiHelper.dp(context, compact ? 22 : 26);
        int wifiSp = compact ? 15 : 16;
        int battW = UiHelper.dp(context, compact ? 28 : 32);
        int battH = UiHelper.dp(context, compact ? 20 : 22);
        int battSp = compact ? 16 : 17;
        int clockSp = compact ? 22 : 25;
        int gearSz = UiHelper.dp(context, compact ? 24 : 26);

        // Left area: optional Back arrow + Title (flush to left/top/bottom edges when clickable)
        LinearLayout leftBox = new LinearLayout(context);
        leftBox.setOrientation(HORIZONTAL);
        leftBox.setGravity(Gravity.CENTER_VERTICAL);

        titleTv = new TextView(context);
        titleTv.setText(titleText);
        titleTv.setTextColor(UiHelper.ACCENT_BLUE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSp);
        titleTv.getPaint().setFakeBoldText(true);

        if (showBack && backListener != null) {
            UiHelper.applyCardBackground(leftBox, context, 0xFF1A2433, UiHelper.BG_CARD_PRESSED, UiHelper.BORDER_CARD, 1, 8);
            leftBox.setPadding(UiHelper.dp(context, 10), 0, UiHelper.dp(context, 14), 0);
            leftBox.setDuplicateParentStateEnabled(true);
            VectorIconView backIcon = new VectorIconView(context, VectorIconView.ICON_BACK, UiHelper.TEXT_PRIMARY, UiHelper.ACCENT_BLUE);
            leftBox.addView(backIcon, new LayoutParams(backSz, backSz));
            titleTv.setPadding(UiHelper.dp(context, 8), 0, 0, 0);
            leftBox.addView(titleTv);

            FrameLayout leftHit = new FrameLayout(context);
            leftHit.setClickable(true);
            leftHit.setFocusable(true);
            leftHit.setMinimumWidth(UiHelper.dp(context, 96));
            int padV = UiHelper.dp(context, compact ? 4 : 5);
            leftHit.setPadding(UiHelper.dp(context, 10), padV, UiHelper.dp(context, 16), padV);
            leftHit.addView(leftBox, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER_VERTICAL));
            leftHit.setOnClickListener(backListener);
            this.leftBtn = leftHit;
            addView(leftHit, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        } else {
            leftBox.setPadding(UiHelper.dp(context, 14), 0, 0, 0);
            leftBox.addView(titleTv);
            this.leftBtn = leftBox;
            addView(leftBox, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        }

        // Flexible spacer
        View spacer = new View(context);
        addView(spacer, new LayoutParams(0, 1, 1f));

        // Wi-Fi status
        wifiIcon = new VectorIconView(context, VectorIconView.ICON_WIFI, UiHelper.TEXT_PRIMARY, UiHelper.ACCENT_BLUE);
        addView(wifiIcon, new LayoutParams(wifiSz, wifiSz));

        wifiTv = new TextView(context);
        wifiTv.setTextColor(UiHelper.TEXT_MUTED);
        wifiTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, wifiSp);
        wifiTv.getPaint().setFakeBoldText(true);
        wifiTv.setPadding(UiHelper.dp(context, 5), 0, UiHelper.dp(context, 16), 0);
        addView(wifiTv);

        // Battery status
        batteryIcon = new VectorIconView(context, VectorIconView.ICON_BATTERY, UiHelper.TEXT_PRIMARY, UiHelper.ACCENT_BLUE);
        addView(batteryIcon, new LayoutParams(battW, battH));

        batteryTv = new TextView(context);
        batteryTv.setTextColor(UiHelper.TEXT_PRIMARY);
        batteryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, battSp);
        batteryTv.getPaint().setFakeBoldText(true);
        batteryTv.setPadding(UiHelper.dp(context, 5), 0, UiHelper.dp(context, 18), 0);
        addView(batteryTv);

        // Clock
        clockTv = new TextView(context);
        clockTv.setTextColor(0xFFFFFFFF);
        clockTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, clockSp);
        clockTv.getPaint().setFakeBoldText(true);
        clockTv.setPadding(0, 0, UiHelper.dp(context, gearListener != null ? 4 : 14), 0);
        addView(clockTv);

        // Gear button (flush to right/top/bottom edges with generous hit zone)
        FrameLayout gearHit = new FrameLayout(context);
        gearHit.setMinimumWidth(UiHelper.dp(context, compact ? 64 : 74));
        int gPadV = UiHelper.dp(context, compact ? 4 : 5);
        gearHit.setPadding(UiHelper.dp(context, 14), gPadV, UiHelper.dp(context, 10), gPadV);

        LinearLayout gearBox = new LinearLayout(context);
        gearBox.setGravity(Gravity.CENTER);
        gearBox.setMinimumWidth(UiHelper.dp(context, compact ? 40 : 46));
        gearBox.setDuplicateParentStateEnabled(true);
        UiHelper.applyCardBackground(gearBox, context, 0xFF1A2433, UiHelper.BG_CARD_PRESSED, UiHelper.BORDER_CARD, 1, 8);
        VectorIconView gearIcon = new VectorIconView(context, VectorIconView.ICON_GEAR, UiHelper.TEXT_PRIMARY, UiHelper.ACCENT_BLUE);
        gearBox.addView(gearIcon, new LayoutParams(gearSz, gearSz));
        gearHit.addView(gearBox, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER));

        if (gearListener != null) {
            gearHit.setClickable(true);
            gearHit.setFocusable(true);
            gearHit.setOnClickListener(gearListener);
        } else {
            gearHit.setVisibility(View.GONE);
        }
        this.gearBtn = gearHit;
        addView(gearHit, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));

        refreshAll();
    }

    public void setTitle(String title) {
        titleTv.setText(title);
    }

    public void refreshAll() {
        updateClock();
        updateWifi();
        Intent sticky = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) {
            updateBatteryFromIntent(sticky);
        }
    }

    public void register() {
        if (registered) return;
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        getContext().registerReceiver(receiver, f);
        registered = true;
        refreshAll();
    }

    public void unregister() {
        if (!registered) return;
        try {
            getContext().unregisterReceiver(receiver);
        } catch (Exception ignored) {}
        registered = false;
    }

    private void updateClock() {
        java.text.DateFormat df = DateFormat.getTimeFormat(getContext());
        clockTv.setText(df.format(new Date()));
    }

    private void updateWifi() {
        boolean connected = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                NetworkInfo ni = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
                connected = (ni != null && ni.isConnected());
            }
        } catch (Exception ignored) {}
        wifiIcon.setWifiConnected(connected);
        wifiTv.setText(connected ? "Wi-Fi" : "Off");
        wifiTv.setTextColor(connected ? UiHelper.ACCENT_BLUE : UiHelper.ACCENT_RED);
    }

    private void updateBatteryFromIntent(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL
                || plugged != 0;
        int pct = (level >= 0 && scale > 0) ? Math.round((level * 100f) / scale) : 0;
        batteryIcon.setBatteryState(pct, charging);
        batteryTv.setText(charging ? (pct + "%+") : (pct + "%"));
        batteryTv.setTextColor(charging ? UiHelper.ACCENT_GREEN : UiHelper.TEXT_PRIMARY);
    }
}
