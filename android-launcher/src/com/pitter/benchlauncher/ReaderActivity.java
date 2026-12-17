package com.pitter.benchlauncher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.Html;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;

/**
 * Fullscreen reader supporting .bbook (PDF rendered pages) and .txt/.md/.html files.
 * Double-tap shows top-left Back arrow, top-right Settings gear, and page controls.
 * Single-tap while overlay is visible hides overlay and returns to clean reading.
 */
public class ReaderActivity extends Activity {
    private String docPath;
    private String docTitle;
    private String docType;

    private FrameLayout rootFrame;
    private ImageView pageImageView;
    private ScrollView textScrollView;
    private TextView textContentView;
    private FrameLayout overlayLayer;
    private TextView overlayPageLabel;
    private SeekBar pageSeekBar;

    private File[] bbookPages = new File[0];
    private int currentPage = 0;
    private Bitmap currentBitmap = null;
    private int currentScrollY = 0;

    private final Handler handler = new Handler();
    private GestureDetector gestureDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiHelper.applyScreenRotation(this, true);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);

        docPath = getIntent().getStringExtra("path");
        docTitle = getIntent().getStringExtra("title");
        docType = getIntent().getStringExtra("type");
        if (docPath == null || docPath.length() == 0) {
            finish();
            return;
        }
        if (docTitle == null || docTitle.length() == 0) {
            docTitle = new File(docPath).getName();
        }
        if (docType == null || docType.length() == 0) {
            String lower = docPath.toLowerCase();
            if (lower.endsWith(".bbook")) docType = MediaScannerUtil.TYPE_BBOOK;
            else if (lower.endsWith(".pdf")) docType = MediaScannerUtil.TYPE_PDF_RAW;
            else docType = MediaScannerUtil.TYPE_TEXT;
        }

        if (MediaScannerUtil.TYPE_PDF_RAW.equals(docType)) {
            openRawPdfExternally();
            return;
        }

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(UiHelper.BG_DARK);

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                toggleOverlay();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (overlayLayer != null && overlayLayer.getVisibility() == View.VISIBLE) {
                    hideOverlay();
                    return true;
                }
                if (MediaScannerUtil.TYPE_BBOOK.equals(docType) && bbookPages.length > 1) {
                    int w = rootFrame.getWidth();
                    if (w > 0) {
                        if (e.getX() < w * 0.25f) {
                            goToPage(currentPage - 1);
                            return true;
                        } else if (e.getX() > w * 0.75f) {
                            goToPage(currentPage + 1);
                            return true;
                        }
                    }
                }
                return false;
            }
        });

        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)) {
            setupBbookView();
        } else {
            setupTextView();
        }

        buildOverlay();
        applyReadingTheme();
        setContentView(rootFrame);

        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)) {
            int savedPage = Prefs.getReadPosition(this, docPath);
            goToPage(savedPage);
        } else {
            loadTextContentAsync();
        }
    }

    private void openRawPdfExternally() {
        Prefs.saveReadProgress(this, docPath, docTitle, docType, 0);
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(Uri.fromFile(new File(docPath)), "application/pdf");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Nenhum leitor PDF externo encontrado. Converta via PC.", Toast.LENGTH_LONG).show();
        }
        finish();
    }

    private void setupBbookView() {
        bbookPages = MediaScannerUtil.listBbookPages(new File(docPath));
        if (bbookPages.length == 0) {
            Toast.makeText(this, "Livro vazio (.bbook sem p\u00e1ginas)", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        pageImageView = new ImageView(this);
        pageImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pageImageView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
        });
        rootFrame.addView(pageImageView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void setupTextView() {
        textScrollView = new ScrollView(this);
        textContentView = new TextView(this);
        int pH = UiHelper.dp(this, 26);
        int pV = UiHelper.dp(this, 20);
        textContentView.setPadding(pH, pV, pH, pV);
        textContentView.setLineSpacing(0f, 1.35f);
        textScrollView.addView(textContentView, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        textScrollView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return false;
            }
        });
        rootFrame.addView(textScrollView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void buildOverlay() {
        overlayLayer = new FrameLayout(this);
        overlayLayer.setVisibility(View.GONE);
        overlayLayer.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
        });

        int btnSize = UiHelper.dp(this, 48);
        int margin = UiHelper.dp(this, 14);

        // Top-left: Back arrow button
        LinearLayout backBox = new LinearLayout(this);
        backBox.setGravity(Gravity.CENTER);
        UiHelper.applyCardBackground(backBox, this, 0xCC161E29, 0xFF2563EB, UiHelper.BORDER_CARD, 1, 12);
        VectorIconView backIcon = new VectorIconView(this, VectorIconView.ICON_BACK, 0xFFFFFFFF, UiHelper.ACCENT_BLUE);
        int iconSz = UiHelper.dp(this, 24);
        backBox.addView(backIcon, new LinearLayout.LayoutParams(iconSz, iconSz));
        backBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveProgressNow();
                finish();
            }
        });
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        backLp.gravity = Gravity.TOP | Gravity.LEFT;
        backLp.leftMargin = margin;
        backLp.topMargin = margin;
        overlayLayer.addView(backBox, backLp);

        // Top-right: Settings gear button
        LinearLayout gearBox = new LinearLayout(this);
        gearBox.setGravity(Gravity.CENTER);
        UiHelper.applyCardBackground(gearBox, this, 0xCC161E29, 0xFF2563EB, UiHelper.BORDER_CARD, 1, 12);
        VectorIconView gearIcon = new VectorIconView(this, VectorIconView.ICON_GEAR, 0xFFFFFFFF, UiHelper.ACCENT_BLUE);
        gearBox.addView(gearIcon, new LinearLayout.LayoutParams(iconSz, iconSz));
        gearBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UiHelper.showReadingSettingsDialog(
                        ReaderActivity.this,
                        MediaScannerUtil.TYPE_TEXT.equals(docType),
                        new Runnable() {
                            @Override
                            public void run() {
                                applyReadingTheme();
                            }
                        });
            }
        });
        FrameLayout.LayoutParams gearLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        gearLp.gravity = Gravity.TOP | Gravity.RIGHT;
        gearLp.rightMargin = margin;
        gearLp.topMargin = margin;
        overlayLayer.addView(gearBox, gearLp);

        // Bottom bar: title + page controls (for BBOOK) or hint
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applyCardBackground(bottomBar, this, 0xDD121821, 0xDD121821, UiHelper.BORDER_CARD, 1, 12);
        int bp = UiHelper.dp(this, 10);
        bottomBar.setPadding(bp, bp, bp, bp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(docTitle);
        titleTv.setTextColor(UiHelper.TEXT_PRIMARY);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        titleTv.getPaint().setFakeBoldText(true);
        titleTv.setSingleLine(true);
        headerRow.addView(titleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        overlayPageLabel = new TextView(this);
        overlayPageLabel.setTextColor(UiHelper.ACCENT_BLUE);
        overlayPageLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        overlayPageLabel.getPaint().setFakeBoldText(true);
        headerRow.addView(overlayPageLabel);
        bottomBar.addView(headerRow);

        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)) {
            LinearLayout navRow = new LinearLayout(this);
            navRow.setOrientation(LinearLayout.HORIZONTAL);
            navRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            navLp.topMargin = UiHelper.dp(this, 6);

            Button prevBtn = new Button(this);
            prevBtn.setText("\u25c0 Ant");
            prevBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    goToPage(currentPage - 1);
                }
            });
            navRow.addView(prevBtn);

            pageSeekBar = new SeekBar(this);
            pageSeekBar.setMax(Math.max(0, bbookPages.length - 1));
            pageSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && overlayPageLabel != null) {
                        overlayPageLabel.setText("P\u00e1g " + (progress + 1) + " / " + bbookPages.length);
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    goToPage(seekBar.getProgress());
                }
            });
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            sbLp.leftMargin = UiHelper.dp(this, 8);
            sbLp.rightMargin = UiHelper.dp(this, 8);
            navRow.addView(pageSeekBar, sbLp);

            Button nextBtn = new Button(this);
            nextBtn.setText("Pr\u00f3x \u25b6");
            nextBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    goToPage(currentPage + 1);
                }
            });
            navRow.addView(nextBtn);
            bottomBar.addView(navRow, navLp);
        } else {
            overlayPageLabel.setText("Toque 1x para voltar \u00e0 leitura");
        }

        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        botLp.gravity = Gravity.BOTTOM;
        botLp.leftMargin = margin;
        botLp.rightMargin = margin;
        botLp.bottomMargin = margin;
        overlayLayer.addView(bottomBar, botLp);

        rootFrame.addView(overlayLayer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void toggleOverlay() {
        if (overlayLayer.getVisibility() == View.VISIBLE) {
            hideOverlay();
        } else {
            updateOverlayLabels();
            overlayLayer.setVisibility(View.VISIBLE);
        }
    }

    private void hideOverlay() {
        if (overlayLayer != null) {
            overlayLayer.setVisibility(View.GONE);
        }
    }

    private void updateOverlayLabels() {
        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)) {
            if (overlayPageLabel != null) {
                overlayPageLabel.setText("P\u00e1g " + (currentPage + 1) + " / " + bbookPages.length);
            }
            if (pageSeekBar != null) {
                pageSeekBar.setProgress(currentPage);
            }
        }
    }

    private void applyReadingTheme() {
        boolean dark = Prefs.isReadDark(this);
        boolean sepia = Prefs.isReadSepia(this);

        if (MediaScannerUtil.TYPE_BBOOK.equals(docType) && pageImageView != null) {
            int bg;
            ColorMatrix cm = null;
            if (dark && sepia) {
                bg = 0xFF19130D;
                cm = new ColorMatrix(new float[] {
                        -0.94f, 0f, 0f, 0f, 244f,
                        0f, -0.88f, 0f, 0f, 224f,
                        0f, 0f, -0.74f, 0f, 186f,
                        0f, 0f, 0f, 1f, 0f
                });
            } else if (dark) {
                bg = 0xFF0A0D12;
                cm = new ColorMatrix(new float[] {
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                });
            } else if (sepia) {
                bg = 0xFFF4ECD8;
                cm = new ColorMatrix(new float[] {
                        1.0f, 0f, 0f, 0f, 0f,
                        0f, 0.94f, 0f, 0f, 0f,
                        0f, 0f, 0.80f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                });
            } else {
                bg = 0xFFFFFFFF;
            }
            rootFrame.setBackgroundColor(bg);
            pageImageView.setColorFilter(cm != null ? new ColorMatrixColorFilter(cm) : null);
        } else if (textContentView != null) {
            int bg;
            int fg;
            if (dark && sepia) {
                bg = 0xFF1A140F;
                fg = 0xFFEBDCB9;
            } else if (dark) {
                bg = 0xFF0D1218;
                fg = 0xFFE6EDF3;
            } else if (sepia) {
                bg = 0xFFF4ECD8;
                fg = 0xFF2B2116;
            } else {
                bg = 0xFFFAFAFA;
                fg = 0xFF111827;
            }
            rootFrame.setBackgroundColor(bg);
            textScrollView.setBackgroundColor(bg);
            textContentView.setTextColor(fg);
            textContentView.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.getReadFontSp(this));
        }
    }

    private void goToPage(int index) {
        if (bbookPages.length == 0) return;
        if (index < 0) index = 0;
        if (index >= bbookPages.length) index = bbookPages.length - 1;
        currentPage = index;
        updateOverlayLabels();
        Prefs.saveReadProgress(this, docPath, docTitle, docType, currentPage);

        final File pageFile = bbookPages[currentPage];
        DisplayMetrics dm = getResources().getDisplayMetrics();
        final int targetW = Math.max(800, dm.widthPixels);
        final int targetH = Math.max(480, dm.heightPixels);

        new Thread(new Runnable() {
            @Override
            public void run() {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(pageFile.getAbsolutePath(), opts);

                int sample = 1;
                while ((opts.outWidth / (sample * 2)) >= targetW && (opts.outHeight / (sample * 2)) >= targetH) {
                    sample *= 2;
                }
                BitmapFactory.Options loadOpts = new BitmapFactory.Options();
                loadOpts.inSampleSize = sample;
                loadOpts.inPreferredConfig = Bitmap.Config.RGB_565;
                final Bitmap bmp = BitmapFactory.decodeFile(pageFile.getAbsolutePath(), loadOpts);

                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (bmp == null) return;
                        Bitmap old = currentBitmap;
                        currentBitmap = bmp;
                        pageImageView.setImageBitmap(bmp);
                        if (old != null && old != bmp && !old.isRecycled()) {
                            old.recycle();
                        }
                    }
                });
            }
        }).start();
    }

    private void loadTextContentAsync() {
        final int savedScroll = Prefs.getReadPosition(this, docPath);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String raw = readTextFile(new File(docPath));
                final CharSequence display;
                String lower = docPath.toLowerCase();
                if (lower.endsWith(".html") || lower.endsWith(".htm")) {
                    display = Html.fromHtml(raw);
                } else {
                    display = raw;
                }
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        textContentView.setText(display);
                        textScrollView.post(new Runnable() {
                            @Override
                            public void run() {
                                if (savedScroll > 0) {
                                    textScrollView.scrollTo(0, savedScroll);
                                }
                            }
                        });
                    }
                });
            }
        }).start();
    }

    private String readTextFile(File f) {
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(f);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            int maxBytes = 1536 * 1024;
            int total = 0;
            while ((n = fis.read(buf)) > 0 && total < maxBytes) {
                baos.write(buf, 0, n);
                total += n;
            }
            return new String(baos.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "Erro ao ler arquivo: " + e.getMessage();
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Exception ignored) {}
            }
        }
    }

    private void saveProgressNow() {
        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)) {
            Prefs.saveReadProgress(this, docPath, docTitle, docType, currentPage);
        } else if (MediaScannerUtil.TYPE_TEXT.equals(docType) && textScrollView != null) {
            currentScrollY = textScrollView.getScrollY();
            Prefs.saveReadProgress(this, docPath, docTitle, docType, currentScrollY);
        }
    }

    @Override
    public void onBackPressed() {
        if (overlayLayer != null && overlayLayer.getVisibility() == View.VISIBLE) {
            hideOverlay();
            return;
        }
        saveProgressNow();
        super.onBackPressed();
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
    protected void onPause() {
        saveProgressNow();
        super.onPause();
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
