package com.pitter.benchlauncher;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/** Fullscreen Image Viewer with Prev/Next navigation and double-tap Back/Settings overlay. */
public class ImageViewerActivity extends Activity {
    private String[] paths;
    private int currentIndex = 0;
    private ImageView imageView;
    private FrameLayout overlayLayer;
    private TextView infoLabel;
    private Bitmap currentBitmap = null;
    private final Handler handler = new Handler();
    private GestureDetector gestureDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiHelper.applyScreenRotation(this, true);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);

        paths = getIntent().getStringArrayExtra("paths");
        currentIndex = getIntent().getIntExtra("index", 0);
        if (paths == null || paths.length == 0) {
            finish();
            return;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (overlayLayer.getVisibility() == View.VISIBLE) {
                    overlayLayer.setVisibility(View.GONE);
                } else {
                    updateInfoLabel();
                    overlayLayer.setVisibility(View.VISIBLE);
                }
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (overlayLayer.getVisibility() == View.VISIBLE) {
                    overlayLayer.setVisibility(View.GONE);
                    return true;
                }
                int w = imageView.getWidth();
                if (w > 0 && paths.length > 1) {
                    if (e.getX() < w * 0.25f) {
                        loadAt(currentIndex - 1);
                        return true;
                    } else if (e.getX() > w * 0.75f) {
                        loadAt(currentIndex + 1);
                        return true;
                    }
                }
                return false;
            }
        });

        imageView = new ImageView(this);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
        });
        root.addView(imageView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        overlayLayer = buildOverlay();
        overlayLayer.setVisibility(View.GONE);
        root.addView(overlayLayer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        loadAt(currentIndex);
    }

    private FrameLayout buildOverlay() {
        FrameLayout layer = new FrameLayout(this);
        layer.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
        });

        int btnSize = UiHelper.dp(this, 48);
        int margin = UiHelper.dp(this, 14);
        int iconSz = UiHelper.dp(this, 24);

        LinearLayout backBox = new LinearLayout(this);
        backBox.setGravity(Gravity.CENTER);
        UiHelper.applyCardBackground(backBox, this, 0xCC161E29, 0xFF2563EB, UiHelper.BORDER_CARD, 1, 12);
        backBox.addView(new VectorIconView(this, VectorIconView.ICON_BACK, 0xFFFFFFFF, UiHelper.ACCENT_BLUE),
                new LinearLayout.LayoutParams(iconSz, iconSz));
        backBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        backLp.gravity = Gravity.TOP | Gravity.LEFT;
        backLp.leftMargin = margin;
        backLp.topMargin = margin;
        layer.addView(backBox, backLp);

        LinearLayout gearBox = new LinearLayout(this);
        gearBox.setGravity(Gravity.CENTER);
        UiHelper.applyCardBackground(gearBox, this, 0xCC161E29, 0xFF2563EB, UiHelper.BORDER_CARD, 1, 12);
        gearBox.addView(new VectorIconView(this, VectorIconView.ICON_GEAR, 0xFFFFFFFF, UiHelper.ACCENT_BLUE),
                new LinearLayout.LayoutParams(iconSz, iconSz));
        gearBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UiHelper.showHomeSettingsDialog(ImageViewerActivity.this, null);
            }
        });
        FrameLayout.LayoutParams gearLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        gearLp.gravity = Gravity.TOP | Gravity.RIGHT;
        gearLp.rightMargin = margin;
        gearLp.topMargin = margin;
        layer.addView(gearBox, gearLp);

        LinearLayout bot = new LinearLayout(this);
        bot.setOrientation(LinearLayout.HORIZONTAL);
        bot.setGravity(Gravity.CENTER_VERTICAL);
        UiHelper.applyCardBackground(bot, this, 0xDD121821, 0xDD121821, UiHelper.BORDER_CARD, 1, 12);
        int bp = UiHelper.dp(this, 8);
        bot.setPadding(bp, bp, bp, bp);

        Button prevBtn = new Button(this);
        prevBtn.setText("\u25c0 Ant");
        prevBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadAt(currentIndex - 1);
            }
        });
        bot.addView(prevBtn);

        infoLabel = new TextView(this);
        infoLabel.setTextColor(UiHelper.TEXT_PRIMARY);
        infoLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        infoLabel.setGravity(Gravity.CENTER);
        infoLabel.setSingleLine(true);
        bot.addView(infoLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button nextBtn = new Button(this);
        nextBtn.setText("Pr\u00f3x \u25b6");
        nextBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadAt(currentIndex + 1);
            }
        });
        bot.addView(nextBtn);

        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        botLp.gravity = Gravity.BOTTOM;
        botLp.leftMargin = margin;
        botLp.rightMargin = margin;
        botLp.bottomMargin = margin;
        layer.addView(bot, botLp);
        return layer;
    }

    private void updateInfoLabel() {
        if (infoLabel != null && paths != null && currentIndex >= 0 && currentIndex < paths.length) {
            infoLabel.setText((currentIndex + 1) + " / " + paths.length + "  \u00b7  "
                    + new File(paths[currentIndex]).getName());
        }
    }

    private void loadAt(int idx) {
        if (paths.length == 0) return;
        if (idx < 0) idx = paths.length - 1;
        if (idx >= paths.length) idx = 0;
        currentIndex = idx;
        updateInfoLabel();

        final String path = paths[currentIndex];
        DisplayMetrics dm = getResources().getDisplayMetrics();
        final int targetW = Math.max(800, dm.widthPixels);
        final int targetH = Math.max(480, dm.heightPixels);

        new Thread(new Runnable() {
            @Override
            public void run() {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(path, opts);
                int sample = 1;
                while ((opts.outWidth / (sample * 2)) >= targetW && (opts.outHeight / (sample * 2)) >= targetH) {
                    sample *= 2;
                }
                BitmapFactory.Options loadOpts = new BitmapFactory.Options();
                loadOpts.inSampleSize = sample;
                loadOpts.inPreferredConfig = Bitmap.Config.RGB_565;
                final Bitmap bmp = BitmapFactory.decodeFile(path, loadOpts);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (bmp == null) return;
                        Bitmap old = currentBitmap;
                        currentBitmap = bmp;
                        imageView.setImageBitmap(bmp);
                        if (old != null && old != bmp && !old.isRecycled()) {
                            old.recycle();
                        }
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiHelper.applyScreenRotation(this, true);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            UiHelper.applySystemBarHide(this);
        }
    }

    @Override
    protected void onDestroy() {
        if (currentBitmap != null && !currentBitmap.isRecycled()) {
            currentBitmap.recycle();
            currentBitmap = null;
        }
        super.onDestroy();
    }
}
