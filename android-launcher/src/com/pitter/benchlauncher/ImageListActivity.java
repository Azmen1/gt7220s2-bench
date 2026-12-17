package com.pitter.benchlauncher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Screen 2.3: Offline Image Gallery grid with lightweight thumbnail decoding. */
public class ImageListActivity extends Activity {
    private TopBarView topBar;
    private LinearLayout listContainer;
    private final Handler handler = new Handler();
    private final List<Bitmap> loadedThumbs = new ArrayList<Bitmap>();
    private List<MediaScannerUtil.MediaItem> imageItems = new ArrayList<MediaScannerUtil.MediaItem>();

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
                "Imagens",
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
                        UiHelper.showHomeSettingsDialog(ImageListActivity.this, null);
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

    private void refreshGrid() {
        recycleThumbs();
        listContainer.removeAllViews();
        imageItems = MediaScannerUtil.scanImageItems();

        if (imageItems.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("Nenhuma imagem encontrada.\n\n"
                    + "Envie fotos pelo PC com:\n"
                    + "python3 send_to_tablet.py imagem.jpg\n\n"
                    + "Ou copie arquivos (.jpg / .png) para:\n"
                    + "/mnt/sdcard/Pictures  ou  /mnt/ext_sd/Pictures");
            emptyTv.setTextColor(UiHelper.TEXT_MUTED);
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(UiHelper.dp(this, 20), UiHelper.dp(this, 40), UiHelper.dp(this, 20), UiHelper.dp(this, 20));
            listContainer.addView(emptyTv);
            return;
        }

        final String[] allPaths = new String[imageItems.size()];
        for (int i = 0; i < imageItems.size(); i++) {
            allPaths[i] = imageItems.get(i).path;
        }

        int count = imageItems.size();
        for (int i = 0; i < count; i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = UiHelper.dp(this, 10);

            for (int c = 0; c < 3; c++) {
                int idx = i + c;
                LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 154), 1f);
                if (c > 0) colLp.leftMargin = UiHelper.dp(this, 10);

                if (idx < count) {
                    row.addView(createImageCard(imageItems.get(idx), idx, allPaths), colLp);
                } else {
                    row.addView(new View(this), colLp);
                }
            }
            listContainer.addView(row, rowLp);
        }
    }

    private View createImageCard(final MediaScannerUtil.MediaItem item, final int index, final String[] allPaths) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);
        UiHelper.applyCardBackground(card, this, UiHelper.BG_CARD, UiHelper.BG_CARD_PRESSED, UiHelper.BORDER_CARD, 1, 14);
        int pad = UiHelper.dp(this, 8);
        card.setPadding(pad, pad, pad, pad);

        final ImageView thumbView = new ImageView(this);
        thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbView.setBackgroundColor(0xFF0B0F14);
        card.addView(thumbView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText(item.title);
        nameTv.setTextColor(UiHelper.TEXT_PRIMARY);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        nameTv.getPaint().setFakeBoldText(true);
        nameTv.setSingleLine(true);
        nameTv.setPadding(0, UiHelper.dp(this, 6), 0, 0);
        card.addView(nameTv);

        new Thread(new Runnable() {
            @Override
            public void run() {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(item.path, opts);
                int sample = 1;
                while ((opts.outWidth / (sample * 2)) >= 200 && (opts.outHeight / (sample * 2)) >= 200) {
                    sample *= 2;
                }
                BitmapFactory.Options loadOpts = new BitmapFactory.Options();
                loadOpts.inSampleSize = sample;
                loadOpts.inPreferredConfig = Bitmap.Config.RGB_565;
                final Bitmap bmp = BitmapFactory.decodeFile(item.path, loadOpts);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (bmp != null) {
                            loadedThumbs.add(bmp);
                            thumbView.setImageBitmap(bmp);
                        }
                    }
                });
            }
        }).start();

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(ImageListActivity.this, ImageViewerActivity.class);
                intent.putExtra("paths", allPaths);
                intent.putExtra("index", index);
                startActivity(intent);
            }
        });
        return card;
    }

    private void recycleThumbs() {
        for (int i = 0; i < loadedThumbs.size(); i++) {
            Bitmap b = loadedThumbs.get(i);
            if (b != null && !b.isRecycled()) {
                b.recycle();
            }
        }
        loadedThumbs.clear();
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);
        topBar.register();
        refreshGrid();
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

    @Override
    protected void onDestroy() {
        recycleThumbs();
        super.onDestroy();
    }
}
