package com.pitter.benchlauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.net.URL;

/** Home Launcher Activity with TopBar and two centered cards: PC PANEL (with online status dot) and file. */
public class MainActivity extends Activity {
    private TopBarView topBar;
    private View pcStatusDot;
    private TextView pcSubLabel;
    private final Handler handler = new Handler();
    private boolean active = false;

    private final Runnable healthPollTask = new Runnable() {
        @Override
        public void run() {
            if (!active) return;
            checkPcHealthAsync();
            handler.postDelayed(this, 5000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);
        MediaScannerUtil.ensureDefaultFolders(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiHelper.BG_DARK);

        topBar = new TopBarView(this, "BENCH LAUNCHER", false, null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UiHelper.showHomeSettingsDialog(MainActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        checkPcHealthAsync();
                    }
                });
            }
        });
        root.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 54)));

        // Subtle divider
        View divider = new View(this);
        divider.setBackgroundColor(0xFF222D3D);
        root.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 1)));

        // Centered workspace with two large rounded square tiles
        LinearLayout centerArea = new LinearLayout(this);
        centerArea.setOrientation(LinearLayout.HORIZONTAL);
        centerArea.setGravity(Gravity.CENTER);

        int cardSize = UiHelper.dp(this, 224);
        int gap = UiHelper.dp(this, 34);

        FrameLayout pcCard = buildHomeTile(
                cardSize,
                VectorIconView.ICON_PC,
                UiHelper.ACCENT_BLUE,
                "PC PANEL",
                "Verificando...",
                true);
        pcCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, PcPanelActivity.class));
            }
        });

        LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(cardSize, cardSize);
        pcLp.rightMargin = gap / 2;
        centerArea.addView(pcCard, pcLp);

        FrameLayout fileCard = buildHomeTile(
                cardSize,
                VectorIconView.ICON_FILE,
                UiHelper.ACCENT_ORANGE,
                "file",
                "Leitura, V\u00eddeos, Fotos, TV",
                false);
        fileCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, FileHubActivity.class));
            }
        });

        LinearLayout.LayoutParams fileLp = new LinearLayout.LayoutParams(cardSize, cardSize);
        fileLp.leftMargin = gap / 2;
        centerArea.addView(fileCard, fileLp);

        root.addView(centerArea, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private FrameLayout buildHomeTile(int sizePx, int iconType, int accentColor, String title, String sub, boolean hasStatusDot) {
        FrameLayout card = new FrameLayout(this);
        card.setClickable(true);
        card.setFocusable(true);
        UiHelper.applyCardBackground(card, this, UiHelper.BG_CARD, UiHelper.BG_CARD_PRESSED, UiHelper.BORDER_CARD, 2, 24);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER);
        int pad = UiHelper.dp(this, 16);
        inner.setPadding(pad, pad, pad, pad);

        VectorIconView icon = new VectorIconView(this, iconType, UiHelper.TEXT_PRIMARY, accentColor);
        int iconSz = UiHelper.dp(this, 96);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSz, iconSz);
        iconLp.bottomMargin = UiHelper.dp(this, 12);
        inner.addView(icon, iconLp);

        TextView labelTv = new TextView(this);
        labelTv.setText(title);
        labelTv.setTextColor(UiHelper.TEXT_PRIMARY);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        labelTv.getPaint().setFakeBoldText(true);
        labelTv.setGravity(Gravity.CENTER);
        inner.addView(labelTv);

        TextView subTv = new TextView(this);
        subTv.setText(sub);
        subTv.setTextColor(UiHelper.TEXT_MUTED);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subTv.setGravity(Gravity.CENTER);
        subTv.setPadding(0, UiHelper.dp(this, 4), 0, 0);
        inner.addView(subTv);

        card.addView(inner, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        if (hasStatusDot) {
            pcSubLabel = subTv;
            pcStatusDot = new View(this);
            UiHelper.applyCircleBackground(pcStatusDot, UiHelper.ACCENT_RED);
            int dotSz = UiHelper.dp(this, 18);
            FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dotSz, dotSz);
            dotLp.gravity = Gravity.TOP | Gravity.LEFT;
            int margin = UiHelper.dp(this, 16);
            dotLp.leftMargin = margin;
            dotLp.topMargin = margin;
            card.addView(pcStatusDot, dotLp);
        }

        return card;
    }

    private void checkPcHealthAsync() {
        final String urlStr = "http://" + Prefs.getPcIp(this) + ":" + Prefs.getPcPort(this) + "/api/health";
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                HttpURLConnection conn = null;
                try {
                    URL url = new URL(urlStr);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(1400);
                    conn.setReadTimeout(1400);
                    conn.setRequestMethod("GET");
                    ok = (conn.getResponseCode() == 200);
                } catch (Exception ignored) {
                    ok = false;
                } finally {
                    if (conn != null) conn.disconnect();
                }

                final boolean isOnline = ok;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!active || pcStatusDot == null) return;
                        UiHelper.applyCircleBackground(pcStatusDot,
                                isOnline ? UiHelper.ACCENT_GREEN : UiHelper.ACCENT_RED);
                        if (pcSubLabel != null) {
                            pcSubLabel.setText(isOnline
                                    ? ("PC conectado (" + Prefs.getPcIp(MainActivity.this) + ")")
                                    : "PC desconectado");
                            pcSubLabel.setTextColor(isOnline ? UiHelper.ACCENT_GREEN : UiHelper.ACCENT_RED);
                        }
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        active = true;
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);
        topBar.register();
        handler.removeCallbacks(healthPollTask);
        handler.post(healthPollTask);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            UiHelper.applySystemBarHide(this);
        }
    }

    @Override
    protected void onPause() {
        active = false;
        handler.removeCallbacks(healthPollTask);
        topBar.unregister();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        // Home launcher remains on the home screen when Back is pressed.
    }
}
