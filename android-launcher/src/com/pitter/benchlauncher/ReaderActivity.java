package com.pitter.benchlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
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
import java.util.ArrayList;
import java.util.List;

/**
 * Fullscreen reader supporting .bbook (PDF rendered pages), .epub (EPUB 2/3), .cbz (comic/manga), and .txt/.md/.html files.
 * Double-tap shows top-left Back arrow, top-right Settings gear, and page/chapter controls.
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
    private TextView epubChapterHeader;
    private LinearLayout epubInlineNav;
    private Button epubInlinePrevBtn;
    private Button epubInlineTocBtn;
    private Button epubInlineNextBtn;
    private FrameLayout overlayLayer;
    private TextView overlayTitleTv;
    private TextView overlayPageLabel;
    private SeekBar pageSeekBar;

    private File[] bbookPages = new File[0];
    private int currentPage = 0;
    private Bitmap currentBitmap = null;
    private int currentScrollY = 0;

    private ComicBook comicBook = null;
    private int cbzLoadGen = 0;

    private EpubBook epubBook = null;
    private int currentChapter = 0;
    private int epubLoadGen = 0;
    private final List<Bitmap> epubBitmaps = new ArrayList<Bitmap>();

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
            else if (lower.endsWith(".epub")) docType = MediaScannerUtil.TYPE_EPUB;
            else if (lower.endsWith(".cbz")) docType = MediaScannerUtil.TYPE_CBZ;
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
                } else if (MediaScannerUtil.TYPE_CBZ.equals(docType) && comicBook != null && comicBook.getPageCount() > 1) {
                    int w = rootFrame.getWidth();
                    if (w > 0) {
                        boolean rtl = Prefs.isMangaRtl(ReaderActivity.this);
                        if (e.getX() < w * 0.30f) {
                            goToCbzPage(rtl ? currentPage + 1 : currentPage - 1);
                            return true;
                        } else if (e.getX() > w * 0.70f) {
                            goToCbzPage(rtl ? currentPage - 1 : currentPage + 1);
                            return true;
                        }
                    }
                }
                return false;
            }
        });

        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)) {
            setupBbookView();
        } else if (MediaScannerUtil.TYPE_CBZ.equals(docType)) {
            setupCbzView();
        } else if (MediaScannerUtil.TYPE_EPUB.equals(docType)) {
            setupEpubView();
        } else {
            setupTextView();
        }

        buildOverlay();
        applyReadingTheme();
        setContentView(rootFrame);

        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)) {
            int savedPage = Prefs.getReadPosition(this, docPath);
            goToPage(savedPage);
        } else if (MediaScannerUtil.TYPE_CBZ.equals(docType)) {
            loadCbzBookAsync();
        } else if (MediaScannerUtil.TYPE_EPUB.equals(docType)) {
            loadEpubBookAsync();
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

    private void setupCbzView() {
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

    private void setupEpubView() {
        textScrollView = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);

        int pH = UiHelper.dp(this, 26);
        int pV = UiHelper.dp(this, 18);

        epubChapterHeader = new TextView(this);
        epubChapterHeader.setPadding(pH, pV, pH, UiHelper.dp(this, 6));
        epubChapterHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        epubChapterHeader.getPaint().setFakeBoldText(true);
        container.addView(epubChapterHeader, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        textContentView = new TextView(this);
        textContentView.setPadding(pH, UiHelper.dp(this, 8), pH, UiHelper.dp(this, 22));
        textContentView.setLineSpacing(0f, 1.35f);
        container.addView(textContentView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        epubInlineNav = new LinearLayout(this);
        epubInlineNav.setOrientation(LinearLayout.HORIZONTAL);
        epubInlineNav.setGravity(Gravity.CENTER_VERTICAL);
        epubInlineNav.setPadding(pH, UiHelper.dp(this, 6), pH, UiHelper.dp(this, 28));
        epubInlineNav.setVisibility(View.GONE);

        epubInlinePrevBtn = new Button(this);
        epubInlinePrevBtn.setText("\u25c0 Cap. Ant");
        epubInlinePrevBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                goToChapter(currentChapter - 1, 0);
            }
        });
        epubInlineNav.addView(epubInlinePrevBtn, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        epubInlineTocBtn = new Button(this);
        epubInlineTocBtn.setText("Sum\u00e1rio");
        epubInlineTocBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEpubTocDialog();
            }
        });
        LinearLayout.LayoutParams tocLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tocLp.leftMargin = UiHelper.dp(this, 8);
        tocLp.rightMargin = UiHelper.dp(this, 8);
        epubInlineNav.addView(epubInlineTocBtn, tocLp);

        epubInlineNextBtn = new Button(this);
        epubInlineNextBtn.setText("Pr\u00f3x Cap. \u25b6");
        epubInlineNextBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                goToChapter(currentChapter + 1, 0);
            }
        });
        epubInlineNav.addView(epubInlineNextBtn, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        container.addView(epubInlineNav, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        textScrollView.addView(container, new ScrollView.LayoutParams(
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

        int margin = UiHelper.dp(this, 14);

        // Top-left: Back arrow button (flush corner hit zone)
        FrameLayout backBtn = UiHelper.createOverlayCornerButton(
                this,
                VectorIconView.ICON_BACK,
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        saveProgressNow();
                        finish();
                    }
                });
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        backLp.gravity = Gravity.TOP | Gravity.LEFT;
        overlayLayer.addView(backBtn, backLp);

        // Top-right: Settings gear button (flush corner hit zone)
        FrameLayout gearBtn = UiHelper.createOverlayCornerButton(
                this,
                VectorIconView.ICON_GEAR,
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        UiHelper.showReadingSettingsDialog(
                                ReaderActivity.this,
                                MediaScannerUtil.TYPE_TEXT.equals(docType) || MediaScannerUtil.TYPE_EPUB.equals(docType),
                                MediaScannerUtil.TYPE_CBZ.equals(docType),
                                new Runnable() {
                                    @Override
                                    public void run() {
                                        applyReadingTheme();
                                        updateOverlayLabels();
                                    }
                                });
                    }
                });
        FrameLayout.LayoutParams gearLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        gearLp.gravity = Gravity.TOP | Gravity.RIGHT;
        overlayLayer.addView(gearBtn, gearLp);

        // Bottom bar: title + page controls (for BBOOK) or hint
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setClickable(true);
        UiHelper.applyCardBackground(bottomBar, this, 0xDD121821, 0xDD121821, UiHelper.BORDER_CARD, 1, 12);
        int bp = UiHelper.dp(this, 10);
        bottomBar.setPadding(bp, bp, bp, bp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        overlayTitleTv = new TextView(this);
        overlayTitleTv.setText(docTitle);
        overlayTitleTv.setTextColor(UiHelper.TEXT_PRIMARY);
        overlayTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        overlayTitleTv.getPaint().setFakeBoldText(true);
        overlayTitleTv.setSingleLine(true);
        headerRow.addView(overlayTitleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        overlayPageLabel = new TextView(this);
        overlayPageLabel.setTextColor(UiHelper.ACCENT_BLUE);
        overlayPageLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        overlayPageLabel.getPaint().setFakeBoldText(true);
        headerRow.addView(overlayPageLabel);
        bottomBar.addView(headerRow);

        if (MediaScannerUtil.TYPE_BBOOK.equals(docType)
                || MediaScannerUtil.TYPE_EPUB.equals(docType)
                || MediaScannerUtil.TYPE_CBZ.equals(docType)) {
            final boolean isEpub = MediaScannerUtil.TYPE_EPUB.equals(docType);
            final boolean isCbz = MediaScannerUtil.TYPE_CBZ.equals(docType);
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
                    if (isEpub) {
                        goToChapter(currentChapter - 1, 0);
                    } else if (isCbz) {
                        goToCbzPage(currentPage - 1);
                    } else {
                        goToPage(currentPage - 1);
                    }
                }
            });
            navRow.addView(prevBtn);

            pageSeekBar = new SeekBar(this);
            pageSeekBar.setMax((isEpub || isCbz) ? 0 : Math.max(0, bbookPages.length - 1));
            pageSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && overlayPageLabel != null) {
                        if (isEpub && epubBook != null) {
                            overlayPageLabel.setText("Cap " + (progress + 1) + " / " + epubBook.chapters.size());
                        } else if (isCbz && comicBook != null) {
                            overlayPageLabel.setText("P\u00e1g " + (progress + 1) + " / " + comicBook.getPageCount());
                        } else if (!isEpub && !isCbz) {
                            overlayPageLabel.setText("P\u00e1g " + (progress + 1) + " / " + bbookPages.length);
                        }
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    if (isEpub) {
                        goToChapter(seekBar.getProgress(), 0);
                    } else if (isCbz) {
                        goToCbzPage(seekBar.getProgress());
                    } else {
                        goToPage(seekBar.getProgress());
                    }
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
                    if (isEpub) {
                        goToChapter(currentChapter + 1, 0);
                    } else if (isCbz) {
                        goToCbzPage(currentPage + 1);
                    } else {
                        goToPage(currentPage + 1);
                    }
                }
            });
            navRow.addView(nextBtn);

            if (isEpub) {
                Button tocBtn = new Button(this);
                tocBtn.setText("Sum\u00e1rio");
                tocBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showEpubTocDialog();
                    }
                });
                LinearLayout.LayoutParams tocBtnLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                tocBtnLp.leftMargin = UiHelper.dp(this, 6);
                navRow.addView(tocBtn, tocBtnLp);
            }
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
        } else if (MediaScannerUtil.TYPE_CBZ.equals(docType) && comicBook != null) {
            if (overlayPageLabel != null) {
                String dirTag = Prefs.isMangaRtl(this) ? " \u00b7 RTL" : " \u00b7 LTR";
                overlayPageLabel.setText("P\u00e1g " + (currentPage + 1) + " / " + comicBook.getPageCount() + dirTag);
            }
            if (pageSeekBar != null) {
                pageSeekBar.setProgress(currentPage);
            }
        } else if (MediaScannerUtil.TYPE_EPUB.equals(docType) && epubBook != null) {
            if (overlayPageLabel != null) {
                overlayPageLabel.setText("Cap " + (currentChapter + 1) + " / " + epubBook.chapters.size());
            }
            if (pageSeekBar != null) {
                pageSeekBar.setProgress(currentChapter);
            }
        }
    }

    private void applyReadingTheme() {
        boolean dark = Prefs.isReadDark(this);
        boolean sepia = Prefs.isReadSepia(this);

        if (MediaScannerUtil.TYPE_CBZ.equals(docType) && pageImageView != null) {
            int bg;
            ColorMatrix cm = null;
            if (dark && sepia) {
                bg = 0xFF19130D;
                cm = new ColorMatrix(new float[] {
                        1.0f, 0f, 0f, 0f, 0f,
                        0f, 0.94f, 0f, 0f, 0f,
                        0f, 0f, 0.82f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                });
            } else if (dark) {
                bg = 0xFF000000;
            } else if (sepia) {
                bg = 0xFFF4ECD8;
                cm = new ColorMatrix(new float[] {
                        1.0f, 0f, 0f, 0f, 0f,
                        0f, 0.94f, 0f, 0f, 0f,
                        0f, 0f, 0.82f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                });
            } else {
                bg = 0xFFFFFFFF;
            }
            rootFrame.setBackgroundColor(bg);
            pageImageView.setColorFilter(cm != null ? new ColorMatrixColorFilter(cm) : null);
        } else if (MediaScannerUtil.TYPE_BBOOK.equals(docType) && pageImageView != null) {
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
            int headerColor;
            if (dark && sepia) {
                bg = 0xFF1A140F;
                fg = 0xFFEBDCB9;
                headerColor = 0xFFD4A874;
            } else if (dark) {
                bg = 0xFF0D1218;
                fg = 0xFFE6EDF3;
                headerColor = UiHelper.ACCENT_BLUE;
            } else if (sepia) {
                bg = 0xFFF4ECD8;
                fg = 0xFF2B2116;
                headerColor = 0xFF7A562C;
            } else {
                bg = 0xFFFAFAFA;
                fg = 0xFF111827;
                headerColor = 0xFF0369A1;
            }
            rootFrame.setBackgroundColor(bg);
            textScrollView.setBackgroundColor(bg);
            textContentView.setTextColor(fg);
            textContentView.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.getReadFontSp(this));
            if (epubChapterHeader != null) {
                epubChapterHeader.setTextColor(headerColor);
            }
        }
    }

    private void loadCbzBookAsync() {
        final File file = new File(docPath);
        new Thread(new Runnable() {
            @Override
            public void run() {
                ComicBook opened = null;
                String errMsg = null;
                try {
                    opened = ComicBook.open(file);
                } catch (Exception e) {
                    errMsg = e.getMessage() != null ? e.getMessage() : "Erro ao abrir CBZ.";
                }

                final ComicBook finalBook = opened;
                final String finalErr = errMsg;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            if (finalBook != null) finalBook.close();
                            return;
                        }
                        if (finalErr != null || finalBook == null || finalBook.getPageCount() == 0) {
                            if (finalBook != null) finalBook.close();
                            String msg = (finalErr != null)
                                    ? ("Erro no CBZ: " + finalErr)
                                    : "Nenhuma imagem encontrada neste CBZ.";
                            Toast.makeText(ReaderActivity.this, msg, Toast.LENGTH_LONG).show();
                            finish();
                            return;
                        }
                        comicBook = finalBook;
                        if (pageSeekBar != null) {
                            pageSeekBar.setMax(Math.max(0, finalBook.getPageCount() - 1));
                        }
                        int savedPage = Prefs.getReadPosition(ReaderActivity.this, docPath);
                        goToCbzPage(savedPage);
                    }
                });
            }
        }).start();
    }

    private void goToCbzPage(int index) {
        if (comicBook == null || comicBook.getPageCount() == 0) return;
        int maxIdx = comicBook.getPageCount() - 1;
        if (index < 0) index = 0;
        if (index > maxIdx) index = maxIdx;
        currentPage = index;
        final int gen = ++cbzLoadGen;
        final ComicBook bookRef = comicBook;
        final int pageIdx = currentPage;

        updateOverlayLabels();
        Prefs.saveReadProgress(this, docPath, docTitle, docType, currentPage);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        final int targetW = Math.max(800, dm.widthPixels);
        final int targetH = Math.max(480, dm.heightPixels);

        new Thread(new Runnable() {
            @Override
            public void run() {
                Bitmap decoded = null;
                try {
                    byte[] bytes = bookRef.readPageBytes(pageIdx, ComicBook.DEFAULT_MAX_PAGE_BYTES);
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        int sample = 1;
                        while ((opts.outWidth / (sample * 2)) >= targetW && (opts.outHeight / (sample * 2)) >= targetH) {
                            sample *= 2;
                        }
                        BitmapFactory.Options loadOpts = new BitmapFactory.Options();
                        loadOpts.inSampleSize = sample;
                        loadOpts.inPreferredConfig = Bitmap.Config.RGB_565;
                        decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, loadOpts);
                    }
                } catch (Exception ignored) {}

                final Bitmap bmp = decoded;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (bmp == null) return;
                        if (isFinishing() || gen != cbzLoadGen) {
                            if (!bmp.isRecycled()) bmp.recycle();
                            return;
                        }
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

    private void loadEpubBookAsync() {
        textContentView.setText("Carregando EPUB...");
        final File file = new File(docPath);
        new Thread(new Runnable() {
            @Override
            public void run() {
                EpubBook opened = null;
                String errMsg = null;
                try {
                    opened = EpubBook.open(file);
                } catch (Exception e) {
                    errMsg = e.getMessage() != null ? e.getMessage() : "Erro desconhecido ao abrir EPUB.";
                }

                final EpubBook finalBook = opened;
                final String finalErr = errMsg;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            if (finalBook != null) finalBook.close();
                            return;
                        }
                        if (finalErr != null || finalBook == null) {
                            textContentView.setText("N\u00e3o foi poss\u00edvel abrir este EPUB.\n\n" + (finalErr == null ? "" : finalErr));
                            return;
                        }
                        if (finalBook.chapters.isEmpty()) {
                            String msg = finalBook.hasDrm
                                    ? "Este EPUB est\u00e1 protegido por DRM e n\u00e3o pode ser aberto."
                                    : "Nenhum cap\u00edtulo leg\u00edvel encontrado neste EPUB.";
                            finalBook.close();
                            textContentView.setText(msg);
                            return;
                        }
                        if (finalBook.hasDrm) {
                            Toast.makeText(ReaderActivity.this, "Aviso: EPUB pode conter conte\u00fado protegido por DRM.", Toast.LENGTH_LONG).show();
                        }
                        epubBook = finalBook;
                        if (finalBook.title != null && finalBook.title.length() > 0) {
                            docTitle = finalBook.title;
                            if (overlayTitleTv != null) {
                                overlayTitleTv.setText(docTitle);
                            }
                        }
                        if (pageSeekBar != null) {
                            pageSeekBar.setMax(Math.max(0, finalBook.chapters.size() - 1));
                        }
                        int savedChapter = Prefs.getReadPosition(ReaderActivity.this, docPath);
                        int savedScroll = Prefs.getEpubScroll(ReaderActivity.this, docPath);
                        goToChapter(savedChapter, savedScroll);
                    }
                });
            }
        }).start();
    }

    private void goToChapter(int index, final int targetScrollY) {
        if (epubBook == null || epubBook.chapters.isEmpty()) return;
        int maxIdx = epubBook.chapters.size() - 1;
        if (index < 0) index = 0;
        if (index > maxIdx) index = maxIdx;
        currentChapter = index;
        final int gen = ++epubLoadGen;
        final EpubBook bookRef = epubBook;
        final EpubBook.Chapter chapter = bookRef.chapters.get(currentChapter);

        updateOverlayLabels();
        if (epubInlineNav != null) {
            epubInlineNav.setVisibility(View.VISIBLE);
            epubInlinePrevBtn.setEnabled(currentChapter > 0);
            epubInlineNextBtn.setEnabled(currentChapter < maxIdx);
        }
        Prefs.saveReadProgress(this, docPath, docTitle, docType, currentChapter);
        Prefs.saveEpubScroll(this, docPath, targetScrollY);

        if (epubChapterHeader != null) {
            epubChapterHeader.setText((currentChapter + 1) + "/" + bookRef.chapters.size() + "  \u00b7  " + chapter.title);
        }

        DisplayMetrics dm = getResources().getDisplayMetrics();
        final int maxImgW = Math.max(200, dm.widthPixels - UiHelper.dp(this, 56));

        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Bitmap> newBitmaps = new ArrayList<Bitmap>();
                String cleanedHtml;
                try {
                    cleanedHtml = bookRef.readChapterHtml(chapter.index);
                } catch (Exception e) {
                    cleanedHtml = "<p>Erro ao ler cap\u00edtulo: " + e.getMessage() + "</p>";
                }
                final String baseDir = EpubBook.parentDir(chapter.entryPath);
                Html.ImageGetter imageGetter = new Html.ImageGetter() {
                    @Override
                    public Drawable getDrawable(String source) {
                        if (source == null || source.trim().length() == 0) return null;
                        String lower = source.trim().toLowerCase();
                        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("data:")) {
                            return null;
                        }
                        try {
                            String imgPath = EpubBook.resolvePath(baseDir, source);
                            byte[] imgBytes = bookRef.readEntryBytes(imgPath, EpubBook.DEFAULT_MAX_IMAGE_BYTES);
                            BitmapFactory.Options bounds = new BitmapFactory.Options();
                            bounds.inJustDecodeBounds = true;
                            BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.length, bounds);
                            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

                            int sample = 1;
                            while ((bounds.outWidth / (sample * 2)) >= maxImgW) {
                                sample *= 2;
                            }
                            BitmapFactory.Options loadOpts = new BitmapFactory.Options();
                            loadOpts.inSampleSize = sample;
                            loadOpts.inPreferredConfig = Bitmap.Config.RGB_565;
                            Bitmap bmp = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.length, loadOpts);
                            if (bmp == null) return null;

                            newBitmaps.add(bmp);
                            int drawW = bmp.getWidth();
                            int drawH = bmp.getHeight();
                            if (drawW > maxImgW) {
                                float scale = (float) maxImgW / (float) drawW;
                                drawW = maxImgW;
                                drawH = Math.max(1, Math.round(drawH * scale));
                            }
                            BitmapDrawable drawable = new BitmapDrawable(getResources(), bmp);
                            drawable.setBounds(0, 0, drawW, drawH);
                            return drawable;
                        } catch (Exception e) {
                            return null;
                        }
                    }
                };

                CharSequence parsed = Html.fromHtml(cleanedHtml, imageGetter, null);
                int end = parsed.length();
                while (end > 0 && Character.isWhitespace(parsed.charAt(end - 1))) {
                    end--;
                }
                final CharSequence display = (end < parsed.length()) ? parsed.subSequence(0, end) : parsed;

                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || gen != epubLoadGen) {
                            recycleBitmaps(newBitmaps);
                            return;
                        }
                        List<Bitmap> oldBitmaps = new ArrayList<Bitmap>(epubBitmaps);
                        epubBitmaps.clear();
                        epubBitmaps.addAll(newBitmaps);
                        textContentView.setText(display);
                        recycleBitmaps(oldBitmaps);
                        textScrollView.post(new Runnable() {
                            @Override
                            public void run() {
                                textScrollView.scrollTo(0, Math.max(0, targetScrollY));
                            }
                        });
                    }
                });
            }
        }).start();
    }

    private void showEpubTocDialog() {
        if (epubBook == null || epubBook.chapters.isEmpty()) return;
        int n = epubBook.chapters.size();
        String[] labels = new String[n];
        for (int i = 0; i < n; i++) {
            labels[i] = (i + 1) + ". " + epubBook.chapters.get(i).title;
        }
        new AlertDialog.Builder(this)
                .setTitle("Sum\u00e1rio")
                .setSingleChoiceItems(labels, currentChapter, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        goToChapter(which, 0);
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void recycleBitmaps(List<Bitmap> list) {
        for (int i = 0; i < list.size(); i++) {
            Bitmap b = list.get(i);
            if (b != null && !b.isRecycled()) {
                b.recycle();
            }
        }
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
        if (MediaScannerUtil.TYPE_BBOOK.equals(docType) || MediaScannerUtil.TYPE_CBZ.equals(docType)) {
            Prefs.saveReadProgress(this, docPath, docTitle, docType, currentPage);
        } else if (MediaScannerUtil.TYPE_EPUB.equals(docType)) {
            Prefs.saveReadProgress(this, docPath, docTitle, docType, currentChapter);
            if (textScrollView != null) {
                currentScrollY = textScrollView.getScrollY();
                Prefs.saveEpubScroll(this, docPath, currentScrollY);
            }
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
        recycleBitmaps(epubBitmaps);
        epubBitmaps.clear();
        if (epubBook != null) {
            epubBook.close();
            epubBook = null;
        }
        if (comicBook != null) {
            comicBook.close();
            comicBook = null;
        }
        super.onDestroy();
    }
}
