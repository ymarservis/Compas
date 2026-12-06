package com.ymar.compas;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PointF;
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
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;

public class StampActivity extends Activity {
    DrawingView view;
    Button btnPoint, btnOk, btnClose, btnHand;
    View menu, menuBg, panel;
    LinearLayout panelLine, panelRect, panelCircle, panelAux, panelParallel, panelChamfer, panelTrimIntersect, pAuxPar, pAuxAng;
    EditText sizeIn, degIn, rectWIn, rectHIn, circleDiamIn, parDistIn, auxDistIn, auxDegIn, chamferSizeIn;
    SeekBar seekParDist, seekChamfer, seekTrimSnap, seekTrimOffsetY;
    TextView tvParMeasure, tvTrimInfo;
    Button btnParLeft, btnParRight, btnParBoth;
    CheckBox cbFixCircle, cbChamferRound, cbReplaceOnDrawing;
    Button btnCircleOk, btnCircleCancel;

    boolean inParallel = false;
    DrawingView.Line baseParallelLine = null;
    ArrayList<DrawingView.Line> previewLines = new ArrayList<>();
    float parDist = 30f;
    int parSide = 0;
    boolean parBoth = true;
    boolean ignoreParText = false;
    boolean ignoreSizeText = false;
    boolean ignoreCircleText = false;
    boolean ignoreChamferText = false;
    int trimSnap = 15;
    int trimOffsetY = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stamp);
        view = findViewById(R.id.stampDrawView);
        view.setStampModeForEditor(true);
        view.loadSessionIntoEditor();

        menu = findViewById(R.id.stampMenu);
        menuBg = findViewById(R.id.stampMenuBg);
        panel = findViewById(R.id.stampPanel);
        btnPoint = findViewById(R.id.btnStampPoint);
        btnOk = findViewById(R.id.btnStampOk);
        btnClose = findViewById(R.id.btnStampClose);
        btnHand = findViewById(R.id.btnStampHand);

        panelLine = findViewById(R.id.stampPanelLine);
        panelRect = findViewById(R.id.stampPanelRect);
        panelCircle = findViewById(R.id.stampPanelCircle);
        panelAux = findViewById(R.id.stampPanelAux);
        panelParallel = findViewById(R.id.stampPanelParallel);
        panelChamfer = findViewById(R.id.stampPanelChamfer);
        panelTrimIntersect = findViewById(R.id.panelStampTrimIntersect);
        pAuxPar = findViewById(R.id.pStampAuxPar);
        pAuxAng = findViewById(R.id.pStampAuxAng);

        sizeIn = findViewById(R.id.stampSizeIn);
        degIn = findViewById(R.id.stampDegIn);
        rectWIn = findViewById(R.id.stampRectWIn);
        rectHIn = findViewById(R.id.stampRectHIn);
        circleDiamIn = findViewById(R.id.stampCircleDiamIn);
        parDistIn = findViewById(R.id.stampParDistIn);
        auxDistIn = findViewById(R.id.stampAuxDistIn);
        auxDegIn = findViewById(R.id.stampAuxDegIn);
        chamferSizeIn = findViewById(R.id.stampChamferSizeIn);
        tvParMeasure = findViewById(R.id.tvStampParMeasure);
        seekParDist = findViewById(R.id.seekStampParDist);
        btnParLeft = findViewById(R.id.btnStampParLeft);
        btnParRight = findViewById(R.id.btnStampParRight);
        btnParBoth = findViewById(R.id.btnStampParBoth);
        seekChamfer = findViewById(R.id.seekStampChamfer);
        tvTrimInfo = findViewById(R.id.tvStampTrimInfo);
        seekTrimSnap = findViewById(R.id.seekStampTrimSnap);
        seekTrimOffsetY = findViewById(R.id.seekStampTrimOffsetY);
        cbFixCircle = findViewById(R.id.cbStampFixCircle);
        btnCircleOk = findViewById(R.id.btnStampCircleOk);
        btnCircleCancel = findViewById(R.id.btnStampCircleCancel);
        cbChamferRound = findViewById(R.id.cbStampChamferRound);
        cbReplaceOnDrawing = findViewById(R.id.cbReplaceOnDrawing);
        cbReplaceOnDrawing.setChecked(false);

        // Undo / Redo
        findViewById(R.id.btnStampUndo).setOnClickListener(v -> {
            if (!view.undo()) Toast.makeText(this, "Нечего отменять", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnStampRedo).setOnClickListener(v -> {
            if (!view.redo()) Toast.makeText(this, "Нечего возвращать", Toast.LENGTH_SHORT).show();
        });

        // Шторка
        findViewById(R.id.btnStampMenu).setOnClickListener(v -> {
            menu.setVisibility(View.VISIBLE);
            menuBg.setVisibility(View.VISIBLE);
            menu.animate().translationX(0).setDuration(250).start();
        });
        View.OnClickListener closeMenu = v -> menu.animate().translationX(-menu.getWidth()).setDuration(250)
                .withEndAction(() -> {
                    menu.setVisibility(View.INVISIBLE);
                    menuBg.setVisibility(View.GONE);
                }).start();
        findViewById(R.id.btnStampCloseMenu).setOnClickListener(closeMenu);
        menuBg.setOnClickListener(closeMenu);
        menu.post(() -> menu.setTranslationX(-menu.getWidth()));

        setupFolder(R.id.stampFolder1, R.id.stampFolder1Body);
        setupFolder(R.id.stampFolder2, R.id.stampFolder2Body);

        // Сворачивание/закрытие нижней панели как в MainActivity
        View header = findViewById(R.id.stampPanelHeader);
        findViewById(R.id.btnStampClosePanel).setOnClickListener(v -> {
            exitParallel(true, true);
            hideAllPanels();
            view.setTool(0);
            view.clearChamferSelection();
        });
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

        btnHand.setOnClickListener(v -> {
            boolean hand = !view.isHandMode();
            view.setHandMode(hand);
            btnHand.setText(hand ? "Рука ВКЛ" : "Рука");
        });

        findViewById(R.id.btnStampClear).setOnClickListener(v -> {
            view.clearAll();
            closeMenu.onClick(v);
        });

        findViewById(R.id.btnStampLine).setOnClickListener(v -> { closeMenu.onClick(v); showTool(1); });
        findViewById(R.id.btnStampRect).setOnClickListener(v -> { closeMenu.onClick(v); showTool(2); });
        findViewById(R.id.btnStampCircle).setOnClickListener(v -> { closeMenu.onClick(v); showTool(3); });
        findViewById(R.id.btnStampAux).setOnClickListener(v -> { closeMenu.onClick(v); showTool(4); });
        findViewById(R.id.btnStampChamfer).setOnClickListener(v -> { closeMenu.onClick(v); showTool(5); });
        findViewById(R.id.btnStampTrimIntersect).setOnClickListener(v -> { closeMenu.onClick(v); showTool(6); });

        CheckBox cbStraight = findViewById(R.id.cbStampStraight);
        CheckBox cbContinue = findViewById(R.id.cbStampContinue);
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
            }
        });
        btnCircleCancel.setOnClickListener(v -> {
            view.cancelPreviewCircle();
            ignoreCircleText = true;
            circleDiamIn.setText("");
            ignoreCircleText = false;
        });

        // Вспомогательные и параллельные линии
        findViewById(R.id.btnStampAuxV).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_V); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnStampAuxH).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_H); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnStampAuxParallel).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_PARALLEL); pAuxPar.setVisibility(View.VISIBLE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnStampAuxPerp).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_PERP); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnStampAuxPointAngle).setOnClickListener(v -> { view.setAuxMode(DrawingView.AUX_ANGLE); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.VISIBLE); });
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
        findViewById(R.id.btnStampParOk).setOnClickListener(v -> exitParallel(false, false));
        findViewById(R.id.btnStampParCancel).setOnClickListener(v -> exitParallel(true, false));

        // Фаска / Скругление
        view.setChamferSize(10);
        view.setChamferRounded(true);
        seekChamfer.setProgress(10);
        chamferSizeIn.setText("10");
        cbChamferRound.setChecked(true);
        cbChamferRound.setOnCheckedChangeListener((b, c) -> { view.setChamferRounded(c); view.invalidate(); });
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
        findViewById(R.id.btnStampChamferOk).setOnClickListener(v -> {
            if (!view.applyChamfer()) Toast.makeText(this, "Выберите 2 линии", Toast.LENGTH_SHORT).show();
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

        btnPoint.setOnClickListener(v -> {
            view.setStampInsertionMode(true);
            Toast.makeText(this, "Тапните по точке - центру штампа", Toast.LENGTH_SHORT).show();
        });

        btnClose.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        btnOk.setOnClickListener(v -> {
            StampController.StampTemplate t = view.buildStampTemplate();
            if (t.isEmpty()) {
                Toast.makeText(this, "Сначала нарисуйте что-нибудь", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent data = new Intent();
            data.putExtra("stamp", StampController.stampToString(t));
            data.putExtra("replaceOnDrawing", cbReplaceOnDrawing.isChecked());
            setResult(RESULT_OK, data);
            finish();
        });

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
                if (view.hasPreviewCircle()) view.setPreviewCircleDiameter(d);
                else view.setPendingCircleDiameter(d);
            } catch (Exception ignored) {
            }
        }));

        showTool(1);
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
    }

    void showTool(int tool) {
        exitParallel(true, false);
        panel.setVisibility(View.VISIBLE);
        panel.setTranslationY(0);
        view.setTool(tool);
        panelLine.setVisibility(tool == 1 ? View.VISIBLE : View.GONE);
        panelRect.setVisibility(tool == 2 ? View.VISIBLE : View.GONE);
        panelCircle.setVisibility(tool == 3 ? View.VISIBLE : View.GONE);
        panelAux.setVisibility(tool == 4 ? View.VISIBLE : View.GONE);
        panelParallel.setVisibility(View.GONE);
        panelChamfer.setVisibility(tool == 5 ? View.VISIBLE : View.GONE);
        panelTrimIntersect.setVisibility(tool == 6 ? View.VISIBLE : View.GONE);
        if (tool == 4) {
            view.setAuxMode(DrawingView.AUX_V);
            pAuxPar.setVisibility(View.GONE);
            pAuxAng.setVisibility(View.GONE);
        }
        if (tool == 5) view.clearChamferSelection();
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
        panelParallel.setVisibility(View.VISIBLE);

        view.setHandMode(false);
        btnHand.setText("Рука");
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
            view.setTool(4);
            view.setAuxMode(DrawingView.AUX_PARALLEL);
            pAuxPar.setVisibility(View.VISIBLE);
        }
        view.invalidate();
    }
}
