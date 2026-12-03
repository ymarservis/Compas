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
    View panel, panelLine, panelRect, panelCircle, panelAux, panelParallel;
    View menu, menuBg, settingsScreen, dlg, dlgRect, dlgCircle, dlgAux;
    EditText sizeIn, degIn, rectWIn, rectHIn, circleDiamIn, parDistIn, auxDistIn, auxDegIn;
    TextView tvParMeasure;
    SeekBar seekParDist, seekMagnet;
    LinearLayout pAuxPar, pAuxAng;
    Button btnParLeft, btnParRight, btnParBoth;
    boolean inParallel = false;
    DrawingView.Line baseParallelLine = null;
    ArrayList<DrawingView.Line> previewLines = new ArrayList<>();
    float parDist = 30f;
    int parSide = 0;
    boolean parBoth = false;
    boolean ignoreParText = false;
    String pendingDXF = "";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        view = findViewById(R.id.drawView);
        panel = findViewById(R.id.panel);
        panelLine = findViewById(R.id.panelLine);
        panelRect = findViewById(R.id.panelRect);
        panelCircle = findViewById(R.id.panelCircle);
        panelAux = findViewById(R.id.panelAux);
        panelParallel = findViewById(R.id.panelParallel);
        menu = findViewById(R.id.menu);
        menuBg = findViewById(R.id.menuBg);
        settingsScreen = findViewById(R.id.settingsScreen);
        dlg = findViewById(R.id.dlg); dlgRect = findViewById(R.id.dlgRect);
        dlgCircle = findViewById(R.id.dlgCircle); dlgAux = findViewById(R.id.dlgAux);
        sizeIn = findViewById(R.id.sizeIn); degIn = findViewById(R.id.degIn);
        rectWIn = findViewById(R.id.rectWIn); rectHIn = findViewById(R.id.rectHIn);
        circleDiamIn = findViewById(R.id.circleDiamIn);
        parDistIn = findViewById(R.id.parDistIn); auxDistIn = findViewById(R.id.auxDistIn); auxDegIn = findViewById(R.id.auxDegIn);
        tvParMeasure = findViewById(R.id.tvParMeasure);
        seekParDist = findViewById(R.id.seekParDist); seekMagnet = findViewById(R.id.seekMagnet);
        pAuxPar = findViewById(R.id.pAuxPar); pAuxAng = findViewById(R.id.pAuxAng);
        btnParLeft = findViewById(R.id.btnParLeft); btnParRight = findViewById(R.id.btnParRight); btnParBoth = findViewById(R.id.btnParBoth);

        CheckBox cbStraight = findViewById(R.id.cbStraight);
        CheckBox cbContinue = findViewById(R.id.cbContinue);
        cbStraight.setOnCheckedChangeListener((b,c) -> view.setStraight(c));
        cbContinue.setOnCheckedChangeListener((b,c) -> view.setContinueMode(c));

        findViewById(R.id.btnMenu).setOnClickListener(v -> {
            menu.setVisibility(View.VISIBLE); menuBg.setVisibility(View.VISIBLE);
            menu.animate().translationX(0).setDuration(250).start();
        });
        View.OnClickListener closeMenu = v -> {
            menu.animate().translationX(-menu.getWidth()).setDuration(250).withEndAction(() -> {
                menu.setVisibility(View.INVISIBLE); menuBg.setVisibility(View.GONE);
            }).start();
        };
        findViewById(R.id.btnCloseMenu).setOnClickListener(closeMenu);
        menuBg.setOnClickListener(closeMenu);
        menu.post(() -> menu.setTranslationX(-menu.getWidth()));
        findViewById(R.id.btnHand).setOnClickListener(v -> {
            boolean hand = !view.isHandMode(); view.setHandMode(hand);
            ((Button) v).setText(hand ? "Рука ВКЛ" : "Рука");
        });
        findViewById(R.id.btnNewDoc).setOnClickListener(v -> { view.clearAll(); closeMenu.onClick(v); hideAllPanels(); });
        findViewById(R.id.btnSave).setOnClickListener(v -> saveDXF());
        findViewById(R.id.btnClear).setOnClickListener(v -> { view.clearAll(); closeMenu.onClick(v); });
        findViewById(R.id.btnLine).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(1); });
        findViewById(R.id.btnRect).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(2); });
        findViewById(R.id.btnCircle).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(3); });
        findViewById(R.id.btnAux).setOnClickListener(v -> { closeMenu.onClick(v); showPanel(4); });
        findViewById(R.id.btnSettings).setOnClickListener(v -> { closeMenu.onClick(v); settingsScreen.setVisibility(View.VISIBLE); });
        findViewById(R.id.btnBackSettings).setOnClickListener(v -> settingsScreen.setVisibility(View.GONE));
        Switch swMagnet = findViewById(R.id.switchMagnet);
        TextView txtMagnetValue = findViewById(R.id.txtMagnetValue);
        swMagnet.setOnCheckedChangeListener((b,c) -> view.setMagnetEnabled(c));
        seekMagnet.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean f){ int val=10+p; view.setMagnetRadius(val); txtMagnetValue.setText("Магнит: "+val+" px"); }
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        setupFolder(R.id.folder1, R.id.folder1Body);
        setupFolder(R.id.folder2, R.id.folder2Body);

        View header = findViewById(R.id.panelHeader);
        View btnClosePanel = findViewById(R.id.btnClosePanel);
        btnClosePanel.setOnClickListener(v -> { exitParallel(true, true); hideAllPanels(); view.setTool(0); });
        final float[] downY = new float[1]; final float[] startTransY = new float[1];
        header.setOnTouchListener((v,e) -> {
            if(e.getAction()==MotionEvent.ACTION_DOWN){ downY[0]=e.getRawY(); startTransY[0]=panel.getTranslationY(); return true; }
            if(e.getAction()==MotionEvent.ACTION_MOVE){
                float newY=startTransY[0]+(e.getRawY()-downY[0]);
                if(newY<0) newY=0; if(newY>panel.getHeight()-40) newY=panel.getHeight()-40;
                panel.setTranslationY(newY); return true;
            }
            if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){
                float cur=panel.getTranslationY(); float h=panel.getHeight();
                if(cur>h*0.5f) panel.animate().translationY(h-40).setDuration(200).start();
                else panel.animate().translationY(0).setDuration(200).start();
                return true;
            }
            return true;
        });

        findViewById(R.id.btnAuxV).setOnClickListener(v->{ view.setAuxMode(DrawingView.AUX_V); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxH).setOnClickListener(v->{ view.setAuxMode(DrawingView.AUX_H); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxParallel).setOnClickListener(v->{ view.setAuxMode(DrawingView.AUX_PARALLEL); pAuxPar.setVisibility(View.VISIBLE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxPerp).setOnClickListener(v->{ view.setAuxMode(DrawingView.AUX_PERP); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.GONE); });
        findViewById(R.id.btnAuxPointAngle).setOnClickListener(v->{ view.setAuxMode(DrawingView.AUX_ANGLE); pAuxPar.setVisibility(View.GONE); pAuxAng.setVisibility(View.VISIBLE); });
        auxDistIn.addTextChangedListener(simpleWatcher(()->{ try{ view.setAuxDist(Float.parseFloat(auxDistIn.getText().toString())); }catch(Exception ignored){} }));
        auxDegIn.addTextChangedListener(simpleWatcher(()->{ try{ view.setAuxAngle(Float.parseFloat(auxDegIn.getText().toString())); }catch(Exception ignored){} }));

        btnParLeft.setOnClickListener(v->setParSide(-1));
        btnParRight.setOnClickListener(v->setParSide(1));
        btnParBoth.setOnClickListener(v->setParSide(0));
        parDistIn.addTextChangedListener(simpleWatcher(()->{
            if(ignoreParText) return;
            try{ parDist=Float.parseFloat(parDistIn.getText().toString()); seekParDist.setProgress((int)parDist); tvParMeasure.setText((int)parDist+" mm"); updateParallelPreview(); }catch(Exception ignored){}
        }));
        seekParDist.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean f){ if(f){ parDist=p; ignoreParText=true; parDistIn.setText(String.valueOf(p)); ignoreParText=false; tvParMeasure.setText(p+" mm"); updateParallelPreview(); } }
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        findViewById(R.id.btnParOk).setOnClickListener(v->exitParallel(false, false));
        findViewById(R.id.btnParCancel).setOnClickListener(v->exitParallel(true, false));

        view.setOnActionListener(new DrawingView.OnActionListener(){
            @Override public void onLineDone(float len,float ang){
                sizeIn.setText(String.valueOf((int)len));
                degIn.setText(String.valueOf((int)ang));
            }
            @Override public void onRectDone(float w,float h){ rectWIn.setText(String.valueOf((int)w)); rectHIn.setText(String.valueOf((int)h)); }
            @Override public void onCircleDone(float d){ circleDiamIn.setText(String.valueOf((int)d)); }
            @Override public void onAuxLineSelected(DrawingView.Line line){ enterParallel(line); }
        });
        view.setOnParallelListener((mm, side) -> {
            parDist = mm;
            if(side != 0 && !parBoth) setParSide(side);
            ignoreParText = true; parDistIn.setText(String.valueOf((int)mm)); ignoreParText = false;
            seekParDist.setProgress((int)mm);
            tvParMeasure.setText((int)mm + " mm");
            updateParallelPreview();
        });
    }

    private void setupFolder(int titleId,int bodyId){ View t=findViewById(titleId); View b=findViewById(bodyId); t.setOnClickListener(v->b.setVisibility(b.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE)); }
    private TextWatcher simpleWatcher(Runnable r){ return new TextWatcher(){ public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int b,int c){ r.run(); } public void afterTextChanged(Editable s){} }; }
    void hideAllPanels(){ panel.setVisibility(View.GONE); panelLine.setVisibility(View.GONE); panelRect.setVisibility(View.GONE); panelCircle.setVisibility(View.GONE); panelAux.setVisibility(View.GONE); panelParallel.setVisibility(View.GONE); }
    void showPanel(int tool){
        panel.setVisibility(View.VISIBLE); panel.setTranslationY(0);
        panelLine.setVisibility(View.GONE); panelRect.setVisibility(View.GONE); panelCircle.setVisibility(View.GONE); panelAux.setVisibility(View.GONE); panelParallel.setVisibility(View.GONE);
        view.setTool(tool);
        if(tool==1) panelLine.setVisibility(View.VISIBLE);
        if(tool==2) panelRect.setVisibility(View.VISIBLE);
        if(tool==3) panelCircle.setVisibility(View.VISIBLE);
        if(tool==4){ panelAux.setVisibility(View.VISIBLE); view.setAuxMode(DrawingView.AUX_V); }
    }
    void enterParallel(DrawingView.Line base){
        inParallel=true; baseParallelLine=base; parDist=30; parSide=0; parBoth=false;
        ignoreParText=true; parDistIn.setText("30"); ignoreParText=false;
        seekParDist.setProgress(30); tvParMeasure.setText("30 mm");
        panel.setVisibility(View.VISIBLE); panel.setTranslationY(0);
        panelLine.setVisibility(View.GONE); panelRect.setVisibility(View.GONE); panelCircle.setVisibility(View.GONE); panelAux.setVisibility(View.GONE);
        panelParallel.setVisibility(View.VISIBLE);
        view.setHandMode(false);
        Button handBtn = findViewById(R.id.btnHand); handBtn.setText("Рука");
        view.setTool(0);
        view.setSelectedBase(base);
        view.setParallelBase(base);
        updateParallelPreview(); highlightSideButtons();
    }
    void setParSide(int side){ parSide=side; parBoth=(side==0); highlightSideButtons(); updateParallelPreview(); }
    void highlightSideButtons(){ btnParLeft.setBackgroundColor(parSide==-1?Color.CYAN:Color.LTGRAY); btnParRight.setBackgroundColor(parSide==1?Color.CYAN:Color.LTGRAY); btnParBoth.setBackgroundColor(parSide==0?Color.CYAN:Color.LTGRAY); }
    void updateParallelPreview(){
        if(!inParallel||baseParallelLine==null) return;
        previewLines.clear();
        PointF a=baseParallelLine.a, b=baseParallelLine.b;
        float dx=b.x-a.x, dy=b.y-a.y; float len=(float)Math.hypot(dx,dy); if(len==0) return;
        float nx=-dy/len, ny=dx/len; float off=parDist*view.getScale();
        if(parBoth||parSide==-1) previewLines.add(new DrawingView.Line(new PointF(a.x+nx*off,a.y+ny*off), new PointF(b.x+nx*off,b.y+ny*off)));
        if(parBoth||parSide==1) previewLines.add(new DrawingView.Line(new PointF(a.x-nx*off,a.y-ny*off), new PointF(b.x-nx*off,b.y-ny*off)));
        view.setParallelPreview(previewLines); view.invalidate();
    }
    void exitParallel(boolean cancel, boolean closeAll){
        if(!inParallel) return; inParallel=false;
        view.clearParallelBase();
        view.clearSelectedBase();
        if(!cancel){ for(DrawingView.Line l:previewLines) view.addAuxLine(l); }
        previewLines.clear(); view.setParallelPreview(null); baseParallelLine=null;
        panelParallel.setVisibility(View.GONE);
        if(closeAll){
            panel.setVisibility(View.GONE);
            view.setTool(0);
        } else {
            panel.setVisibility(View.VISIBLE);
            panel.setTranslationY(0);
            panelLine.setVisibility(View.GONE); panelRect.setVisibility(View.GONE); panelCircle.setVisibility(View.GONE);
            panelAux.setVisibility(View.VISIBLE);
            panelParallel.setVisibility(View.GONE);
            view.setTool(4);
            view.setAuxMode(DrawingView.AUX_PARALLEL);
            pAuxPar.setVisibility(View.VISIBLE);
        }
        view.invalidate();
    }
    void exitParallel(boolean cancel){ exitParallel(cancel, false); }
    void saveDXF(){
        try{
            String dxf=view.toDXF(); pendingDXF=dxf;
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/dxf"); intent.putExtra(Intent.EXTRA_TITLE,"drawing.dxf");
            startActivityForResult(intent,1001);
        }catch(Exception e){ Toast.makeText(this,"Ошибка: "+e.getMessage(),Toast.LENGTH_SHORT).show(); }
    }
    @Override protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(req==1001&&res==RESULT_OK&&data!=null){
            Uri uri=data.getData();
            try(OutputStream os=getContentResolver().openOutputStream(uri)){ os.write(pendingDXF.getBytes()); Toast.makeText(this,"Сохранено",Toast.LENGTH_SHORT).show(); }catch(Exception e){ Toast.makeText(this,"Ошибка сохранения",Toast.LENGTH_SHORT).show(); }
        }
    }
}