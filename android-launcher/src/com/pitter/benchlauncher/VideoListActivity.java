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

/** Screen 2.2: Video picker with Continue Watching banner, large icons, and Volume/Brightness gear. */
public class VideoListActivity extends Activity {
    private TopBarView topBar;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiHelper.BG_DARK);

        topBar = new TopBarView(
                this,
                "V\u00eddeos",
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
                        UiHelper.showVideoSettingsDialog(VideoListActivity.this);
                    }
                });
        root.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 54)));

        View divider = new View(this);
        divider.setBackgroundColor(0xFF222D3D);
        root.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 1)));

        ScrollView scroll = new ScrollView(this);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        int pad = UiHelper.dp(this, 12);
        listContainer.setPadding(pad, pad, pad, pad);
        scroll.addView(listContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private void refreshList() {
        listContainer.removeAllViews();

        final String lastPath = Prefs.getLastVideoPath(this);
        final String lastTitle = Prefs.getLastVideoTitle(this);
        if (lastPath.length() > 0 && new File(lastPath).exists()) {
            int savedMs = Prefs.getVideoPosition(this, lastPath);
            LinearLayout resumeBanner = new LinearLayout(this);
            resumeBanner.setOrientation(LinearLayout.HORIZONTAL);
            resumeBanner.setGravity(Gravity.CENTER_VERTICAL);
            resumeBanner.setClickable(true);
            UiHelper.applyCardBackground(resumeBanner, this, 0xFF3B2414, 0xFF563218, UiHelper.ACCENT_ORANGE, 2, 14);
            int bp = UiHelper.dp(this, 12);
            resumeBanner.setPadding(bp, bp, bp, bp);

            VectorIconView icon = new VectorIconView(this, VectorIconView.ICON_PLAY_CIRCLE, 0xFFFFFFFF, UiHelper.ACCENT_ORANGE);
            int isz = UiHelper.dp(this, 42);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(isz, isz);
            iLp.rightMargin = UiHelper.dp(this, 12);
            resumeBanner.addView(icon, iLp);

            LinearLayout txtCol = new LinearLayout(this);
            txtCol.setOrientation(LinearLayout.VERTICAL);
            TextView tag = new TextView(this);
            tag.setText("CONTINUAR DE ONDE PAROU");
            tag.setTextColor(UiHelper.ACCENT_ORANGE);
            tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tag.getPaint().setFakeBoldText(true);
            txtCol.addView(tag);

            TextView name = new TextView(this);
            name.setText(lastTitle + "  \u00b7  " + MediaScannerUtil.formatTimeMs(savedMs));
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            name.getPaint().setFakeBoldText(true);
            name.setSingleLine(true);
            txtCol.addView(name);

            resumeBanner.addView(txtCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView goTv = new TextView(this);
            goTv.setText("ASSISTIR \u25b6");
            goTv.setTextColor(UiHelper.ACCENT_ORANGE);
            goTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            goTv.getPaint().setFakeBoldText(true);
            resumeBanner.addView(goTv);

            resumeBanner.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openVideo(new MediaScannerUtil.MediaItem(lastTitle, lastPath, "VIDEO", "", 0L, 0));
                }
            });

            LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bannerLp.bottomMargin = UiHelper.dp(this, 12);
            listContainer.addView(resumeBanner, bannerLp);
        }

        List<MediaScannerUtil.MediaItem> items = MediaScannerUtil.scanVideoItems();
        if (items.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("Nenhum v\u00eddeo encontrado.\n\n"
                    + "Envie v\u00eddeos pelo PC com:\n"
                    + "python3 send_to_tablet.py --convert filme.mkv\n\n"
                    + "Ou copie arquivos (.mp4 / .mkv) para:\n"
                    + "/mnt/sdcard/Movies  ou  /mnt/ext_sd/Videos");
            emptyTv.setTextColor(UiHelper.TEXT_MUTED);
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(UiHelper.dp(this, 20), UiHelper.dp(this, 40), UiHelper.dp(this, 20), UiHelper.dp(this, 20));
            listContainer.addView(emptyTv);
            return;
        }

        int count = items.size();
        for (int i = 0; i < count; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = UiHelper.dp(this, 10);

            View leftCard = createVideoCard(items.get(i));
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 104), 1f);
            leftLp.rightMargin = UiHelper.dp(this, 6);
            row.addView(leftCard, leftLp);

            if (i + 1 < count) {
                View rightCard = createVideoCard(items.get(i + 1));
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

    private View createVideoCard(final MediaScannerUtil.MediaItem item) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);
        UiHelper.applyCardBackground(card, this, UiHelper.BG_CARD, UiHelper.BG_CARD_PRESSED, UiHelper.BORDER_CARD, 1, 14);
        int pad = UiHelper.dp(this, 12);
        card.setPadding(pad, pad, pad, pad);

        VectorIconView icon = new VectorIconView(this, VectorIconView.ICON_PLAY_CIRCLE, UiHelper.TEXT_PRIMARY, UiHelper.ACCENT_ORANGE);
        int iconSz = UiHelper.dp(this, 56);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(iconSz, iconSz);
        iLp.rightMargin = UiHelper.dp(this, 12);
        card.addView(icon, iLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextColor(UiHelper.TEXT_PRIMARY);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        titleTv.getPaint().setFakeBoldText(true);
        titleTv.setMaxLines(2);
        info.addView(titleTv);

        File f = new File(item.path);
        int subCount = MediaScannerUtil.findSubtitlesForVideo(f).size();
        int audCount = MediaScannerUtil.findExtraAudioForVideo(f).size();
        int savedMs = Prefs.getVideoPosition(this, item.path);

        StringBuilder meta = new StringBuilder();
        meta.append(item.storageLabel).append(" \u00b7 ").append(MediaScannerUtil.formatSize(item.sizeBytes));
        if (savedMs > 5000) {
            meta.append(" \u00b7 ").append(MediaScannerUtil.formatTimeMs(savedMs));
        }
        if (subCount > 0) meta.append(" \u00b7 ").append(subCount).append(" leg");
        if (audCount > 0) meta.append(" \u00b7 ").append(audCount + 1).append(" \u00e1ud");

        TextView metaTv = new TextView(this);
        metaTv.setText(meta.toString());
        metaTv.setTextColor(UiHelper.TEXT_MUTED);
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        metaTv.setPadding(0, UiHelper.dp(this, 4), 0, 0);
        info.addView(metaTv);

        card.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openVideo(item);
            }
        });
        return card;
    }

    private void openVideo(MediaScannerUtil.MediaItem item) {
        Intent intent = new Intent(this, VideoPlayerActivity.class);
        intent.putExtra("path", item.path);
        intent.putExtra("title", item.title);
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
