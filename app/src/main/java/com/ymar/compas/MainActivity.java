package com.ymar.compas;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PointF;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.OutputStream;
import java.util.ArrayList;

public class MainActivity extends Activity {
    DrawingView view;
    View panel, panelLine, panelRect, panelCircle, panelAux, panelParallel, panelChamfer, panelTrimIntersect, panelStamp;
    View menu, menuBg, settingsScreen;
    EditText sizeIn, degIn, rectWIn, rectHIn, circleDiamIn, parDistIn, auxDistIn, auxDegIn, chamferSizeIn;
    TextView tvParMeasure, tvTrimInfo;
    SeekBar seekParDist, seekMagnet, seekChamfer, seekTrimSnap, seekTrimOffsetY;
    LinearLayout pAuxPar, pAuxAng;
    Button btnParLeft, btnParRight, btnParBoth;
    CheckBox cbFixCircle, cbChamferRound;
    Button btnCircleOk, btnCircleCancel;
    boolean inParallel = false;
    DrawingView.Line baseParallelLine = null;
    ArrayList<DrawingView.Line> previewLines = new ArrayList<>();
    float parDist = 30f;
    int parSide = 0;
    boolean parBoth = false;
    boolean ignoreParText = false;
    boolean ignoreSizeText = false;
    boolean ignoreCircleText = false;
    boolean ignoreChamferText = false;
    int trimSnap = 15;
    int trimOffsetY = 0;
    String pendingDXF = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        view = findViewById(R.id.drawView);
        panel = findViewById(R.id.panel);
        panelLine = findViewById(R.id.panelLine);
        panelRect = findViewById(R.id.panelRect);
        panelCircle = findViewById(R.id.panelCircle);
        panelAux = findViewById(R.id.panelAux);
        panelParallel = findViewById(R.id.panelParallel);
        panelChamfer = findViewById(R.id.panelChamfer);
        panelTrimIntersect = findViewById(R.id.panelTrimIntersect);
        panelStamp = findViewById(R.id.panelStamp);
        menu = findViewById(R.id.menu);
        menuBg = findViewById(R.id.menuBg);
        settingsScreen = findViewById(R.id.settingsScreen);
        sizeIn = findViewById(R.id.sizeIn);
        degIn = findViewById(R.id.degIn);
        rectWIn = findViewById(R.id.rectWIn);
        rectHIn = findViewById(R.id.rectHIn);
        circleDiamIn = findViewById(R.id.circleDiamIn);
        cbFixCircle = findViewById(R.id.cbFixCircle);
        btnCircleOk = findViewById(R.id.btnCircleOk);
        btnCircleCancel = findViewById(R.id.btnCircleCancel);
        chamferSizeIn = findViewById(R.id.chamferSizeIn);
        seekChamfer = findViewById(R.id.seekChamfer);
        cbChamferRound = findViewById(R.id.cbChamferRound);
        tvTrimInfo = findViewById(R.id.tvTrimInfo);
        seekTrimSnap = findViewById(R.id.seekTrimSnap);
        seekTrimOffsetY = findViewById(R.id.seekTrimOffsetY);
        parDistIn = findViewById(R.id.parDistIn);
        auxDistIn = findViewById(R.id.auxDistIn);
        auxDegIn = findViewById(R.id.auxDegIn);
        tvParMeasure = findViewById(R.id.tvParMeasure);
        seekParDist = findViewById(R.id.seekParDist);
        seekMagnet = findViewById(R.id.seekMagnet);
        pAuxPar = findViewById(R.id.pAuxPar);
        pAuxAng = findViewById(R.id.pAuxAng);
        btnParLeft = findViewById(R.id.btnParLeft);
        btnParRight = findViewById(R.id.btnParRight);
        btnParBoth = findViewById(R.id.btnParBoth);

        // Undo / Redo
        findViewById(R.id.btnUndo).setOnClickListener(v -> {
            if (!view.undo()) Toast.makeText(this, "Нечего отменять", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnRedo).setOnClickListener(v -> {
            if (!view.redo()) Toast.makeText(this, "Нечего возвращать", Toast.LENGTH_SHORT).show();
        });

        CheckBox cbStraight = findViewById(R.id.cbStraight);
        CheckBox cbContinue = findViewById(R.id.cbContinue);
        cbStraight.setOnCheckedChangeListener((b, c) -> view.setStraight(c));
        cbContinue.setOnCheckedChangeListener((b, c) -> view.setContinueMode(c));

        cbFixCircle.setOnCheckedChangeListener((b, c) -> {
            view.setCircleDiameterLocked(c);
            btnCircleOk.setEnabled(!c);
            btnCircleOk.setAlpha(c ? 0.3f : 1.0f);
            if (c) {
                try {
                    float d = Float.parseFloat(circleDiamIn.getText().toString());
                    view.setPendingCircleDiameter(d);
                    view.setPreviewCircleDiameter(d);
                } catch (Exception ignored) {
                }
                Toast.makeText(this, "Режим фиксации: тапайте по точкам", Toast.LENGTH_SHORT).show();
            } else {
                view.cancelPreviewCircle();
            }
        });
        btnCircleOk.setOnClickListener(v -> {
            if (view.hasPreviewCircle()) {
                view.commitPreviewCircle();
                if (!cbFixCircle.isChecked()) {
                    ignoreCircleText = true;
                    circleDiamIn.setText("");
                    ignoreCircleText = false;
                }
                Toast.makeText(this, "Круг зафиксирован", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Сначала нарисуйте круг", Toast.LENGTH_SHORT).show();
            }
        });
        btnCircleCancel.setOnClickListener(v -> {
            view.cancelPreviewCircle();
            ignoreCircleText = true;
            circleDiamIn.setText("");
            ignoreCircleText = false;
        });

        view.setChamferSize(10);
        view.setChamferRounded(true);
        seekChamfer.setProgress(10);
        chamferSizeIn.setText("10");
        cbChamferRound.setChecked(true);
        cbChamferRound.setOnCheckedChangeListener((b, c) -> {
            view.setChamferRounded(c);
            view.invalidate();
        });
        chamferSizeIn.addTextChangedListener(simpleWatcher(() -> {
            if (ignoreChamferText) return;
            try {
                float s = Float.parseFloat(chamferSizeIn.getText().toString());
                if (s < 1) s = 1;
                if (s > 100) s = 100;
                view.setChamferSize(s);
                seekChamfer.setProgress((int) s);
            } catch (Exception ignored) {
            }
        }));
        seekChamfer.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean f) {
                if (!f) return;
                int v = Math.max(1, p);
                view.setChamferSize(v);
                ignoreChamferText = true;
                chamferSizeIn.setText(String.valueOf(v));
                ignoreChamferText = false;
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        findViewById(R.id.btnChamferOk).setOnClickListener(v -> {
            if (view.getChamferSelectedCount() < 2) {
                Toast.makeText(this, "Выберите 2 линии", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean ok = view.applyChamfer();
            if (ok) {
                Toast.makeText(this, cbChamferRound.isChecked() ? "Скругление готово" : "Фаска готова", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Линии параллельны или размер слишком большой", Toast.LENGTH_SHORT).show();
            }
        });

        // Удалить по пересечению
        trimSnap = 15;
        trimOffsetY = 0;
        view.setTrimSnapRadius(trimSnap);
        view.setTrimTouchOffsetY(trimOffsetY);
        seekTrimSnap.setMax(99);
        seekTrimSnap.setProgress(trimSnap - 1);
        seekTrimOffsetY.setMax(100);
        seekTrimOffsetY.setProgress(50);
        updateTrimLabel();

        seekTrimSnap.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean f) {
                trimSnap = Math.max(1, Math.min(100, p + 1));
                view.setTrimSnapRadius(trimSnap);
                updateTrimLabel();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        seekTrimOffsetY.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean f) {
                trimOffsetY = p - 50;
                view.setTrimTouchOffsetY(trimOffsetY);
                updateTrimLabel();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });

        findViewById(R.id.btnStampClose).setOnClickListener(v -> {
            view.exitStampMode();
            panelStamp.setVisibility(View.GONE);
            panel.setVisibility(View.GONE);
            view.setTool(0);
        });

        findViewById(R.id.btnMenu).setOnClickListener(v -> {
            menu.setVisibility(View.VISIBLE);
            menuBg.setVisibility(View.VISIBLE);
            menu.animate().translationX(0).setDuration(250).start();
        });
        View.OnClickListener closeMenu = v -> menu.animate().translationX(-menu.getWidth()).setDuration(250)
                .withEndAction(() -> {
                    menu.setVisibility(View.INVISIBLE);
                    menuBg.setVisibility(View.GONE);
                }).start();
        findViewById(R.id.btnCloseMenu).setOnClickListener(closeMenu);
        menuBg.setOnClickListener(closeMenu);
        menu.post(() -> menu.setTranslationX(-menu.getWidth()));
        findViewById(R.id.btnHand).setOnClickListener(v -> {
            boolean hand = !view.isHandMode();
            view.setHandMode(hand);
            ((Button) v).setText(hand ? "Рука ВКЛ" : "Рука");
        });
        findViewById(R.id.btnNewDoc).setOnClickListener(v -> { view.clearAll(); closeMenu.onClick(v); hideAllPanels(); });
        findViewById(R.id.btnSave).setOnClickListener(v -> saveDXF());
        findViewById(R.id.btnClear).setOnClickListener(v -> { view.clearAll(); closeMenu.onClick(v); });
        findViewById(R.id.btnLine).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(1); });
        findViewById(R.id.btnRect).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(2); });
        findViewById(R.id.btnCircle).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(3); });
        findViewById(R.id.btnAux).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(4); });
        findViewById(R.id.btnChamfer).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(5); });
        findViewById(R.id.btnTrimIntersect).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(6); });
        findViewById(R.id.btnStamp).setOnClickListener(v -> {
            closeMenu.onClick(v);
            hideAllPanels();
            view.setTool(0);
            view.exitStampMode();
            Intent i = new Intent(this, StampActivity.class);
            startActivityForResult(i, 2001);
        });
        findViewById(R.id.btnSettings).setOnClickListener(v -> { closeMenu.onClick(v); settingsScreen.setVisibility(View.VISIBLE); });
        findViewById(R.id.btnBackSettings).setOnClickListener(v -> settingsScreen.setVisibility(View.GONE));
        Switch swMagnet = findViewById(R.id.switchMagnet);
        TextView txtMagnetValue = findViewById(R.id.txtMagnetValue);
        swMagnet.setOnCheckedChangeListener((b, c) -> view.setMagnetEnabled(c));
        seekMagnet.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean f) {
                int val = 10 + p;
                view.setMagnetRadius(val);
                txtMagnetValue.setText("Магнит: " + val + " px");
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        setupFolder(R.id.folder1, R.id.folder1Body);
        setupFolder(R.id.folder2, R.id.folder2Body);

        View header = findViewById(R.id.panelHeader);
        View btnClosePanel = findViewById(R.id.btnClosePanel);
        btnClosePanel.setOnClickListener(v -> { exitParallel(true, true); hideAllPanels(); view.setTool(0); view.clearChamferSelection(); view.exitStampMode(); });
        final float[] downY = new float[1];
        final float[] startTransY = new float[1];
        header.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { downY[0] = e.getRawY(); startTransY[0] = panel.getTranslationY(); return true; }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                float newY = startTransY[0] + (e.getRawY() - downY[0]);
                if (newY < 0) newY = 0;
                if (newY > panel.getHeight() - 40) newY = panel.getHeight() - 40;
                panel.setTranslationY(newY);
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                float cur = panel.getTranslationY();
                float h = panel.getHeight();
                if (cur > h * 0.5f) panel.animate().translationY(h - 40).setDuration(200).start();
                else panel.animate().translationY(0).setDuration(200).start();
                return true;
            }
            return true;
        });

        findViewById(R.id.btnAuxV).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_V); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxH).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_H); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxParallel).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_PARALLEL); pAuxPar.setVisibility(View.VISIBLE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxPerp).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_PERP); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxPointAngle).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_ANGLE); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.VISIBLE); });
        auxDistIn.addTextChangedListener(simpleWatcher(() -> {
            try {
                float d = Float.parseFloat(auxDistIn.getText().toString());
                view.setAuxDist(d);
                parDist = d;
            } catch (Exception ignored) {
            }
        }));
        auxDegIn.addTextChangedListener(simpleWatcher(() -> {
            try {
                view.setAuxAngle(Float.parseFloat(auxDegIn.getText().toString()));
            } catch (Exception ignored) {
            }
        }));

        btnParLeft.setOnClickListener(v -> setParSide(-1));
        btnParRight.setOnClickListener(v -> setParSide(1));
        btnParBoth.setOnClickListener(v -> setParSide(0));
        parDistIn.addTextChangedListener(simpleWatcher(() -> {
            if (ignoreParText) return;
            try {
                parDist = Float.parseFloat(parDistIn.getText().toString());
                seekParDist.setProgress((int) parDist);
                tvParMeasure.setText((int) parDist + " mm");
                updateParallelPreview();
            } catch (Exception ignored) {
            }
        }));
        seekParDist.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean f) {
                if (f) {
                    parDist = p;
                    ignoreParText = true;
                    parDistIn.setText(String.valueOf(p));
                    ignoreParText = false;
                    tvParMeasure.setText(p + " mm");
                    updateParallelPreview();
                }
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        findViewById(R.id.btnParOk).setOnClickListener(v -> exitParallel(false, false));
        findViewById(R.id.btnParCancel).setOnClickListener(v -> exitParallel(true, false));

        view.setOnActionListener(new DrawingView.OnActionListener() {
            @Override public void onLineDone(float len, float ang) {
                ignoreSizeText = true;
                sizeIn.setText(String.valueOf((int) len));
                degIn.setText(String.valueOf((int) ang));
                ignoreSizeText = false;
            }
            @Override public void onRectDone(float w, float h) {
                ignoreSizeText = true;
                rectWIn.setText(String.valueOf((int) w));
                rectHIn.setText(String.valueOf((int) h));
                ignoreSizeText = false;
            }
            @Override public void onCircleDone(float d) {
                ignoreCircleText = true;
                circleDiamIn.setText(String.valueOf((int) d));
                ignoreCircleText = false;
            }
            @Override public void onCirclePreview(float d) {
                if (ignoreCircleText) return;
                ignoreCircleText = true;
                circleDiamIn.setText(String.valueOf((int) d));
                ignoreCircleText = false;
            }
            @Override public void onAuxLineSelected(DrawingView.Line line) { enterParallel(line); }
            @Override public void onStampPlaced() {}
        });
        view.setOnParallelListener((mm, side) -> {
            parDist = mm;
            if (side != 0 && !parBoth) setParSide(side);
            ignoreParText = true;
            parDistIn.setText(String.valueOf((int) mm));
            ignoreParText = false;
            seekParDist.setProgress((int) mm);
            tvParMeasure.setText((int) mm + " mm");
            updateParallelPreview();
        });

        sizeIn.addTextChangedListener(simpleWatcher(() -> {
            if (ignoreSizeText) return;
            try {
                float len = Float.parseFloat(sizeIn.getText().toString());
                float ang = Float.parseFloat(degIn.getText().toString());
                view.updateLastLine(len, ang);
            } catch (Exception ignored) {
            }
        }));
        degIn.addTextChangedListener(simpleWatcher(() -> {
            if (ignoreSizeText) return;
            try {
                float len = Float.parseFloat(sizeIn.getText().toString());
                float ang = Float.parseFloat(degIn.getText().toString());
                view.updateLastLine(len, ang);
            } catch (Exception ignored) {
            }
        }));
        rectWIn.addTextChangedListener(simpleWatcher(() -> {
            if (ignoreSizeText) return;
            try {
                float w = Float.parseFloat(rectWIn.getText().toString());
                float h = Float.parseFloat(rectHIn.getText().toString());
                view.updateLastRect(w, h);
            } catch (Exception ignored) {
            }
        }));
        rectHIn.addTextChangedListener(simpleWatcher(() -> {
            if (ignoreSizeText) return;
            try {
                float w = Float.parseFloat(rectWIn.getText().toString());
                float h = Float.parseFloat(rectHIn.getText().toString());
                view.updateLastRect(w, h);
            } catch (Exception ignored) {
            }
        }));
        circleDiamIn.addTextChangedListener(simpleWatcher(() -> {
            if (ignoreCircleText) return;
            try {
                float d = Float.parseFloat(circleDiamIn.getText().toString());
                if (view.hasPreviewCircle()) {
                    view.setPreviewCircleDiameter(d);
                } else {
                    view.setPendingCircleDiameter(d);
                }
            } catch (Exception ignored) {
            }
        }));
    }

    private void updateTrimLabel() {
        if (tvTrimInfo != null) {
            tvTrimInfo.setText("Прилипание: " + trimSnap + " | Сдвиг Y: " + trimOffsetY);
        }
    }

    private void setupFolder(int titleId, int bodyId) {
        View t = findViewById(titleId);
        View b = findViewById(bodyId);
        t.setOnClickListener(v -> b.setVisibility(b.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
    }

    private TextWatcher simpleWatcher(Runnable r) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) { r.run(); }
            public void afterTextChanged(Editable s) {}
        };
    }

    void hideAllPanels() {
        panel.setVisibility(View.GONE);
        panelLine.setVisibility(View.GONE);
        panelRect.setVisibility(View.GONE);
        panelCircle.setVisibility(View.GONE);
        panelAux.setVisibility(View.GONE);
        panelParallel.setVisibility(View.GONE);
        panelChamfer.setVisibility(View.GONE);
        panelTrimIntersect.setVisibility(View.GONE);
        panelStamp.setVisibility(View.GONE);
    }

    void showPanel(int tool) {
        panel.setVisibility(View.VISIBLE);
        panel.setTranslationY(0);
        panelLine.setVisibility(View.GONE);
        panelRect.setVisibility(View.GONE);
        panelCircle.setVisibility(View.GONE);
        panelAux.setVisibility(View.GONE);
        panelParallel.setVisibility(View.GONE);
        panelChamfer.setVisibility(View.GONE);
        panelTrimIntersect.setVisibility(View.GONE);
        panelStamp.setVisibility(View.GONE);
        view.setTool(tool);
        view.exitStampMode();
        if (tool == 1) panelLine.setVisibility(View.VISIBLE);
        if (tool == 2) panelRect.setVisibility(View.VISIBLE);
        if (tool == 3) panelCircle.setVisibility(View.VISIBLE);
        if (tool == 4) {
            panelAux.setVisibility(View.VISIBLE);
            view.setAuxMode(DrawingView.AUX_V);
            pAuxPar.setVisibility(View.GONE);
            pAuxAng.setVisibility(View.GONE);
        }
        if (tool == 5) {
            panelChamfer.setVisibility(View.VISIBLE);
            view.clearChamferSelection();
        }
        if (tool == 6) panelTrimIntersect.setVisibility(View.VISIBLE);
    }

    void enterParallel(DrawingView.Line base) {
        inParallel = true;
        baseParallelLine = base;
        try {
            parDist = Float.parseFloat(auxDistIn.getText().toString());
        } catch (Exception e) {
            parDist = 30f;
        }
        if (parDist < 1) parDist = 30f;
        parSide = 0;
        parBoth = true;
        ignoreParText = true;
        parDistIn.setText(String.valueOf((int) parDist));
        ignoreParText = false;
        seekParDist.setProgress((int) Math.min(500, parDist));
        tvParMeasure.setText((int) parDist + " mm");
        panel.setVisibility(View.VISIBLE);
        panel.setTranslationY(0);
        panelLine.setVisibility(View.GONE);
        panelRect.setVisibility(View.GONE);
        panelCircle.setVisibility(View.GONE);
        panelAux.setVisibility(View.GONE);
        panelChamfer.setVisibility(View.GONE);
        panelTrimIntersect.setVisibility(View.GONE);
        panelStamp.setVisibility(View.GONE);
        panelParallel.setVisibility(View.VISIBLE);
        view.setHandMode(false);
        Button handBtn = findViewById(R.id.btnHand);
        handBtn.setText("Рука");
        view.setTool(0);
        view.setSelectedBase(base);
        view.setParallelBase(base);
        updateParallelPreview();
        highlightSideButtons();
    }

    void setParSide(int side) {
        parSide = side;
        parBoth = (side == 0);
        highlightSideButtons();
        updateParallelPreview();
    }

    void highlightSideButtons() {
        btnParLeft.setBackgroundColor(parSide == -1 ? Color.CYAN : Color.LTGRAY);
        btnParRight.setBackgroundColor(parSide == 1 ? Color.CYAN : Color.LTGRAY);
        btnParBoth.setBackgroundColor(parSide == 0 ? Color.CYAN : Color.LTGRAY);
    }

    void updateParallelPreview() {
        if (!inParallel || baseParallelLine == null) return;
        previewLines.clear();
        PointF a = baseParallelLine.a, b = baseParallelLine.b;
        float dx = b.x - a.x, dy = b.y - a.y;
        float len = (float) Math.hypot(dx, dy);
        if (len == 0) return;
        float nx = -dy / len, ny = dx / len;
        float off = parDist * view.getScale();
        if (parBoth || parSide == -1) previewLines.add(new DrawingView.Line(new PointF(a.x + nx * off, a.y + ny * off), new PointF(b.x + nx * off, b.y + ny * off)));
        if (parBoth || parSide == 1) previewLines.add(new DrawingView.Line(new PointF(a.x - nx * off, a.y - ny * off), new PointF(b.x - nx * off, b.y - ny * off)));
        view.setParallelPreview(previewLines);
        view.invalidate();
    }

    void exitParallel(boolean cancel, boolean closeAll) {
        if (!inParallel) return;
        inParallel = false;
        view.clearParallelBase();
        view.clearSelectedBase();
        if (!cancel) {
            for (DrawingView.Line l : previewLines) view.addAuxLine(l);
        }
        previewLines.clear();
        view.setParallelPreview(null);
        baseParallelLine = null;
        panelParallel.setVisibility(View.GONE);
        if (closeAll) {
            panel.setVisibility(View.GONE);
            view.setTool(0);
        } else {
            panel.setVisibility(View.VISIBLE);
            panel.setTranslationY(0);
            panelLine.setVisibility(View.GONE);
            panelRect.setVisibility(View.GONE);
            panelCircle.setVisibility(View.GONE);
            panelAux.setVisibility(View.VISIBLE);
            panelParallel.setVisibility(View.GONE);
            panelChamfer.setVisibility(View.GONE);
            panelTrimIntersect.setVisibility(View.GONE);
            panelStamp.setVisibility(View.GONE);
            view.setTool(4);
            view.setAuxMode(DrawingView.AUX_PARALLEL);
            pAuxPar.setVisibility(View.VISIBLE);
        }
        view.invalidate();
    }

    void exitParallel(boolean cancel) { exitParallel(cancel, false); }

    void saveDXF() {
        try {
            String dxf = view.toDXF();
            pendingDXF = dxf;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/dxf");
            intent.putExtra(Intent.EXTRA_TITLE, "drawing.dxf");
            startActivityForResult(intent, 1001);
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 2001 && res == RESULT_OK && data != null) {
            String s = data.getStringExtra("stamp");
            boolean replaceOnDrawing = data.getBooleanExtra("replaceOnDrawing", false);
            StampController.StampTemplate t = StampController.stampFromString(s);
            if (!t.isEmpty()) {
                if (replaceOnDrawing) {
                    view.replaceAllStamps(t);
                    Toast.makeText(this, "Штамп обновлён на чертеже", Toast.LENGTH_SHORT).show();
                }
                view.enterStampMode(t);
                panel.setVisibility(View.VISIBLE);
                panel.setTranslationY(0);
                panelLine.setVisibility(View.GONE);
                panelRect.setVisibility(View.GONE);
                panelCircle.setVisibility(View.GONE);
                panelAux.setVisibility(View.GONE);
                panelParallel.setVisibility(View.GONE);
                panelChamfer.setVisibility(View.GONE);
                panelTrimIntersect.setVisibility(View.GONE);
                panelStamp.setVisibility(View.VISIBLE);
                Toast.makeText(this, "Штамп готов! Тапайте по точкам - ставится сколько хотите", Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (req == 1001 && res == RESULT_OK && data != null) {
            Uri uri = data.getData();
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                os.write(pendingDXF.getBytes());
                Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Ошибка сохранения", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
