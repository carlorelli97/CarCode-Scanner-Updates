package it.carcode.scanner;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LicenseGate {
    private static final int BG=0xff0a1627,CARD=0xff132741,FIELD=0xff0e1e34,BORDER=0xff335575,
            TEXT=0xfff5f8ff,MUTED=0xffb6c8df,PRIMARY=0xff275cd0,ACCENT=0xffa7c7ff,
            SOFT=0xff203d61,OK=0xffa5e8cc,ERROR=0xffffc0b9;
    private static final String LOCAL_PREFS="scanner_device_ui";
    final MainActivity host;
    final CompanyLicense client;
    final String version;
    final ScrollView overlay;
    final LinearLayout pairPanel,linkedPanel,resetPanel,nameEditor;
    final TextView status,deviceName,deviceNote;
    final EditText otp,editName;
    final Button activate,paste,retry,reset,confirmReset;
    final SharedPreferences uiPrefs;
    private final int originalKeyboardMode;
    final Handler timer=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    volatile boolean allowed=false;
    volatile long deadline=0;
    boolean busy=false,closed=false,started=false;
    long nextCheck=0;
    private final Runnable tick=new Runnable(){
        public void run(){
            if(closed)return;
            if(allowed&&SystemClock.elapsedRealtime()>=deadline)
                block("Verifica licenza necessaria. I dati restano salvati.",true);
            if(client.associated()&&!busy&&SystemClock.elapsedRealtime()>=nextCheck)verify();
            timer.postDelayed(this,5000);
        }
    };

    LicenseGate(MainActivity host,FrameLayout root,String version){
        this.host=host;
        this.version=version;
        client=new CompanyLicense(host);
        uiPrefs=host.getSharedPreferences(LOCAL_PREFS,Context.MODE_PRIVATE);
        originalKeyboardMode=host.getWindow().getAttributes().softInputMode;
        overlay=new ScrollView(host);
        overlay.setFillViewport(true);
        overlay.setBackgroundColor(BG);
        overlay.setClipToPadding(false);
        overlay.setVerticalScrollBarEnabled(false);
        LinearLayout shell=vertical();
        shell.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        shell.setPadding(dp(16),dp(18),dp(16),dp(24));
        overlay.addView(shell,new ScrollView.LayoutParams(-1,-2));
        LinearLayout page=new LinearLayout(host){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                final int usable=Math.min(View.MeasureSpec.getSize(widthSpec),dp(510));
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(usable,View.MeasureSpec.EXACTLY),heightSpec);
            }
        };
        page.setOrientation(LinearLayout.VERTICAL);
        shell.addView(page,new LinearLayout.LayoutParams(-1,-2));
        root.addView(overlay,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout brand=row();
        TextView product=label("CARCODE SCANNER",13,ACCENT,true);
        product.setLetterSpacing(.10f);
        brand.addView(product,new LinearLayout.LayoutParams(0,-2,1));
        TextView build=label("v"+version,13,TEXT,true);
        build.setContentDescription("Versione "+version);
        build.setPadding(dp(10),dp(5),dp(10),dp(5));
        build.setBackground(surface(SOFT,10,BORDER));
        brand.addView(build,new LinearLayout.LayoutParams(-2,-2));
        add(page,brand,0);
        add(page,label("Attiva il palmare",28,TEXT,true),8);
        add(page,label("Abbina il palmare a CarCode Windows. Se abilitato, riceverà gli ordini senza un secondo accesso.",15,MUTED,false),5);

        LinearLayout device=card();
        add(page,device,14);
        LinearLayout deviceHeading=row();
        LinearLayout nameCol=vertical();
        add(nameCol,label("Nome del palmare",12,MUTED,true),0);
        deviceName=label(localName(),18,TEXT,true);
        add(nameCol,deviceName,1);
        deviceHeading.addView(nameCol,new LinearLayout.LayoutParams(0,-2,1));
        Button rename=button("Modifica",false,()->showNameEditor());
        deviceHeading.addView(rename,new LinearLayout.LayoutParams(-2,-2));
        add(device,deviceHeading,0);

        nameEditor=vertical();
        add(device,nameEditor,6);
        nameEditor.setVisibility(View.GONE);
        editName=new EditText(host);
        editName.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editName.setSingleLine(true);
        editName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ActivationForm.NAME_LENGTH)});
        editName.setSaveEnabled(false);
        editName.setHint("Nome palmare");
        editName.setContentDescription("Modifica nome palmare");
        styleInput(editName);
        add(nameEditor,editName,0);
        add(nameEditor,label("Il nome si salva solo qui. Puoi usare lo stesso nome su Windows.",13,MUTED,false),5);
        LinearLayout editControls=row();
        editControls.addView(button("Annulla",false,this::hideNameEditor),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams end=new LinearLayout.LayoutParams(0,-2,1);
        end.leftMargin=dp(8);
        editControls.addView(button("Salva nome",true,this::saveName),end);
        add(nameEditor,editControls,6);
        editName.setImeOptions(EditorInfo.IME_ACTION_DONE);
        editName.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_DONE){saveName();return true;}return false;
        });
        add(device,label("ID PALMARE",11,ACCENT,true),10);
        TextView id=label(client.device,14,TEXT,true);
        id.setTypeface(Typeface.MONOSPACE,Typeface.NORMAL);
        id.setTextIsSelectable(true);
        add(device,id,4);
        add(device,button("Copia ID",false,this::copyId),6);
        deviceNote=label("",13,MUTED,false);
        deviceNote.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        deviceNote.setVisibility(View.GONE);
        add(device,deviceNote,3);

        pairPanel=card();
        add(page,pairPanel,11);
        TextView codeLabel=label("Codice di associazione",18,TEXT,true);
        add(pairPanel,codeLabel,0);
        add(pairPanel,label("Su Windows apri Dispositivi › Palmari e genera un codice per questo ID.",14,MUTED,false),4);
        LinearLayout codeRow=row();
        otp=new EditText(host);
        otp.setId(View.generateViewId());
        codeLabel.setLabelFor(otp.getId());
        styleInput(otp);
        otp.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
        otp.setLetterSpacing(.23f);
        otp.setTextSize(25);
        otp.setGravity(Gravity.CENTER);
        otp.setSingleLine(true);
        otp.setInputType(InputType.TYPE_CLASS_NUMBER);
        otp.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        otp.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        otp.setHint("••••••");
        otp.setContentDescription("Codice di associazione, 6 cifre");
        otp.setSaveEnabled(false);
        if(Build.VERSION.SDK_INT>=26)otp.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        codeRow.addView(otp,new LinearLayout.LayoutParams(0,-2,1));
        paste=button("Incolla",false,this::pasteCode);
        LinearLayout.LayoutParams pasteParams=new LinearLayout.LayoutParams(-2,-2);
        pasteParams.leftMargin=dp(8);
        codeRow.addView(paste,pasteParams);
        add(pairPanel,codeRow,10);
        activate=button("Associa palmare",true,this::submit);
        activate.setMinHeight(dp(54));
        add(pairPanel,activate,8);
        otp.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_DONE){submit();return true;}return false;
        });

        linkedPanel=card();
        add(page,linkedPanel,11);
        add(linkedPanel,label("Licenza del palmare",18,TEXT,true),0);
        retry=button("Verifica licenza",true,this::verify);
        add(linkedPanel,retry,8);
        reset=button("Nuova associazione",false,this::toggleReset);
        add(linkedPanel,reset,5);
        resetPanel=vertical();
        resetPanel.setVisibility(View.GONE);
        add(linkedPanel,resetPanel,8);
        add(resetPanel,label("Usa questa opzione solo dopo che l’azienda ha revocato il palmare. Rimuove la licenza salvata qui, non gli ordini.",14,MUTED,false),0);
        confirmReset=button("Rimuovi licenza locale",false,this::confirmReset);
        confirmReset.setTextColor(ERROR);
        add(resetPanel,confirmReset,6);
        add(resetPanel,button("Annulla",false,()->resetPanel.setVisibility(View.GONE)),4);

        status=label("",14,MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(dp(12),dp(9),dp(12),dp(9));
        add(page,status,9);
        TextView updateStatus=label("",13,MUTED,false);
        updateStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        updateStatus.setVisibility(View.GONE);
        Button download=button("Apri download ufficiale",true,()->{});
        download.setVisibility(View.GONE);
        Button update=button("Controlla aggiornamenti",false,()->{
            updateStatus.setVisibility(View.VISIBLE);
            updateStatus.setText("Controllo aggiornamenti in corso…");
            download.setVisibility(View.GONE);
            host.checkActivationUpdates((message,url)->{
                if(closed)return;
                updateStatus.setText(message);
                if(url!=null){
                    download.setOnClickListener(v->host.openUpdateDownload(url));
                    download.setVisibility(View.VISIBLE);
                }
            });
        });
        add(page,update,10);
        add(page,updateStatus,4);
        add(page,download,4);
        page.setFocusableInTouchMode(true);
        page.requestFocus(); // The numerical keyboard should open only on demand.
        block(client.associated()?"Controllo della licenza salvata…":"Inserisci il codice di 6 cifre generato su Windows.",false);
    }

    private int dp(int size){return Math.round(size*host.getResources().getDisplayMetrics().density);}
    private LinearLayout vertical(){
        LinearLayout v=new LinearLayout(host);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    private LinearLayout row(){
        LinearLayout v=new LinearLayout(host);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private void add(LinearLayout parent,View child,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);
        parent.addView(child,p);
    }
    private GradientDrawable surface(int color,int radius,int border){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        if(border!=0)bg.setStroke(dp(1),border);
        return bg;
    }
    private LinearLayout card(){
        LinearLayout c=vertical();
        c.setPadding(dp(14),dp(12),dp(14),dp(12));
        c.setBackground(surface(CARD,16,BORDER));
        return c;
    }
    private TextView label(String name,int size,int color,boolean bold){
        TextView t=new TextView(host);
        t.setText(name);
        t.setTextSize(size);
        t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private Button button(String text,boolean main,Runnable action){
        Button b=new Button(host);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setMinHeight(dp(48));
        b.setMinWidth(0);
        b.setTextColor(ColorStateList.valueOf(TEXT));
        b.setPadding(dp(12),dp(6),dp(12),dp(6));
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                surface(main?PRIMARY:SOFT,12,main?0:BORDER),null));
        b.setOnClickListener(v->action.run());
        return b;
    }
    private void styleInput(EditText field){
        field.setTextColor(TEXT);
        field.setHintTextColor(MUTED);
        field.setMinHeight(dp(54));
        field.setPadding(dp(11),dp(6),dp(11),dp(6));
        field.setBackground(surface(FIELD,12,BORDER));
    }
    private String localName(){
        String value=ActivationForm.name(uiPrefs.getString("name",null));
        return value==null?ActivationForm.DEFAULT_NAME:value;
    }
    private void showNameEditor(){
        nameEditor.setVisibility(View.VISIBLE);
        editName.setText(localName());
        editName.requestFocus();
        editName.selectAll();
        InputMethodManager keyboard=(InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE);
        if(keyboard!=null)keyboard.showSoftInput(editName,InputMethodManager.SHOW_IMPLICIT);
    }
    private void saveName(){
        String value=ActivationForm.name(editName.getText());
        if(value==null){
            setDeviceNote("Inserisci da 1 a 40 caratteri, senza caratteri di controllo.",true);
            return;
        }
        uiPrefs.edit().putString("name",value).apply();
        deviceName.setText(value);
        hideNameEditor();
        setDeviceNote("Nome salvato solo su questo palmare.",false);
    }
    private void hideNameEditor(){
        hideKeyboard(editName);
        nameEditor.setVisibility(View.GONE);
    }
    private void setDeviceNote(String text,boolean error){
        deviceNote.setTextColor(error?ERROR:OK);
        deviceNote.setText(text);
        deviceNote.setVisibility(View.VISIBLE);
    }
    private ClipboardManager clipboard(){
        return (ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE);
    }
    private void copyId(){
        ClipboardManager cp=clipboard();
        if(cp==null){setDeviceNote("Seleziona l’ID per copiarlo.",true);return;}
        try{
            cp.setPrimaryClip(ClipData.newPlainText("ID palmare",client.device));
            setDeviceNote("ID copiato.",false);
        }catch(RuntimeException e){
            setDeviceNote("Seleziona l’ID per copiarlo.",true);
        }
    }
    private void pasteCode(){
        if(busy||client.associated())return;
        ClipboardManager cp=clipboard();
        try{
            ClipData clip=cp==null?null:cp.getPrimaryClip();
            String code=clip==null||clip.getItemCount()!=1?null:ActivationForm.code(clip.getItemAt(0).getText());
            if(code==null){setStatus("Negli appunti non c’è un codice di 6 cifre. Puoi digitarlo qui.",true);return;}
            otp.setText(code);
            otp.setSelection(6);
            setStatus("Codice incollato. Premi Associa palmare.",false);
        }catch(RuntimeException e){
            setStatus("Non riesco a leggere gli appunti. Digita le 6 cifre.",true);
        }
    }
    private void hideKeyboard(View view){
        InputMethodManager keyboard=(InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(view.getWindowToken(),0);
    }
    private void setStatus(String message,boolean error){
        status.setText(message);
        status.setTextColor(error?ERROR:MUTED);
        status.setBackground(surface(error?0xff3d2334:FIELD,11,error?0xff663849:BORDER));
        status.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
    }
    private void toggleReset(){
        if(busy||!client.associated())return;
        resetPanel.setVisibility(resetPanel.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
    }
    private void confirmReset(){
        if(busy||!client.associated()||resetPanel.getVisibility()!=View.VISIBLE)return;
        client.clear();
        if(client.associated()){setStatus("Non ho rimosso la licenza locale. Riprova.",true);return;}
        otp.setText("");
        block("Licenza locale rimossa. Inserisci un nuovo codice generato su Windows.",false);
    }
    private void updateFields(){
        boolean associated=client.associated();
        pairPanel.setVisibility(associated?View.GONE:View.VISIBLE);
        linkedPanel.setVisibility(associated?View.VISIBLE:View.GONE);
        if(!associated)resetPanel.setVisibility(View.GONE);
        for(View action:new View[]{activate,paste,otp,retry,reset,confirmReset}){
            action.setEnabled(!busy);
            action.setAlpha(busy?.55f:1f);
        }
        activate.setText(busy&&!associated?"Associazione in corso…":"Associa palmare");
        retry.setText(busy&&associated?"Verifica in corso…":"Verifica licenza");
    }
    void start(){
        if(client.associated())verify();
        timer.postDelayed(tick,5000);
    }
    boolean usable(){return allowed&&SystemClock.elapsedRealtime()<deadline;}
    void resume(){
        if(allowed&&!usable())block("Verifica licenza necessaria. I dati restano salvati.",true);
        if(client.associated()&&!busy&&(!usable()||deadline-SystemClock.elapsedRealtime()<60000))verify();
    }
    private void submit(){
        if(busy||closed||client.associated())return;
        String code=ActivationForm.code(otp.getText());
        if(code==null){setStatus("Inserisci tutte le 6 cifre del codice.",true);return;}
        hideKeyboard(otp);
        run(true,code);
    }
    void verify(){if(client.associated())run(false,null);}
    private void run(boolean pair,String code){
        if(busy||closed)return;
        busy=true;
        nextCheck=SystemClock.elapsedRealtime()+60000;
        updateFields();
        if(!allowed)setStatus(pair?"Associazione in corso…":"Verifica della licenza in corso…",false);
        final String previousArchive=client.archiveMode();
        worker.execute(()->{
            JSONObject response=null;
            String error=null;
            try{
                if(pair){
                    JSONObject reply=client.call("scanner_associa",version,code);
                    if(!reply.optBoolean("ok"))error=ActivationForm.rejected(reply.optString("errore",reply.optString("error","")));
                    else client.save(reply);
                }
                if(error==null)response=client.call("scanner_verifica",version,null);
            }catch(Exception e){
                error=pair?(client.associated()?"Associazione salvata. Verifica la licenza quando torna la connessione."
                        :"Connessione non riuscita. Controlla su Windows se il palmare risulta già associato prima di generare un altro codice.")
                        :"Verifica non riuscita. Controlla la connessione e riprova.";
            }
            final JSONObject reply=response;
            final String resultError=error;
            host.runOnUiThread(()->{
                if(closed)return;
                busy=false;
                if(pair&&client.associated())otp.setText("");
                updateFields();
                if(resultError!=null){if(!usable())block(resultError,true);return;}
                if(reply!=null&&reply.optBoolean("ok")&&reply.optBoolean("attiva")){
                    long valid=reply.optLong("validForMs",0);
                    if(valid<=0){block("Il servizio non ha confermato la durata della licenza. Contatta l’amministratore.",true);return;}
                    deadline=SystemClock.elapsedRealtime()+Math.min(120000,valid);
                    allowed=true;
                    overlay.setVisibility(View.GONE);
                    host.getWindow().setSoftInputMode(originalKeyboardMode);
                    if(!started){started=true;host.startLicensedWeb();}
                    else if(pair||!previousArchive.equals(client.archiveMode()))host.archiveContextChanged(pair);
                    host.licenseVisible(true);
                }else if(reply!=null&&reply.optBoolean("ok")){
                    block("Licenza non attiva o palmare revocato. Contatta l’amministratore.",true);
                }else if(!usable()){
                    block("Servizio licenze non disponibile. Riprova.",true);
                }
            });
        });
    }
    void block(String message,boolean error){
        allowed=false;
        deadline=0;
        overlay.setVisibility(View.VISIBLE);
        host.getWindow().setSoftInputMode((originalKeyboardMode&~WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST)
                |WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setStatus(message,error);
        updateFields();
        host.licenseVisible(false);
        ScannerActivity.showResults();
    }
    void destroy(){
        closed=true;
        timer.removeCallbacksAndMessages(null);
        worker.shutdownNow();
    }
}
