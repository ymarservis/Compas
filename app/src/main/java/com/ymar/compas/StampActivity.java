package com.ymar.compas;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

public class StampActivity extends Activity {
    DrawingView view;
    Button btnPoint, btnOk, btnClose;
    LinearLayout panelLine, panelRect, panelCircle, panelAux, panelChamfer;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stamp);
        view = findViewById(R.id.stampDrawView);
        view.setStampModeForEditor(true);
        view.setTool(1);
        btnPoint = findViewById(R.id.btnStampPoint);
        btnOk = findViewById(R.id.btnStampOk);
        btnClose = findViewById(R.id.btnStampClose);
        panelLine = findViewById(R.id.stampPanelLine);
        panelRect = findViewById(R.id.stampPanelRect);
        panelCircle = findViewById(R.id.stampPanelCircle);
        panelAux = findViewById(R.id.stampPanelAux);
        panelChamfer = findViewById(R.id.stampPanelChamfer);

        // Инструменты - те же, что в главном окне
        findViewById(R.id.btnStampLine).setOnClickListener(v -> showTool(1));
        findViewById(R.id.btnStampRect).setOnClickListener(v -> showTool(2));
        findViewById(R.id.btnStampCircle).setOnClickListener(v -> showTool(3));
        findViewById(R.id.btnStampAux).setOnClickListener(v -> showTool(4));
        findViewById(R.id.btnStampChamfer).setOnClickListener(v -> showTool(5));
        findViewById(R.id.btnStampClear).setOnClickListener(v -> view.clearAll());

        CheckBox cbStraight = findViewById(R.id.cbStampStraight);
        cbStraight.setOnCheckedChangeListener((b,c) -> view.setStraight(c));

        // Кнопка "Точка вставки" - центральная точка чертежа
        btnPoint.setOnClickListener(v -> {
            view.setStampInsertionMode(true);
            Toast.makeText(this, "Тапните по точке - центру штампа", Toast.LENGTH_SHORT).show();
        });

        // Кнопка X - выход без сохранения
        btnClose.setOnClickListener(v -> { setResult(RESULT_CANCELED); finish(); });

        // Кнопка OK - вернуться в главный экран с штампом
        btnOk.setOnClickListener(v -> {
            if(view.getStampInsertionPoint() == null){
                Toast.makeText(this, "Сначала выберите точку вставки!", Toast.LENGTH_SHORT).show();
                return;
            }
            DrawingView.StampTemplate t = view.buildStampTemplate();
            if(t.isEmpty()){
                Toast.makeText(this, "Сначала нарисуйте что-нибудь", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent data = new Intent();
            data.putExtra("stamp", DrawingView.stampToString(t));
            setResult(RESULT_OK, data);
            finish();
        });

        // Фаска в окне штампа - упрощённо: размер 10, скругление ВКЛ
        view.setChamferSize(10);
        view.setChamferRounded(true);
        findViewById(R.id.btnStampChamferOk).setOnClickListener(v -> {
            if(!view.applyChamfer()) Toast.makeText(this, "Выберите 2 линии", Toast.LENGTH_SHORT).show();
        });
        view.setOnActionListener(new DrawingView.OnActionListener(){
            public void onLineDone(float l,float a){} public void onRectDone(float w,float h){} public void onCircleDone(float d){} public void onCirclePreview(float d){} public void onAuxLineSelected(DrawingView.Line line){} public void onStampPlaced(){}
        });
        showTool(1);
    }
    void showTool(int tool){
        view.setTool(tool);
        panelLine.setVisibility(tool==1?View.VISIBLE:View.GONE);
        panelRect.setVisibility(tool==2?View.VISIBLE:View.GONE);
        panelCircle.setVisibility(tool==3?View.VISIBLE:View.GONE);
        panelAux.setVisibility(tool==4?View.VISIBLE:View.GONE);
        panelChamfer.setVisibility(tool==5?View.VISIBLE:View.GONE);
        if(tool==4) view.setAuxMode(DrawingView.AUX_V);
    }
}