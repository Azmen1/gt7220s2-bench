package com.pitter.benchlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.util.StateSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** UI helpers, drawables, brightness/volume control, and settings dialogs (API 15). */
public final class UiHelper {
    public static final int BG_DARK = 0xFF0D1218;
    public static final int BG_CARD = 0xFF161E29;
    public static final int BG_CARD_PRESSED = 0xFF203044;
    public static final int BORDER_CARD = 0xFF2B3A4F;
    public static final int TEXT_PRIMARY = 0xFFF1F5F9;
    public static final int TEXT_MUTED = 0xFF9FB0C4;
    public static final int ACCENT_BLUE = 0xFF38BDF8;
    public static final int ACCENT_GREEN = 0xFF22C55E;
    public static final int ACCENT_RED = 0xFFEF4444;
    public static final int ACCENT_ORANGE = 0xFFFB923C;
    public static final int ACCENT_EMERALD = 0xFF4ADE80;
    public static final int ACCENT_VIOLET = 0xFFA78BFA;

    private UiHelper() {}

    public static int dp(Context ctx, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable makeRoundBox(int fillColor, int strokeColor, int strokeDp, int radiusDp, Context ctx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeDp > 0) {
            d.setStroke(dp(ctx, strokeDp), strokeColor);
        }
        return d;
    }

    @SuppressWarnings("deprecation")
    public static void applyCardBackground(View view, Context ctx, int fill, int pressed, int stroke, int strokeDp, int radiusDp) {
        GradientDrawable normal = makeRoundBox(fill, stroke, strokeDp, radiusDp, ctx);
        GradientDrawable down = makeRoundBox(pressed, ACCENT_BLUE, strokeDp, radiusDp, ctx);
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[] { android.R.attr.state_pressed }, down);
        sld.addState(StateSet.WILD_CARD, normal);
        view.setBackgroundDrawable(sld);
    }

    @SuppressWarnings("deprecation")
    public static void applyCircleBackground(View view, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        view.setBackgroundDrawable(d);
    }

    public static void applyBrightness(Activity activity) {
        float val = Prefs.getBrightness(activity);
        WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
        lp.screenBrightness = val;
        activity.getWindow().setAttributes(lp);
    }

    public static void setTemporaryWindowBrightness(Activity activity, float brightness) {
        WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
        lp.screenBrightness = brightness;
        activity.getWindow().setAttributes(lp);
    }

    public static void applyScreenRotation(Activity activity, boolean allowPortrait) {
        int mode = Prefs.getRotationMode(activity);
        if (mode == Prefs.ROTATION_REVERSE_180) {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE);
        } else if (mode == Prefs.ROTATION_NORMAL) {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } else {
            activity.setRequestedOrientation(allowPortrait
                    ? ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
    }

    public static void applySystemBarHide(final Activity activity) {
        final View decor = activity.getWindow().getDecorView();
        final int flags = View.SYSTEM_UI_FLAG_LOW_PROFILE | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
        decor.setSystemUiVisibility(flags);
        decor.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
            @Override
            public void onSystemUiVisibilityChange(int visibility) {
                if ((visibility & View.SYSTEM_UI_FLAG_LOW_PROFILE) == 0) {
                    new Handler().postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (!activity.isFinishing()) {
                                decor.setSystemUiVisibility(flags);
                            }
                        }
                    }, 2500);
                }
            }
        });
    }

    public static String rotationLabel(int mode) {
        if (mode == Prefs.ROTATION_REVERSE_180) return "Invertida 180\u00b0";
        if (mode == Prefs.ROTATION_NORMAL) return "Normal";
        return "Autom\u00e1tica (Sensor)";
    }

    public static void openAndroidSettings(Context ctx) {
        try {
            Intent intent = new Intent(Settings.ACTION_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(ctx, "Configurações indisponíveis", Toast.LENGTH_SHORT).show();
        }
    }

    public static void openDigitalTv(Context ctx) {
        try {
            Intent intent = new Intent();
            intent.setClassName("com.telechips.android.isdbt", "com.telechips.android.isdbt.SampleISDBTPlayer");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Exception e) {
            Intent fallback = ctx.getPackageManager().getLaunchIntentForPackage("com.telechips.android.isdbt");
            if (fallback != null) {
                ctx.startActivity(fallback);
            } else {
                Toast.makeText(ctx, "App de TV Digital não encontrado", Toast.LENGTH_SHORT).show();
            }
        }
    }

    public static FrameLayout createOverlayCornerButton(
            Context ctx,
            int iconType,
            boolean alignRight,
            View.OnClickListener listener) {
        FrameLayout hitZone = new FrameLayout(ctx);
        hitZone.setClickable(true);
        hitZone.setFocusable(true);
        int outerPad = dp(ctx, 12);
        int innerPad = dp(ctx, 22);
        if (alignRight) {
            hitZone.setPadding(innerPad, outerPad, outerPad, innerPad);
        } else {
            hitZone.setPadding(outerPad, outerPad, innerPad, innerPad);
        }

        LinearLayout visualBox = new LinearLayout(ctx);
        visualBox.setGravity(Gravity.CENTER);
        visualBox.setDuplicateParentStateEnabled(true);
        applyCardBackground(visualBox, ctx, 0xCC161E29, 0xFF2563EB, BORDER_CARD, 1, 12);
        int iconSz = dp(ctx, 26);
        visualBox.addView(new VectorIconView(ctx, iconType, 0xFFFFFFFF, ACCENT_BLUE),
                new LinearLayout.LayoutParams(iconSz, iconSz));

        int visualSz = dp(ctx, 54);
        hitZone.addView(visualBox, new FrameLayout.LayoutParams(visualSz, visualSz, Gravity.CENTER));
        hitZone.setOnClickListener(listener);
        return hitZone;
    }

    public static void showHomeSettingsDialog(final Activity activity, final Runnable onIpChanged) {
        showHomeSettingsDialog(activity, false, onIpChanged);
    }

    public static void showHomeSettingsDialog(final Activity activity, final boolean allowPortrait, final Runnable onIpChanged) {
        LinearLayout root = createDialogContainer(activity);

        addSectionTitle(activity, root, "Servidor PC (Bancada)");

        LinearLayout addrRow = new LinearLayout(activity);
        addrRow.setOrientation(LinearLayout.HORIZONTAL);
        final EditText ipInput = new EditText(activity);
        ipInput.setText(Prefs.getPcIp(activity));
        ipInput.setHint("IP do PC");
        ipInput.setTextColor(Color.WHITE);
        ipInput.setSingleLine(true);
        LinearLayout.LayoutParams ipLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f);
        addrRow.addView(ipInput, ipLp);

        final EditText portInput = new EditText(activity);
        portInput.setText(String.valueOf(Prefs.getPcPort(activity)));
        portInput.setHint("Porta");
        portInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        portInput.setTextColor(Color.WHITE);
        portInput.setSingleLine(true);
        LinearLayout.LayoutParams portLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        portLp.leftMargin = dp(activity, 8);
        addrRow.addView(portInput, portLp);
        root.addView(addrRow);

        addBrightnessSeekBar(activity, root);

        final Button rotBtn = new Button(activity);
        rotBtn.setText("Rota\u00e7\u00e3o da tela: " + rotationLabel(Prefs.getRotationMode(activity)));
        LinearLayout.LayoutParams rotLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rotLp.topMargin = dp(activity, 10);
        root.addView(rotBtn, rotLp);

        rotBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String[] modes = new String[] {
                        "Autom\u00e1tica (Sensor)",
                        "Invertida 180\u00b0 (cabo embaixo)",
                        "Normal (padr\u00e3o)"
                };
                int cur = Prefs.getRotationMode(activity);
                new AlertDialog.Builder(activity)
                        .setTitle("Rota\u00e7\u00e3o da tela")
                        .setSingleChoiceItems(modes, cur, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                Prefs.setRotationMode(activity, which);
                                rotBtn.setText("Rota\u00e7\u00e3o da tela: " + rotationLabel(which));
                                applyScreenRotation(activity, allowPortrait);
                                d.dismiss();
                            }
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
            }
        });

        Button androidSettingsBtn = new Button(activity);
        androidSettingsBtn.setText("Abrir Configurações do Android (Wi-Fi / Som)");
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = dp(activity, 12);
        root.addView(androidSettingsBtn, btnLp);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Configurações")
                .setView(root)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        int port = 8765;
                        try {
                            port = Integer.parseInt(portInput.getText().toString().trim());
                        } catch (Exception ignored) {}
                        Prefs.setPcAddress(activity, ipInput.getText().toString(), port);
                        if (onIpChanged != null) {
                            onIpChanged.run();
                        }
                    }
                })
                .setNegativeButton("Fechar", null)
                .create();

        androidSettingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                openAndroidSettings(activity);
            }
        });

        dialog.show();
    }

    public static void showReadingSettingsDialog(final Activity activity, final boolean showFontSize, final Runnable onStyleChanged) {
        showReadingSettingsDialog(activity, showFontSize, false, onStyleChanged);
    }

    public static void showReadingSettingsDialog(final Activity activity, final boolean showFontSize, final boolean showMangaMode, final Runnable onStyleChanged) {
        LinearLayout root = createDialogContainer(activity);

        final CheckBox darkBox = new CheckBox(activity);
        darkBox.setText("Modo Escuro");
        darkBox.setTextColor(Color.WHITE);
        darkBox.setChecked(Prefs.isReadDark(activity));
        root.addView(darkBox);

        final CheckBox sepiaBox = new CheckBox(activity);
        sepiaBox.setText("Modo Leitura (filtro quente / sépia)");
        sepiaBox.setTextColor(Color.WHITE);
        sepiaBox.setChecked(Prefs.isReadSepia(activity));
        root.addView(sepiaBox);

        darkBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setReadDark(activity, darkBox.isChecked());
                if (onStyleChanged != null) onStyleChanged.run();
            }
        });
        sepiaBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setReadSepia(activity, sepiaBox.isChecked());
                if (onStyleChanged != null) onStyleChanged.run();
            }
        });

        if (showMangaMode) {
            final CheckBox rtlBox = new CheckBox(activity);
            rtlBox.setText("Modo Mang\u00e1 (Direita \u2192 Esquerda)");
            rtlBox.setTextColor(Color.WHITE);
            rtlBox.setChecked(Prefs.isMangaRtl(activity));
            root.addView(rtlBox);
            rtlBox.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Prefs.setMangaRtl(activity, rtlBox.isChecked());
                    if (onStyleChanged != null) onStyleChanged.run();
                }
            });
        }

        addBrightnessSeekBar(activity, root);

        if (showFontSize) {
            addSectionTitle(activity, root, "Tamanho do texto");
            LinearLayout fontRow = new LinearLayout(activity);
            fontRow.setOrientation(LinearLayout.HORIZONTAL);
            fontRow.setGravity(Gravity.CENTER_VERTICAL);

            Button minusBtn = new Button(activity);
            minusBtn.setText("A-");
            final TextView sizeTv = new TextView(activity);
            sizeTv.setText(Prefs.getReadFontSp(activity) + " sp");
            sizeTv.setTextColor(Color.WHITE);
            sizeTv.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
            Button plusBtn = new Button(activity);
            plusBtn.setText("A+");

            minusBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int next = Prefs.getReadFontSp(activity) - 2;
                    Prefs.setReadFontSp(activity, next);
                    sizeTv.setText(Prefs.getReadFontSp(activity) + " sp");
                    if (onStyleChanged != null) onStyleChanged.run();
                }
            });
            plusBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int next = Prefs.getReadFontSp(activity) + 2;
                    Prefs.setReadFontSp(activity, next);
                    sizeTv.setText(Prefs.getReadFontSp(activity) + " sp");
                    if (onStyleChanged != null) onStyleChanged.run();
                }
            });

            fontRow.addView(minusBtn);
            fontRow.addView(sizeTv);
            fontRow.addView(plusBtn);
            root.addView(fontRow);
        }

        new AlertDialog.Builder(activity)
                .setTitle("Configurar Leitura")
                .setView(root)
                .setPositiveButton("OK", null)
                .show();
    }

    public static void showVideoSettingsDialog(final Activity activity) {
        LinearLayout root = createDialogContainer(activity);

        final AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            final int maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            final int curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            final TextView volLabel = addSectionTitle(activity, root,
                    "Volume: " + Math.round((curVol * 100f) / Math.max(1, maxVol)) + "%");

            SeekBar volBar = new SeekBar(activity);
            volBar.setMax(maxVol);
            volBar.setProgress(curVol);
            volBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser) {
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
                        volLabel.setText("Volume: " + Math.round((progress * 100f) / Math.max(1, maxVol)) + "%");
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            root.addView(volBar);
        }

        addBrightnessSeekBar(activity, root);

        new AlertDialog.Builder(activity)
                .setTitle("Áudio e Tela")
                .setView(root)
                .setPositiveButton("OK", null)
                .show();
    }

    private static LinearLayout createDialogContainer(Context ctx) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(ctx, 14);
        root.setPadding(p, p, p, p);
        return root;
    }

    private static TextView addSectionTitle(Context ctx, LinearLayout root, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(ACCENT_BLUE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 8);
        lp.bottomMargin = dp(ctx, 4);
        root.addView(tv, lp);
        return tv;
    }

    private static void addBrightnessSeekBar(final Activity activity, LinearLayout root) {
        float saved = Prefs.getBrightness(activity);
        int initialPct = saved < 0f ? 75 : Math.round(saved * 100f);
        final TextView bLabel = addSectionTitle(activity, root,
                saved < 0f ? "Brilho da tela: Automático / Sistema" : "Brilho da tela: " + initialPct + "%");

        SeekBar brightBar = new SeekBar(activity);
        brightBar.setMax(92); // maps 0..92 -> 8%..100%
        brightBar.setProgress(Math.max(0, Math.min(92, initialPct - 8)));
        brightBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    int pct = progress + 8;
                    float val = pct / 100.0f;
                    Prefs.setBrightness(activity, val);
                    setTemporaryWindowBrightness(activity, val);
                    bLabel.setText("Brilho da tela: " + pct + "%");
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(brightBar);
    }
}
