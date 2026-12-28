package com.pitter.benchlauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Screen 2: Offline Media Hub with 4 centered rounded-square cards (Leitura, Videos, Imagens, TV Digital). */
public class FileHubActivity extends Activity {
    private TopBarView topBar;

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
                "FILE",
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
                        UiHelper.showHomeSettingsDialog(FileHubActivity.this, null);
                    }
                });
        root.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 60)));

        View divider = new View(this);
        divider.setBackgroundColor(0xFF222D3D);
        root.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiHelper.dp(this, 1)));

        LinearLayout centerRow = new LinearLayout(this);
        centerRow.setOrientation(LinearLayout.HORIZONTAL);
        centerRow.setGravity(Gravity.CENTER);

        int cardW = UiHelper.dp(this, 166);
        int cardH = UiHelper.dp(this, 192);
        int gap = UiHelper.dp(this, 14);

        LinearLayout readCard = buildCard(VectorIconView.ICON_READ, UiHelper.ACCENT_BLUE, "Leitura", "EPUB, Mang\u00e1 e PDF");
        readCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(FileHubActivity.this, ReadingListActivity.class));
            }
        });

        LinearLayout videoCard = buildCard(VectorIconView.ICON_VIDEO, UiHelper.ACCENT_ORANGE, "V\u00eddeos", "MP4 e MKV");
        videoCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(FileHubActivity.this, VideoListActivity.class));
            }
        });

        LinearLayout imageCard = buildCard(VectorIconView.ICON_IMAGE, UiHelper.ACCENT_EMERALD, "Imagens", "Galeria Offline");
        imageCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(FileHubActivity.this, ImageListActivity.class));
            }
        });

        LinearLayout tvCard = buildCard(VectorIconView.ICON_TV, UiHelper.ACCENT_VIOLET, "TV Digital", "Sinal ISDB-T");
        tvCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UiHelper.openDigitalTv(FileHubActivity.this);
            }
        });

        LinearLayout[] cards = new LinearLayout[] { readCard, videoCard, imageCard, tvCard };
        for (int i = 0; i < cards.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, cardH);
            if (i > 0) lp.leftMargin = gap;
            centerRow.addView(cards[i], lp);
        }

        root.addView(centerRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private LinearLayout buildCard(int iconType, int accentColor, String title, String subtitle) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setClickable(true);
        card.setFocusable(true);
        UiHelper.applyCardBackground(card, this, UiHelper.BG_CARD, UiHelper.BG_CARD_PRESSED, UiHelper.BORDER_CARD, 2, 20);
        int pad = UiHelper.dp(this, 12);
        card.setPadding(pad, pad, pad, pad);

        VectorIconView icon = new VectorIconView(this, iconType, UiHelper.TEXT_PRIMARY, accentColor);
        int iconSz = UiHelper.dp(this, 76);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSz, iconSz);
        iconLp.bottomMargin = UiHelper.dp(this, 12);
        card.addView(icon, iconLp);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(UiHelper.TEXT_PRIMARY);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        titleTv.getPaint().setFakeBoldText(true);
        titleTv.setGravity(Gravity.CENTER);
        card.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText(subtitle);
        subTv.setTextColor(UiHelper.TEXT_MUTED);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        subTv.setGravity(Gravity.CENTER);
        subTv.setPadding(0, UiHelper.dp(this, 4), 0, 0);
        card.addView(subTv);

        return card;
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);
        topBar.register();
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
