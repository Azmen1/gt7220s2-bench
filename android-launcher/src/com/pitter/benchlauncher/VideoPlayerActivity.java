package com.pitter.benchlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Fullscreen Video Player with resume support, .srt subtitles, companion audio tracks,
 * Volume/Brightness gear, and double-tap pause + controls overlay.
 */
public class VideoPlayerActivity extends Activity {
    private String videoPath;
    private String videoTitle;

    private FrameLayout rootFrame;
    private VideoView videoView;
    private TextView subtitleView;
    private FrameLayout overlayLayer;
    private Button playPauseBtn;
    private Button audioBtn;
    private Button subBtn;
    private SeekBar timelineBar;
    private TextView timeLabel;

    private MediaPlayer videoMediaPlayer = null;
    private MediaPlayer extraAudioPlayer = null;
    private int activeAudioIndex = 0; // 0 = original track
    private List<MediaScannerUtil.TrackOption> extraAudioTracks = new ArrayList<MediaScannerUtil.TrackOption>();

    private List<MediaScannerUtil.TrackOption> subtitleTracks = new ArrayList<MediaScannerUtil.TrackOption>();
    private int activeSubIndex = 0; // 0 = disabled, 1..N = subtitleTracks
    private SrtParser activeSrt = null;

    private int durationMs = 0;
    private int lastSavedTick = 0;
    private boolean userSeeking = false;
    private boolean active = false;

    private final Handler handler = new Handler();
    private GestureDetector gestureDetector;

    private final Runnable tickTask = new Runnable() {
        @Override
        public void run() {
            if (!active || videoView == null) return;
            try {
                int pos = videoView.getCurrentPosition();
                if (durationMs <= 0) {
                    durationMs = videoView.getDuration();
                    if (durationMs > 0 && timelineBar != null) {
                        timelineBar.setMax(durationMs);
                    }
                }
                if (!userSeeking && timelineBar != null && durationMs > 0) {
                    timelineBar.setProgress(pos);
                    updateTimeText(pos, durationMs);
                }

                // Update subtitle text
                if (activeSrt != null && subtitleView != null) {
                    String line = activeSrt.getTextAt(pos);
                    if (line.length() > 0) {
                        subtitleView.setText(line);
                        subtitleView.setVisibility(View.VISIBLE);
                    } else {
                        subtitleView.setVisibility(View.GONE);
                    }
                }

                // Keep external audio synced within 350ms drift
                if (extraAudioPlayer != null && videoView.isPlaying()) {
                    try {
                        int aPos = extraAudioPlayer.getCurrentPosition();
                        if (Math.abs(aPos - pos) > 350) {
                            extraAudioPlayer.seekTo(pos);
                        }
                    } catch (Exception ignored) {}
                }

                if (videoView.isPlaying() && Math.abs(pos - lastSavedTick) >= 3000) {
                    lastSavedTick = pos;
                    Prefs.saveVideoProgress(VideoPlayerActivity.this, videoPath, videoTitle, pos);
                }
            } catch (Exception ignored) {}

            handler.postDelayed(this, 200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);

        videoPath = getIntent().getStringExtra("path");
        videoTitle = getIntent().getStringExtra("title");
        if (videoPath == null || !new File(videoPath).isFile()) {
            Toast.makeText(this, "V\u00eddeo n\u00e3o encontrado", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        if (videoTitle == null || videoTitle.length() == 0) {
            videoTitle = new File(videoPath).getName();
        }

        File vf = new File(videoPath);
        subtitleTracks = MediaScannerUtil.findSubtitlesForVideo(vf);
        extraAudioTracks = MediaScannerUtil.findExtraAudioForVideo(vf);

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(Color.BLACK);

        videoView = new VideoView(this);
        FrameLayout.LayoutParams vvLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        vvLp.gravity = Gravity.CENTER;
        rootFrame.addView(videoView, vvLp);

        // Subtitle view above bottom area
        subtitleView = new TextView(this);
        subtitleView.setTextColor(0xFFFFFFFF);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        subtitleView.getPaint().setFakeBoldText(true);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setBackgroundColor(0x99000000);
        int spH = UiHelper.dp(this, 10);
        int spV = UiHelper.dp(this, 4);
        subtitleView.setPadding(spH, spV, spH, spV);
        subtitleView.setVisibility(View.GONE);
        FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        subLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        subLp.bottomMargin = UiHelper.dp(this, 22);
        rootFrame.addView(subtitleView, subLp);

        if (!subtitleTracks.isEmpty()) {
            selectSubtitle(1, false);
        }

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                pausePlayback();
                showOverlay();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (overlayLayer != null && overlayLayer.getVisibility() == View.VISIBLE) {
                    resumePlayback();
                    return true;
                }
                return false;
            }
        });

        // Touch catcher between video/subtitles and overlay
        View touchCatcher = new View(this);
        touchCatcher.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
        });
        rootFrame.addView(touchCatcher, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        buildOverlay();
        setContentView(rootFrame);

        final int savedPos = Prefs.getVideoPosition(this, videoPath);
        videoView.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                videoMediaPlayer = mp;
                durationMs = videoView.getDuration();
                if (timelineBar != null && durationMs > 0) {
                    timelineBar.setMax(durationMs);
                }
                if (savedPos > 1000 && savedPos < durationMs - 2000) {
                    videoView.seekTo(savedPos);
                }
                applyAudioTrackState();
                videoView.start();
                updatePlayPauseLabel();
            }
        });

        videoView.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                Prefs.saveVideoProgress(VideoPlayerActivity.this, videoPath, videoTitle, 0);
                stopExtraAudio();
                showOverlay();
                updatePlayPauseLabel();
            }
        });

        videoView.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                Toast.makeText(VideoPlayerActivity.this,
                        "Formato n\u00e3o suportado direto. Converta com --convert no PC.",
                        Toast.LENGTH_LONG).show();
                showOverlay();
                return true;
            }
        });

        Prefs.saveVideoProgress(this, videoPath, videoTitle, savedPos);
        videoView.setVideoPath(videoPath);
        videoView.requestFocus();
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
        int iconSz = UiHelper.dp(this, 24);

        // Top-left: Back arrow button
        LinearLayout backBox = new LinearLayout(this);
        backBox.setGravity(Gravity.CENTER);
        UiHelper.applyCardBackground(backBox, this, 0xCC161E29, 0xFF2563EB, UiHelper.BORDER_CARD, 1, 12);
        VectorIconView backIcon = new VectorIconView(this, VectorIconView.ICON_BACK, 0xFFFFFFFF, UiHelper.ACCENT_BLUE);
        backBox.addView(backIcon, new LinearLayout.LayoutParams(iconSz, iconSz));
        backBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                savePositionNow();
                finish();
            }
        });
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        backLp.gravity = Gravity.TOP | Gravity.LEFT;
        backLp.leftMargin = margin;
        backLp.topMargin = margin;
        overlayLayer.addView(backBox, backLp);

        // Top-right: Gear button (Volume + Brightness)
        LinearLayout gearBox = new LinearLayout(this);
        gearBox.setGravity(Gravity.CENTER);
        UiHelper.applyCardBackground(gearBox, this, 0xCC161E29, 0xFF2563EB, UiHelper.BORDER_CARD, 1, 12);
        VectorIconView gearIcon = new VectorIconView(this, VectorIconView.ICON_GEAR, 0xFFFFFFFF, UiHelper.ACCENT_BLUE);
        gearBox.addView(gearIcon, new LinearLayout.LayoutParams(iconSz, iconSz));
        gearBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UiHelper.showVideoSettingsDialog(VideoPlayerActivity.this);
            }
        });
        FrameLayout.LayoutParams gearLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        gearLp.gravity = Gravity.TOP | Gravity.RIGHT;
        gearLp.rightMargin = margin;
        gearLp.topMargin = margin;
        overlayLayer.addView(gearBox, gearLp);

        // Bottom controls bar
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        UiHelper.applyCardBackground(bottomBar, this, 0xDD121821, 0xDD121821, UiHelper.BORDER_CARD, 1, 12);
        int bp = UiHelper.dp(this, 10);
        bottomBar.setPadding(bp, bp, bp, bp);

        // Top row of bottom bar: title + timeline
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(videoTitle);
        titleTv.setTextColor(UiHelper.TEXT_PRIMARY);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        titleTv.getPaint().setFakeBoldText(true);
        titleTv.setSingleLine(true);
        titleRow.addView(titleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        timeLabel = new TextView(this);
        timeLabel.setText("00:00 / 00:00");
        timeLabel.setTextColor(UiHelper.ACCENT_ORANGE);
        timeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        timeLabel.getPaint().setFakeBoldText(true);
        titleRow.addView(timeLabel);
        bottomBar.addView(titleRow);

        timelineBar = new SeekBar(this);
        timelineBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    updateTimeText(progress, durationMs);
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                userSeeking = true;
            }
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                userSeeking = false;
                seekAllTo(seekBar.getProgress());
            }
        });
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.topMargin = UiHelper.dp(this, 4);
        tbLp.bottomMargin = UiHelper.dp(this, 6);
        bottomBar.addView(timelineBar, tbLp);

        // Action row: Play/Pause, Audio track chooser, Subtitle chooser
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        playPauseBtn = new Button(this);
        playPauseBtn.setText("\u25b6 Continuar");
        playPauseBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (videoView.isPlaying()) {
                    pausePlayback();
                } else {
                    resumePlayback();
                }
            }
        });
        btnRow.addView(playPauseBtn);

        View spacer = new View(this);
        btnRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        audioBtn = new Button(this);
        audioBtn.setText("\u00c1udio");
        audioBtn.setVisibility(extraAudioTracks.isEmpty() ? View.GONE : View.VISIBLE);
        audioBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAudioChooser();
            }
        });
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        abLp.rightMargin = UiHelper.dp(this, 8);
        btnRow.addView(audioBtn, abLp);

        subBtn = new Button(this);
        subBtn.setText("Legenda");
        subBtn.setVisibility(subtitleTracks.isEmpty() ? View.GONE : View.VISIBLE);
        subBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSubtitleChooser();
            }
        });
        btnRow.addView(subBtn);

        bottomBar.addView(btnRow);

        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        botLp.gravity = Gravity.BOTTOM;
        botLp.leftMargin = margin;
        botLp.rightMargin = margin;
        botLp.bottomMargin = margin;
        overlayLayer.addView(bottomBar, botLp);

        rootFrame.addView(overlayLayer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        updateTrackButtonLabels();
    }

    private void showOverlay() {
        updatePlayPauseLabel();
        updateTrackButtonLabels();
        if (overlayLayer != null) {
            overlayLayer.setVisibility(View.VISIBLE);
        }
    }

    private void hideOverlay() {
        if (overlayLayer != null) {
            overlayLayer.setVisibility(View.GONE);
        }
    }

    private void pausePlayback() {
        try {
            if (videoView != null && videoView.isPlaying()) {
                videoView.pause();
            }
            if (extraAudioPlayer != null && extraAudioPlayer.isPlaying()) {
                extraAudioPlayer.pause();
            }
        } catch (Exception ignored) {}
        savePositionNow();
        updatePlayPauseLabel();
    }

    private void resumePlayback() {
        try {
            if (videoView != null && !videoView.isPlaying()) {
                videoView.start();
            }
            if (extraAudioPlayer != null) {
                extraAudioPlayer.seekTo(videoView.getCurrentPosition());
                extraAudioPlayer.start();
            }
        } catch (Exception ignored) {}
        hideOverlay();
        updatePlayPauseLabel();
    }

    private void seekAllTo(int posMs) {
        try {
            if (videoView != null) videoView.seekTo(posMs);
            if (extraAudioPlayer != null) extraAudioPlayer.seekTo(posMs);
        } catch (Exception ignored) {}
        savePositionNow();
    }

    private void updatePlayPauseLabel() {
        if (playPauseBtn != null && videoView != null) {
            playPauseBtn.setText(videoView.isPlaying() ? "\u23f8 Pausar" : "\u25b6 Continuar");
        }
    }

    private void updateTimeText(int posMs, int durMs) {
        if (timeLabel != null) {
            timeLabel.setText(MediaScannerUtil.formatTimeMs(posMs) + " / " + MediaScannerUtil.formatTimeMs(durMs));
        }
    }

    private void updateTrackButtonLabels() {
        if (audioBtn != null) {
            if (activeAudioIndex == 0 || activeAudioIndex > extraAudioTracks.size()) {
                audioBtn.setText("\u00c1udio: Padr\u00e3o");
            } else {
                audioBtn.setText("\u00c1udio: " + extraAudioTracks.get(activeAudioIndex - 1).label);
            }
        }
        if (subBtn != null) {
            if (activeSubIndex == 0 || activeSubIndex > subtitleTracks.size()) {
                subBtn.setText("Legenda: Off");
            } else {
                subBtn.setText("Legenda: " + subtitleTracks.get(activeSubIndex - 1).label);
            }
        }
    }

    private void showAudioChooser() {
        final String[] names = new String[extraAudioTracks.size() + 1];
        names[0] = "Original (do v\u00eddeo)";
        for (int i = 0; i < extraAudioTracks.size(); i++) {
            names[i + 1] = extraAudioTracks.get(i).label;
        }
        new AlertDialog.Builder(this)
                .setTitle("Trocar faixa de \u00e1udio")
                .setSingleChoiceItems(names, activeAudioIndex, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        activeAudioIndex = which;
                        applyAudioTrackState();
                        updateTrackButtonLabels();
                        dialog.dismiss();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showSubtitleChooser() {
        final String[] names = new String[subtitleTracks.size() + 1];
        names[0] = "Desativada";
        for (int i = 0; i < subtitleTracks.size(); i++) {
            names[i + 1] = subtitleTracks.get(i).label;
        }
        new AlertDialog.Builder(this)
                .setTitle("Trocar legenda")
                .setSingleChoiceItems(names, activeSubIndex, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        selectSubtitle(which, true);
                        dialog.dismiss();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void selectSubtitle(int index, boolean notify) {
        if (index <= 0 || index > subtitleTracks.size()) {
            activeSubIndex = 0;
            activeSrt = null;
            if (subtitleView != null) subtitleView.setVisibility(View.GONE);
        } else {
            activeSubIndex = index;
            MediaScannerUtil.TrackOption opt = subtitleTracks.get(index - 1);
            activeSrt = SrtParser.load(new File(opt.path));
            if (notify) {
                Toast.makeText(this, "Legenda: " + opt.label, Toast.LENGTH_SHORT).show();
            }
        }
        updateTrackButtonLabels();
    }

    private void applyAudioTrackState() {
        stopExtraAudio();
        if (activeAudioIndex <= 0 || activeAudioIndex > extraAudioTracks.size()) {
            if (videoMediaPlayer != null) {
                try { videoMediaPlayer.setVolume(1.0f, 1.0f); } catch (Exception ignored) {}
            }
            return;
        }

        if (videoMediaPlayer != null) {
            try { videoMediaPlayer.setVolume(0.0f, 0.0f); } catch (Exception ignored) {}
        }
        MediaScannerUtil.TrackOption opt = extraAudioTracks.get(activeAudioIndex - 1);
        try {
            extraAudioPlayer = new MediaPlayer();
            extraAudioPlayer.setDataSource(opt.path);
            extraAudioPlayer.prepare();
            int pos = videoView != null ? videoView.getCurrentPosition() : 0;
            extraAudioPlayer.seekTo(pos);
            if (videoView != null && videoView.isPlaying()) {
                extraAudioPlayer.start();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Erro na faixa de \u00e1udio: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            activeAudioIndex = 0;
            if (videoMediaPlayer != null) {
                try { videoMediaPlayer.setVolume(1.0f, 1.0f); } catch (Exception ignored) {}
            }
        }
    }

    private void stopExtraAudio() {
        if (extraAudioPlayer != null) {
            try {
                if (extraAudioPlayer.isPlaying()) extraAudioPlayer.stop();
                extraAudioPlayer.release();
            } catch (Exception ignored) {}
            extraAudioPlayer = null;
        }
    }

    private void savePositionNow() {
        if (videoView != null) {
            try {
                int pos = videoView.getCurrentPosition();
                if (pos > 0) {
                    Prefs.saveVideoProgress(this, videoPath, videoTitle, pos);
                }
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        active = true;
        UiHelper.applyScreenRotation(this, false);
        UiHelper.applyBrightness(this);
        UiHelper.applySystemBarHide(this);
        handler.removeCallbacks(tickTask);
        handler.post(tickTask);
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
        handler.removeCallbacks(tickTask);
        pausePlayback();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (overlayLayer != null && overlayLayer.getVisibility() == View.VISIBLE) {
            hideOverlay();
            resumePlayback();
            return;
        }
        savePositionNow();
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        stopExtraAudio();
        if (videoView != null) {
            try { videoView.stopPlayback(); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }
}
