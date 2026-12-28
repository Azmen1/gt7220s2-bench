package com.pitter.benchlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Screen 2.1: Document/book picker with genre filter bar, long-press genre picker, Continue Reading, and theme gear. */
public class ReadingListActivity extends Activity {
    private TopBarView topBar;
    private LinearLayout rootLayout;
    private HorizontalScrollView genreBarScroll;
    private LinearLayout genreBarContainer;
    private View genreBarDivider;
    private LinearLayout listContainer;
    private List<MediaScannerUtil.MediaItem> allScannedItems = new ArrayList<MediaScannerUtil.MediaItem>();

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
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 60)));

        View divider = new View(this);
        divider.setBackgroundColor(0xFF222D3D);
        rootLayout.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 1)));

        genreBarScroll = new HorizontalScrollView(this);
        genreBarScroll.setHorizontalScrollBarEnabled(false);
        genreBarContainer = new LinearLayout(this);
        genreBarContainer.setOrientation(LinearLayout.HORIZONTAL);
        genreBarContainer.setGravity(Gravity.CENTER_VERTICAL);
        int gPadH = UiHelper.dp(this, 12);
        int gPadV = UiHelper.dp(this, 8);
        genreBarContainer.setPadding(gPadH, gPadV, gPadH, gPadV);
        genreBarScroll.addView(genreBarContainer, new HorizontalScrollView.LayoutParams(
                HorizontalScrollView.LayoutParams.WRAP_CONTENT, HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        rootLayout.addView(genreBarScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        genreBarDivider = new View(this);
        genreBarDivider.setBackgroundColor(0xFF222D3D);
        rootLayout.addView(genreBarDivider, new LinearLayout.LayoutParams(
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

        allScannedItems = MediaScannerUtil.scanReadingItems();

        if (allScannedItems.isEmpty()) {
            genreBarScroll.setVisibility(View.GONE);
            genreBarDivider.setVisibility(View.GONE);
            TextView emptyTv = new TextView(this);
            emptyTv.setText("Nenhum livro ou documento encontrado.\n\n"
                    + "Envie arquivos pelo PC com:\n"
                    + "python3 send_to_tablet.py livro.epub\n"
                    + "python3 send_to_tablet.py --manga volume.cbz\n"
                    + "python3 send_to_tablet.py --genre \"Filosofia\" livro.epub\n\n"
                    + "Ou copie arquivos (.pdf / .epub / .cbz / .txt) para:\n"
                    + "/mnt/sdcard/documents  ou  /mnt/ext_sd/PDFs");
            emptyTv.setTextColor(textMuted);
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(UiHelper.dp(this, 20), UiHelper.dp(this, 40), UiHelper.dp(this, 20), UiHelper.dp(this, 20));
            listContainer.addView(emptyTv);
            return;
        }

        // Compute genre counts case-insensitively while preserving display label
        TreeMap<String, String> canonicalGenre = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        TreeMap<String, Integer> genreCounts = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
        int uncategorizedCount = 0;
        for (int i = 0; i < allScannedItems.size(); i++) {
            String g = Prefs.resolveBookGenre(this, allScannedItems.get(i));
            if (g.length() == 0) {
                uncategorizedCount++;
            } else {
                if (!canonicalGenre.containsKey(g)) {
                    canonicalGenre.put(g, g);
                    genreCounts.put(g, 1);
                } else {
                    genreCounts.put(g, genreCounts.get(g) + 1);
                }
            }
        }

        String selectedGenre = Prefs.getSelectedReadingGenre(this);
        if (selectedGenre.length() > 0) {
            boolean validNone = Prefs.GENRE_NONE_SENTINEL.equals(selectedGenre) && uncategorizedCount > 0;
            boolean validGenre = !Prefs.GENRE_NONE_SENTINEL.equals(selectedGenre) && genreCounts.containsKey(selectedGenre);
            if (!validNone && !validGenre) {
                selectedGenre = "";
                Prefs.setSelectedReadingGenre(this, "");
            }
        }

        // Populate horizontal genre chip bar
        genreBarScroll.setVisibility(View.VISIBLE);
        genreBarDivider.setVisibility(View.VISIBLE);
        genreBarScroll.setBackgroundColor(dark ? (sepia ? 0xFF211A13 : 0xFF10161F) : (sepia ? 0xFFECE1C9 : 0xFFE2E8F0));
        genreBarDivider.setBackgroundColor(borderColor);
        genreBarContainer.removeAllViews();

        addGenreChip(
                "Todos (" + allScannedItems.size() + ")",
                "",
                selectedGenre.length() == 0,
                cardFill,
                cardPressed,
                borderColor,
                textPrimary);

        for (Map.Entry<String, Integer> entry : genreCounts.entrySet()) {
            String display = canonicalGenre.get(entry.getKey());
            int cnt = entry.getValue();
            boolean isActive = display.equalsIgnoreCase(selectedGenre);
            addGenreChip(
                    display + " (" + cnt + ")",
                    display,
                    isActive,
                    cardFill,
                    cardPressed,
                    borderColor,
                    textPrimary);
        }

        if (uncategorizedCount > 0) {
            addGenreChip(
                    "Sem g\u00eanero (" + uncategorizedCount + ")",
                    Prefs.GENRE_NONE_SENTINEL,
                    Prefs.GENRE_NONE_SENTINEL.equals(selectedGenre),
                    cardFill,
                    cardPressed,
                    borderColor,
                    textPrimary);
        }

        // Filter items for the selected genre
        List<MediaScannerUtil.MediaItem> filteredItems = new ArrayList<MediaScannerUtil.MediaItem>();
        for (int i = 0; i < allScannedItems.size(); i++) {
            MediaScannerUtil.MediaItem item = allScannedItems.get(i);
            if (selectedGenre.length() == 0) {
                filteredItems.add(item);
            } else if (Prefs.GENRE_NONE_SENTINEL.equals(selectedGenre)) {
                if (Prefs.resolveBookGenre(this, item).length() == 0) {
                    filteredItems.add(item);
                }
            } else {
                if (Prefs.resolveBookGenre(this, item).equalsIgnoreCase(selectedGenre)) {
                    filteredItems.add(item);
                }
            }
        }

        // Prominent "Continuar de onde parou" card (shown on "Todos" or when matching current filter)
        final String lastPath = Prefs.getLastReadPath(this);
        final String lastTitle = Prefs.getLastReadTitle(this);
        final String lastType = Prefs.getLastReadType(this);
        boolean showResume = lastPath.length() > 0 && new File(lastPath).exists();
        if (showResume && selectedGenre.length() > 0) {
            boolean matchesFilter = false;
            for (int i = 0; i < filteredItems.size(); i++) {
                if (lastPath.equals(filteredItems.get(i).path)) {
                    matchesFilter = true;
                    break;
                }
            }
            showResume = matchesFilter;
        }
        if (showResume) {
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
            String posInfo;
            if (MediaScannerUtil.TYPE_BBOOK.equals(lastType) || MediaScannerUtil.TYPE_CBZ.equals(lastType)) {
                posInfo = "P\u00e1g. " + (savedPos + 1);
            } else if (MediaScannerUtil.TYPE_EPUB.equals(lastType)) {
                posInfo = "Cap. " + (savedPos + 1);
            } else {
                posInfo = "Retomar posi\u00e7\u00e3o";
            }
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
            bannerLp.bottomMargin = UiHelper.dp(this, 8);
            listContainer.addView(resumeBanner, bannerLp);
        }

        TextView hintTv = new TextView(this);
        hintTv.setText("Segure em um livro para definir ou alterar o g\u00eanero.");
        hintTv.setTextColor(textMuted);
        hintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hintTv.setPadding(UiHelper.dp(this, 4), 0, UiHelper.dp(this, 4), UiHelper.dp(this, 8));
        listContainer.addView(hintTv);

        // 2-column grid of large icon cards with prominent titles
        int count = filteredItems.size();
        for (int i = 0; i < count; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = UiHelper.dp(this, 10);

            View leftCard = createBookCard(filteredItems.get(i), cardFill, cardPressed, borderColor, textPrimary, textMuted);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 104), 1f);
            leftLp.rightMargin = UiHelper.dp(this, 6);
            row.addView(leftCard, leftLp);

            if (i + 1 < count) {
                View rightCard = createBookCard(filteredItems.get(i + 1), cardFill, cardPressed, borderColor, textPrimary, textMuted);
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

    private void addGenreChip(
            String label,
            final String filterKey,
            boolean active,
            int cardFill,
            int cardPressed,
            int borderColor,
            int textPrimary) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        chip.setGravity(Gravity.CENTER);
        chip.getPaint().setFakeBoldText(true);
        chip.setSingleLine(true);
        int padH = UiHelper.dp(this, 14);
        chip.setPadding(padH, 0, padH, 0);
        chip.setClickable(true);
        chip.setFocusable(true);
        if (active) {
            chip.setTextColor(0xFF0D1218);
            UiHelper.applyCardBackground(chip, this, UiHelper.ACCENT_BLUE, 0xFF7DD3FC, UiHelper.ACCENT_BLUE, 1, 20);
        } else {
            chip.setTextColor(textPrimary);
            UiHelper.applyCardBackground(chip, this, cardFill, cardPressed, borderColor, 1, 20);
        }
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setSelectedReadingGenre(ReadingListActivity.this, filterKey);
                refreshList();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, UiHelper.dp(this, 40));
        lp.rightMargin = UiHelper.dp(this, 8);
        genreBarContainer.addView(chip, lp);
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

        int accent;
        if (MediaScannerUtil.TYPE_BBOOK.equals(item.type)) {
            accent = UiHelper.ACCENT_BLUE;
        } else if (MediaScannerUtil.TYPE_EPUB.equals(item.type)) {
            accent = UiHelper.ACCENT_VIOLET;
        } else if (MediaScannerUtil.TYPE_CBZ.equals(item.type)) {
            accent = 0xFFF43F5E;
        } else if (MediaScannerUtil.TYPE_TEXT.equals(item.type)) {
            accent = UiHelper.ACCENT_EMERALD;
        } else {
            accent = UiHelper.ACCENT_ORANGE;
        }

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
        String savedTag = "";
        if (savedPos > 0) {
            if (MediaScannerUtil.TYPE_BBOOK.equals(item.type) || MediaScannerUtil.TYPE_CBZ.equals(item.type)) {
                savedTag = " \u00b7 P\u00e1g " + (savedPos + 1);
            } else if (MediaScannerUtil.TYPE_EPUB.equals(item.type)) {
                savedTag = " \u00b7 Cap " + (savedPos + 1);
            }
        }

        String genre = Prefs.resolveBookGenre(this, item);
        String metaText = (genre.length() > 0 ? (genre + " \u00b7 ") : "")
                + item.storageLabel + " \u00b7 " + typeText + savedTag;

        TextView metaTv = new TextView(this);
        metaTv.setText(metaText);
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
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showGenrePickerDialog(item);
                return true;
            }
        });
        return card;
    }

    private void showGenrePickerDialog(final MediaScannerUtil.MediaItem item) {
        TreeMap<String, String> uniqueGenres = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; i < Prefs.DEFAULT_GENRES.length; i++) {
            uniqueGenres.put(Prefs.DEFAULT_GENRES[i], Prefs.DEFAULT_GENRES[i]);
        }
        List<String> custom = Prefs.getCustomGenres(this);
        for (int i = 0; i < custom.size(); i++) {
            String g = custom.get(i);
            if (!uniqueGenres.containsKey(g)) {
                uniqueGenres.put(g, g);
            }
        }
        for (int i = 0; i < allScannedItems.size(); i++) {
            String fg = allScannedItems.get(i).folderGenre;
            if (fg != null && fg.trim().length() > 0 && !uniqueGenres.containsKey(fg.trim())) {
                uniqueGenres.put(fg.trim(), fg.trim());
            }
        }

        List<String> sortedGenres = new ArrayList<String>(uniqueGenres.values());
        Collections.sort(sortedGenres, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return a.toLowerCase(Locale.getDefault()).compareTo(b.toLowerCase(Locale.getDefault()));
            }
        });

        final String[] choices = new String[sortedGenres.size() + 1];
        choices[0] = "Sem g\u00eanero";
        String current = Prefs.resolveBookGenre(this, item);
        int checkedIndex = 0;
        for (int i = 0; i < sortedGenres.size(); i++) {
            choices[i + 1] = sortedGenres.get(i);
            if (current.length() > 0 && sortedGenres.get(i).equalsIgnoreCase(current)) {
                checkedIndex = i + 1;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("G\u00eanero: " + item.title)
                .setSingleChoiceItems(choices, checkedIndex, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String chosen = (which == 0) ? "" : choices[which];
                        Prefs.setBookGenreOverride(ReadingListActivity.this, item.path, chosen);
                        dialog.dismiss();
                        Toast.makeText(
                                ReadingListActivity.this,
                                chosen.length() == 0 ? "G\u00eanero removido" : ("G\u00eanero: " + chosen),
                                Toast.LENGTH_SHORT).show();
                        refreshList();
                    }
                })
                .setNeutralButton("+ Novo g\u00eanero", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showNewGenreDialog(item);
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void showNewGenreDialog(final MediaScannerUtil.MediaItem item) {
        final EditText input = new EditText(this);
        input.setHint("Ex.: Suspense, Sci-Fi, Manga");
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        int pad = UiHelper.dp(this, 14);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(pad, pad, pad, pad);
        wrap.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Novo g\u00eanero")
                .setView(wrap)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String name = input.getText().toString().replace('\n', ' ').trim();
                        if (name.length() == 0) return;
                        Prefs.setBookGenreOverride(ReadingListActivity.this, item.path, name);
                        Toast.makeText(ReadingListActivity.this, "G\u00eanero: " + name, Toast.LENGTH_SHORT).show();
                        refreshList();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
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
