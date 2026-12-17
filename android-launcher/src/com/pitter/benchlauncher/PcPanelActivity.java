package com.pitter.benchlauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.net.URL;

/** Screen 1: Fullscreen PC Bench Monitor WebView with keep-screen-on and offline reconnect overlay. */
public class PcPanelActivity extends Activity {
    private TopBarView topBar;
    private WebView webView;
    private LinearLayout offlineOverlay;
    private TextView offlineDetail;
    private final Handler handler = new Handler();
    private boolean active = false;
    private boolean pageError = false;

    private final Runnable reconnectTask = new Runnable() {
        @Override
        public void run() {
            if (!active) return;
            if (pageError || offlineOverlay.getVisibility() == View.VISIBLE) {
                probeAndLoad();
                handler.postDelayed(this, 5000);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiHelper.BG_DARK);

        topBar = new TopBarView(
                this,
                "PC PANEL",
                true,
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        finish();
                    }
                },
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        UiHelper.showHomeSettingsDialog(PcPanelActivity.this, new Runnable() {
                            @Override
                            public void run() {
                                probeAndLoad();
                            }
                        });
                    }
                });
        root.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 44)));

        FrameLayout contentFrame = new FrameLayout(this);

        webView = new WebView(this);
        webView.setBackgroundColor(UiHelper.BG_DARK);
        webView.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        ws.setDomStorageEnabled(false);
        ws.setBuiltInZoomControls(false);
        ws.setSupportZoom(false);
        webView.clearCache(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (!pageError) {
                    offlineOverlay.setVisibility(View.GONE);
                    webView.setVisibility(View.VISIBLE);
                }
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                pageError = true;
                showOffline("Sem conex\u00e3o com " + Prefs.getPcIp(PcPanelActivity.this)
                        + ":" + Prefs.getPcPort(PcPanelActivity.this));
                handler.removeCallbacks(reconnectTask);
                handler.postDelayed(reconnectTask, 5000);
            }
        });
        contentFrame.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        offlineOverlay = buildOfflineOverlay();
        offlineOverlay.setVisibility(View.GONE);
        contentFrame.addView(offlineOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        root.addView(contentFrame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private LinearLayout buildOfflineOverlay() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(UiHelper.BG_DARK);
        int pad = UiHelper.dp(this, 24);
        box.setPadding(pad, pad, pad, pad);

        VectorIconView icon = new VectorIconView(this, VectorIconView.ICON_PC, UiHelper.TEXT_MUTED, UiHelper.ACCENT_RED);
        int isz = UiHelper.dp(this, 76);
        box.addView(icon, new LinearLayout.LayoutParams(isz, isz));

        TextView title = new TextView(this);
        title.setText("PC desconectado");
        title.setTextColor(UiHelper.TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.getPaint().setFakeBoldText(true);
        title.setPadding(0, UiHelper.dp(this, 12), 0, UiHelper.dp(this, 6));
        box.addView(title);

        offlineDetail = new TextView(this);
        offlineDetail.setText("Tentando reconectar automaticamente...");
        offlineDetail.setTextColor(UiHelper.TEXT_MUTED);
        offlineDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        offlineDetail.setGravity(Gravity.CENTER);
        box.addView(offlineDetail);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = UiHelper.dp(this, 20);

        Button retryBtn = new Button(this);
        retryBtn.setText("Tentar agora");
        retryBtn.setTextColor(UiHelper.TEXT_PRIMARY);
        UiHelper.applyCardBackground(retryBtn, this, 0xFF173042, 0xFF2563EB, UiHelper.ACCENT_BLUE, 1, 10);
        retryBtn.setPadding(UiHelper.dp(this, 18), UiHelper.dp(this, 10), UiHelper.dp(this, 18), UiHelper.dp(this, 10));
        retryBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                probeAndLoad();
            }
        });
        btnRow.addView(retryBtn);

        Button fileBtn = new Button(this);
        fileBtn.setText("Ir para FILE (Offline)");
        fileBtn.setTextColor(UiHelper.TEXT_PRIMARY);
        UiHelper.applyCardBackground(fileBtn, this, UiHelper.BG_CARD, UiHelper.BG_CARD_PRESSED, UiHelper.BORDER_CARD, 1, 10);
        fileBtn.setPadding(UiHelper.dp(this, 18), UiHelper.dp(this, 10), UiHelper.dp(this, 18), UiHelper.dp(this, 10));
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.leftMargin = UiHelper.dp(this, 14);
        fileBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(PcPanelActivity.this, FileHubActivity.class));
                finish();
            }
        });
        btnRow.addView(fileBtn, fLp);

        box.addView(btnRow, rowLp);
        return box;
    }

    private void showOffline(String reason) {
        webView.setVisibility(View.GONE);
        offlineOverlay.setVisibility(View.VISIBLE);
        offlineDetail.setText(reason + "\nReconectando a cada 5s...");
    }

    private void probeAndLoad() {
        final String ip = Prefs.getPcIp(this);
        final int port = Prefs.getPcPort(this);
        final String healthUrl = "http://" + ip + ":" + port + "/api/health";
        final String panelUrl = "http://" + ip + ":" + port + "/?app=1&t=" + System.currentTimeMillis();

        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(healthUrl).openConnection();
                    conn.setConnectTimeout(1500);
                    conn.setReadTimeout(1500);
                    conn.setRequestMethod("GET");
                    ok = (conn.getResponseCode() == 200);
                } catch (Exception ignored) {
                    ok = false;
                } finally {
                    if (conn != null) conn.disconnect();
                }

                final boolean isOk = ok;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!active) return;
                        if (isOk) {
                            pageError = false;
                            offlineOverlay.setVisibility(View.GONE);
                            webView.setVisibility(View.VISIBLE);
                            webView.loadUrl(panelUrl);
                        } else {
                            pageError = true;
                            showOffline("Sem resposta de " + ip + ":" + port);
                            handler.removeCallbacks(reconnectTask);
                            handler.postDelayed(reconnectTask, 5000);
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
        probeAndLoad();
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
        handler.removeCallbacks(reconnectTask);
        topBar.unregister();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
