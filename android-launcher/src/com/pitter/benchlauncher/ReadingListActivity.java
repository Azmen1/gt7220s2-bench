package com.pitter.benchlauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

/** Screen 2.1: Document/book picker with prominent icons, titles, Continue Reading, and theme gear. */
public class ReadingListActivity extends Activity {
    private TopBarView topBar;
    private LinearLayout rootLayout;
    private LinearLayout listContainer;
    private TextView statusHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);

        topBar = new TopBarView(
                this,
                "Leitura",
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
                        UiHelper.showReadingSettingsDialog(ReadingListActivity.this, false, new Runnable() {
                            @Override
                            public void run() {
                                refreshList();
                            }
                        });
                    }
                });
        rootLayout.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 54)));

        View divider = new View(this);
        divider.setBackgroundColor(0xFF222D3D);
        rootLayout.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 1)));

        ScrollView scroll = new ScrollView(this);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        int pad = UiHelper.dp(this, 12);
        listContainer.setPadding(pad, pad, pad, pad);
        scroll.addView(listContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        rootLayout.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(rootLayout);
    }

    private void refreshList() {
        boolean dark = Prefs.isReadDark(this);
        boolean sepia = Prefs.isReadSepia(this);

        int bgColor;
        int cardFill;
        int cardPressed;
        int borderColor;
        int textPrimary;
        int textMuted;
        if (dark) {
            bgColor = sepia ? 0xFF1A1510 : UiHelper.BG_DARK;
            cardFill = sepia ? 0xFF261E16 : UiHelper.BG_CARD;
            cardPressed = sepia ? 0xFF362B20 : UiHelper.BG_CARD_PRESSED;
            borderColor = sepia ? 0xFF47392B : UiHelper.BORDER_CARD;
            textPrimary = sepia ? 0xFFF3E4CE : UiHelper.TEXT_PRIMARY;
            textMuted = sepia ? 0xFFB8A389 : UiHelper.TEXT_MUTED;
        } else {
            bgColor = sepia ? 0xFFF4ECD8 : 0xFFF1F5F9;
            cardFill = sepia ? 0xFFFAF3E3 : 0xFFFFFFFF;
            cardPressed = sepia ? 0xFFE8DCC2 : 0xFFE2E8F0;
            borderColor = sepia ? 0xFFD2C3A3 : 0xFFCBD5E1;
            textPrimary = sepia ? 0xFF2B2116 : 0xFF0F172A;
            textMuted = sepia ? 0xFF6B5944 : 0xFF475569;
        }

        rootLayout.setBackgroundColor(bgColor);
        listContainer.removeAllViews();

        // Prominent "Continuar de onde parou" card
        final String lastPath = Prefs.getLastReadPath(this);
        final String lastTitle = Prefs.getLastReadTitle(this);
        final String lastType = Prefs.getLastReadType(this);
        if (lastPath.length() > 0 && new File(lastPath).exists()) {
            final int savedPos = Prefs.getReadPosition(this, lastPath);
            LinearLayout resumeBanner = new LinearLayout(this);
            resumeBanner.setOrientation(LinearLayout.HORIZONTAL);
            resumeBanner.setGravity(Gravity.CENTER_VERTICAL);
            resumeBanner.setClickable(true);
            UiHelper.applyCardBackground(resumeBanner, this, 0xFF153448, 0xFF1E4C6B, UiHelper.ACCENT_BLUE, 2, 14);
            int bp = UiHelper.dp(this, 12);
            resumeBanner.setPadding(bp, bp, bp, bp);

            VectorIconView icon = new VectorIconView(this, VectorIconView.ICON_READ, 0xFFFFFFFF, UiHelper.ACCENT_BLUE);
            int isz = UiHelper.dp(this, 42);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(isz, isz);
            iLp.rightMargin = UiHelper.dp(this, 12);
            resumeBanner.addView(icon, iLp);

            LinearLayout txtCol = new LinearLayout(this);
            txtCol.setOrientation(LinearLayout.VERTICAL);
            TextView tag = new TextView(this);
            tag.setText("CONTINUAR DE ONDE PAROU");
            tag.setTextColor(UiHelper.ACCENT_BLUE);
            tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tag.getPaint().setFakeBoldText(true);
            txtCol.addView(tag);

            TextView name = new TextView(this);
            String posInfo = MediaScannerUtil.TYPE_BBOOK.equals(lastType)
                    ? ("P\u00e1g. " + (savedPos + 1))
                    : "Retomar posi\u00e7\u00e3o";
            name.setText(lastTitle + "  \u00b7  " + posInfo);
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            name.getPaint().setFakeBoldText(true);
            name.setSingleLine(true);
            txtCol.addView(name);

            resumeBanner.addView(txtCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView goTv = new TextView(this);
            goTv.setText("ABRIR \u25b6");
            goTv.setTextColor(UiHelper.ACCENT_BLUE);
            goTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            goTv.getPaint().setFakeBoldText(true);
            resumeBanner.addView(goTv);

            resumeBanner.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openItem(new MediaScannerUtil.MediaItem(lastTitle, lastPath, lastType, "", 0L, 0));
                }
            });

            LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bannerLp.bottomMargin = UiHelper.dp(this, 12);
            listContainer.addView(resumeBanner, bannerLp);
        }

        List<MediaScannerUtil.MediaItem> items = MediaScannerUtil.scanReadingItems();
        if (items.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("Nenhum livro ou documento encontrado.\n\n"
                    + "Envie arquivos pelo PC com:\n"
                    + "python3 send_to_tablet.py arquivo.pdf\n\n"
                    + "Ou copie arquivos (.pdf / .txt) para:\n"
                    + "/mnt/sdcard/documents  ou  /mnt/ext_sd/PDFs");
            emptyTv.setTextColor(textMuted);
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(UiHelper.dp(this, 20), UiHelper.dp(this, 40), UiHelper.dp(this, 20), UiHelper.dp(this, 20));
            listContainer.addView(emptyTv);
            return;
        }

        // 2-column grid of large icon cards with prominent titles
        int count = items.size();
        for (int i = 0; i < count; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = UiHelper.dp(this, 10);

            View leftCard = createBookCard(items.get(i), cardFill, cardPressed, borderColor, textPrimary, textMuted);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 104), 1f);
            leftLp.rightMargin = UiHelper.dp(this, 6);
            row.addView(leftCard, leftLp);

            if (i + 1 < count) {
                View rightCard = createBookCard(items.get(i + 1), cardFill, cardPressed, borderColor, textPrimary, textMuted);
                LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 104), 1f);
                rightLp.leftMargin = UiHelper.dp(this, 6);
                row.addView(rightCard, rightLp);
            } else {
                View spacer = new View(this);
                LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 104), 1f);
                spLp.leftMargin = UiHelper.dp(this, 6);
                row.addView(spacer, spLp);
            }

            listContainer.addView(row, rowLp);
        }
    }

    private View createBookCard(
            final MediaScannerUtil.MediaItem item,
            int cardFill,
            int cardPressed,
            int borderColor,
            int textPrimary,
            int textMuted) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);
        UiHelper.applyCardBackground(card, this, cardFill, cardPressed, borderColor, 1, 14);
        int pad = UiHelper.dp(this, 12);
        card.setPadding(pad, pad, pad, pad);

        int accent = MediaScannerUtil.TYPE_BBOOK.equals(item.type)
                ? UiHelper.ACCENT_BLUE
                : (MediaScannerUtil.TYPE_TEXT.equals(item.type) ? UiHelper.ACCENT_EMERALD : UiHelper.ACCENT_ORANGE);

        VectorIconView icon = new VectorIconView(this, VectorIconView.ICON_BOOK_DOC, textPrimary, accent);
        int iconSz = UiHelper.dp(this, 56);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(iconSz, iconSz);
        iLp.rightMargin = UiHelper.dp(this, 12);
        card.addView(icon, iLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextColor(textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        titleTv.getPaint().setFakeBoldText(true);
        titleTv.setMaxLines(2);
        info.addView(titleTv);

        String typeText = MediaScannerUtil.TYPE_BBOOK.equals(item.type)
                ? (item.pageCount + " p\u00e1ginas")
                : (item.type + " \u00b7 " + MediaScannerUtil.formatSize(item.sizeBytes));
        int savedPos = Prefs.getReadPosition(this, item.path);
        String savedTag = (savedPos > 0 && MediaScannerUtil.TYPE_BBOOK.equals(item.type))
                ? (" \u00b7 P\u00e1g " + (savedPos + 1))
                : "";

        TextView metaTv = new TextView(this);
        metaTv.setText(item.storageLabel + " \u00b7 " + typeText + savedTag);
        metaTv.setTextColor(textMuted);
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        metaTv.setPadding(0, UiHelper.dp(this, 4), 0, 0);
        info.addView(metaTv);

        card.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openItem(item);
            }
        });
        return card;
    }

    private void openItem(MediaScannerUtil.MediaItem item) {
        Intent intent = new Intent(this, ReaderActivity.class);
        intent.putExtra("path", item.path);
        intent.putExtra("title", item.title);
        intent.putExtra("type", item.type);
        startActivity(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);
        topBar.register();
        refreshList();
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
        topBar.unregister();
        super.onPause();
    }
}
