package se.calz.trepart;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Standalone text chat. Provider traffic goes directly from the phone to the selected service. */
public class OpenRouterActivity extends Activity {
    int BG,INK,MUTED,GREEN,SURFACE,CARD,BORDER;boolean dark;
    static final int ORANGE=0xffff982f;
    boolean onboardingOpen=false;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Handler main=new Handler(Looper.getMainLooper());
    final ArrayList<Button> controls=new ArrayList<>();
    SharedPreferences prefs;
    JSONObject store=new JSONObject();
    final Map<String,JSONArray> catalogs=new HashMap<>();
    final Map<String,String> keys=new HashMap<>();
    final ProviderApi api=new ProviderApi();
    String sid="", target="";
    volatile boolean cancelled=false, dead=false;
    boolean busy=false, storageCorrupt=false, pendingRecreate=false;
    LinearLayout root,feed,attachmentChips; ScrollView scroll;
    JSONArray pendingFiles=new JSONArray();
    Intent queuedShare; boolean shareDialogOpen=false;
    EditText input; TextView status,summary; Button send,continueButton,who;
    int replyLimit=600, contextLimit=16000;
    int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    LinearLayout col(){LinearLayout v=new LinearLayout(this);v.setOrientation(1);return v;}
    TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);return v;}
    GradientDrawable shape(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(24));return d;}
    android.graphics.drawable.Drawable roundedButton(int color){GradientDrawable fill=shape(color);fill.setStroke(dp(1),BORDER);android.graphics.drawable.RippleDrawable ripple=new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(dark?0x33ff982f:0x22a94d00),fill,shape(0xffffffff));return new android.graphics.drawable.InsetDrawable(ripple,dp(3));}
    Button button(String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(null,Typeface.BOLD);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(12),dp(6),dp(12),dp(6));b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{MUTED,INK}));b.setBackground(roundedButton(SURFACE));b.setStateListAnimator(null);b.setElevation(0);return b;}
    void primary(Button b){b.setBackground(roundedButton(ORANGE));b.setTextColor(0xff211409);b.setTypeface(null,Typeface.BOLD);}
    void configureTheme(){String mode=prefs.getString("appearance","dark");dark=mode.equals("dark")||(mode.equals("system")&&(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES);
        BG=dark?0xff101010:0xfffaf7f2;INK=dark?0xfff6f2ed:0xff221e1a;MUTED=dark?0xffb4ada5:0xff71655b;GREEN=dark?ORANGE:0xffa94d00;SURFACE=dark?0xff242424:0xffeee7df;CARD=dark?0xff2d241c:0xffffedda;BORDER=dark?0xff37322c:0xffe0d5c9;setTheme(dark?R.style.TrepartDark:R.style.TrepartLight);
    }
    Button control(String s,Runnable action){Button b=button(s);b.setOnClickListener(v->action.run());controls.add(b);return b;}
    void post(Runnable action){main.post(()->{if(!dead)action.run();});}
    LinearLayout form(){LinearLayout v=col();v.setPadding(dp(20),dp(8),dp(20),dp(12));return v;}
    EditText field(String hint,String value){EditText e=new EditText(this);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(15);e.setHint(hint);e.setText(value);e.setPadding(dp(14),dp(12),dp(14),dp(12));GradientDrawable normal=shape(SURFACE),focused=shape(SURFACE);normal.setStroke(dp(1),BORDER);focused.setStroke(dp(2),GREEN);android.graphics.drawable.StateListDrawable background=new android.graphics.drawable.StateListDrawable();background.addState(new int[]{android.R.attr.state_focused},focused);background.addState(new int[]{},normal);e.setBackground(new android.graphics.drawable.InsetDrawable(background,dp(2)));e.setPadding(dp(16),dp(12),dp(16),dp(12));e.setMinimumHeight(dp(52));return e;}
    void alert(String title,String message){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    Button help(String explanation){Button b=button("?");b.setContentDescription("Förklaring");b.setTextSize(14);b.setTypeface(null,Typeface.BOLD);b.setPadding(0,0,0,0);b.setMinWidth(dp(40));b.setMinimumWidth(dp(40));b.setBackground(roundedButton(CARD));b.setOnClickListener(v->alert("Kort förklaring",explanation));return b;}
    void explained(LinearLayout parent,View field,String explanation){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.addView(field,new LinearLayout.LayoutParams(0,-2,1));row.addView(help(explanation),new LinearLayout.LayoutParams(dp(44),dp(44)));parent.addView(row);}
    static JSONObject obj(){return new JSONObject();}
    static void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(JSONException e){throw new IllegalStateException(e);}}
    JSONObject session(){return store.optJSONObject(sid);}
    JSONArray people(){JSONObject s=session();return s==null?new JSONArray():s.optJSONArray("people");}
    JSONArray messages(){JSONObject s=session();return s==null?new JSONArray():s.optJSONArray("messages");}
    SharedPreferences providerPrefs(ChatProvider provider){return getSharedPreferences(provider.id,0);}
    String key(ChatProvider provider){return keys.getOrDefault(provider.id,"");}
    JSONArray catalog(ChatProvider provider){return catalogs.getOrDefault(provider.id,new JSONArray());}
    ChatProvider provider(JSONObject person){return ChatProvider.get(person.optString("provider","openrouter"));}
    String modelLabel(ChatProvider provider,String id){JSONArray models=catalog(provider);for(int i=0;i<models.length();i++){JSONObject m=models.optJSONObject(i);if(id.equals(m.optString("id")))return m.optString("name",id);}return id.isEmpty()?"Välj modell":id;}

    @Override public void onCreate(Bundle state){
        prefs=getSharedPreferences("openrouter",0);configureTheme();super.onCreate(state);if(state!=null)target=state.getString("target","");
        replyLimit=prefs.getInt("replyLimit",600);contextLimit=prefs.getInt("contextLimit",16000);
        ArrayList<String> loadErrors=new ArrayList<>();
        try {store=HistoryRecovery.parse(prefs.getString("sessions","{}"));sid=prefs.getString("sid","");}
        catch(Exception e){storageCorrupt=true;loadErrors.add("Den lokala historiken kunde inte läsas. Den sparade datan har inte skrivits över.");}
        if(storageCorrupt){showHistoryRecovery();return;}
        for(ChatProvider provider:ChatProvider.ALL){
            try{keys.put(provider.id,RouterKeyStore.read(providerPrefs(provider)));}catch(Exception e){loadErrors.add("Nyckeln för "+provider.name+" kunde inte låsas upp. Ange den igen under ⋯.");}
            JSONArray models=new JSONArray();try{JSONArray cached=new JSONArray(providerPrefs(provider).getString("models","[]"));for(int i=0;i<cached.length();i++){JSONObject m=cached.getJSONObject(i);if(chatModel(m))models.put(m);}}catch(Exception ignored){}
            catalogs.put(provider.id,models);
        }
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root=col();root.setBackgroundColor(BG);setContentView(root);
        root.setOnApplyWindowInsetsListener((v,insets)->{int topInset,bottomInset;if(Build.VERSION.SDK_INT>=30){android.graphics.Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());topInset=b.top;bottomInset=b.bottom;}else{topInset=insets.getSystemWindowInsetTop();bottomInset=insets.getSystemWindowInsetBottom();}root.setPadding(dp(14),topInset,dp(14),bottomInset);return insets;});
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(control("☰",this::history),new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=text("Trepart API",25,INK);title.setTypeface(null,Typeface.BOLD);title.setPadding(dp(12),0,0,0);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(control("＋",this::newChat),new LinearLayout.LayoutParams(dp(48),dp(48)));
        top.addView(control("⋯",this::settings),new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(top);
        summary=text("",12,MUTED);summary.setPadding(dp(6),dp(6),dp(6),dp(6));root.addView(summary);
        root.addView(control("Deltagare · roller · svarsordning",this::participants),new LinearLayout.LayoutParams(-1,dp(44)));
        scroll=new ScrollView(this);feed=col();feed.setPadding(0,dp(12),0,dp(16));scroll.addView(feed);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        status=text("",12,MUTED);status.setPadding(dp(6),dp(6),dp(6),dp(6));root.addView(status);
        LinearLayout actions=new LinearLayout(this);who=control("Alla i turordning ▾",this::pickTarget);continueButton=control("Fortsätt",()->{if(panelMode())configurePanel();else runTurn(false);});
        actions.addView(who,new LinearLayout.LayoutParams(0,dp(44),2));actions.addView(continueButton,new LinearLayout.LayoutParams(0,dp(44),1));root.addView(actions);
        LinearLayout materialActions=new LinearLayout(this);materialActions.addView(control("Klistra in text",this::pasteDocument),new LinearLayout.LayoutParams(0,dp(44),1));materialActions.addView(control("Välj fil",this::pickFiles),new LinearLayout.LayoutParams(0,dp(44),1));root.addView(materialActions);
        HorizontalScrollView fileScroll=new HorizontalScrollView(this);attachmentChips=new LinearLayout(this);fileScroll.addView(attachmentChips);root.addView(fileScroll);
        LinearLayout compose=new LinearLayout(this);compose.setGravity(Gravity.BOTTOM);input=field("Skriv din fråga…","");input.setMaxLines(5);input.setInputType(131073);
        compose.addView(input,new LinearLayout.LayoutParams(0,-2,1));send=button("Fråga alla");primary(send);send.setOnClickListener(v->{if(busy)stop();else runTurn(true);});compose.addView(send,new LinearLayout.LayoutParams(dp(112),dp(52)));root.addView(compose);
        if(session()==null && store.length()>0)sid=store.keys().next();
        restoreDraft();
        render();renderPendingFiles();
        if(!loadErrors.isEmpty())alert("Kontrollera inställningarna",String.join("\n\n",loadErrors));
        if(isShare(getIntent())&&(getIntent().getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)==0&&(state==null||!state.getBoolean("shareHandled")))queuedShare=new Intent(getIntent());
        boolean hasKey=!key(ChatProvider.OPENROUTER).isEmpty()||!key(ChatProvider.VENICE).isEmpty();
        if(hasKey&&!prefs.getBoolean("onboardingDone",false))prefs.edit().putBoolean("onboardingDone",true).apply();
        if(!prefs.getBoolean("onboardingDone",false))post(this::welcome);
        else if(queuedShare!=null)showIncomingShare();
        else if(!hasKey)status.setText("Lägg till en API-nyckel under ⋯ när du vill börja.");
        else if(!key(ChatProvider.OPENROUTER).isEmpty()&&catalog(ChatProvider.OPENROUTER).length()==0)fetchModels(ChatProvider.OPENROUTER);
        else if(!key(ChatProvider.VENICE).isEmpty()&&catalog(ChatProvider.VENICE).length()==0)fetchModels(ChatProvider.VENICE);
    }
    void showHistoryRecovery(){
        LinearLayout screen=form();screen.setBackgroundColor(BG);ScrollView recoveryScroll=new ScrollView(this);recoveryScroll.setBackgroundColor(BG);recoveryScroll.addView(screen);setContentView(recoveryScroll);
        screen.addView(text("Historiken behöver återställas",24,INK));
        screen.addView(text("Din sparade historik kunde inte läsas. Chatt är pausad så att inga nya svar går förlorade. Den gamla historiken har inte ändrats.",16,INK));
        screen.addView(text("Du kan börja med en tom historik efter att appen har sparat en separat kopia av den gamla historiken och dina utkast på telefonen. Kopian återställer inte samtalen automatiskt. API-nycklarna behålls.",15,MUTED));
        Button recover=button("Säkerhetskopiera och börja om");screen.addView(recover);
        recover.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Börja med tom historik?")
            .setMessage("Gamla samtal och utkast arkiveras i appens privata lagring innan en tom historik sparas. Avinstallera inte appen om du vill behålla kopian.")
            .setNegativeButton("Avbryt",null).setPositiveButton("Säkerhetskopiera och börja om",(d,n)->{
                recover.setEnabled(false);
                try{
                    Map<String,?> all=prefs.getAll();
                    JSONObject backup=obj();put(backup,"sessions",all.containsKey("sessions")?String.valueOf(all.get("sessions")):"{}");put(backup,"sid",all.containsKey("sid")?String.valueOf(all.get("sid")):"");put(backup,"drafts",all.containsKey("drafts")?String.valueOf(all.get("drafts")):"{}");
                    HistoryRecovery.recover(new File(getFilesDir(),"history-recovery"),backup.toString(),
                        ()->prefs.edit().putString("sessions","{}").putString("sid","").remove("drafts").commit());
                    recreate();
                }catch(Exception e){recover.setEnabled(true);alert("Återställningen stoppades",e.getMessage()==null?"Historiken är fortfarande låst. Försök igen.":e.getMessage());}
            }).show());
        Button close=button("Stäng utan ändringar");close.setOnClickListener(v->finish());screen.addView(close);
    }
    void save(){if(storageCorrupt)return;prefs.edit().putString("sessions",store.toString()).putString("sid",sid).apply();}
    void setBusy(boolean value){busy=value;for(Button b:controls)b.setEnabled(!value);input.setEnabled(!value);send.setText(value?"Stopp":panelMode()?"Fråga panel":target.isEmpty()?"Fråga alla":"Fråga AI");send.setEnabled(true);renderPendingFiles();if(!value){if(pendingRecreate){pendingRecreate=false;saveDraft();recreate();return;}post(this::showIncomingShare);}}
    @Override public void onConfigurationChanged(android.content.res.Configuration newConfig){super.onConfigurationChanged(newConfig);if(prefs!=null&&prefs.getString("appearance","dark").equals("system")){boolean nextDark=(newConfig.uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;if(nextDark!=dark){if(busy)pendingRecreate=true;else if(!storageCorrupt){saveDraft();recreate();}}}}
    boolean panelMode(){return session()!=null&&session().optBoolean("panel");}
    String targetLabel(){if(panelMode())return "Panel · oberoende svar ▾";if(target.isEmpty())return "Alla i turordning ▾";JSONArray p=people();for(int i=0;i<p.length();i++){JSONObject person=p.optJSONObject(i);if(target.equals(person.optString("id")))return "Bara "+person.optString("name")+" ▾";}return "En deltagare ▾";}
    void render(){
        if(!busy)send.setText(panelMode()?"Fråga panel":target.isEmpty()?"Fråga alla":"Fråga AI");
        continueButton.setText(panelMode()?"Panelval":"Fortsätt");
        JSONArray p=people();summary.setText("DU + "+p.length()+" AI · SPARAS PÅ TELEFONEN");
        if(panelMode())summary.setText("PANEL · NY FRÅGA UTAN CHATTHISTORIK");
        who.setText(targetLabel());feed.removeAllViews();
        JSONArray list=messages();
        if(list.length()==0){
            TextView eyebrow=text("FLERA MODELLER · DINA NYCKLAR",11,GREEN);eyebrow.setLetterSpacing(.1f);eyebrow.setPadding(dp(12),dp(20),0,0);feed.addView(eyebrow);TextView h=text(panelMode()?"Flera svar. En slutsats.":"Tänk tillsammans.",30,INK);h.setTypeface(null,Typeface.BOLD);h.setPadding(dp(12),dp(30),0,dp(18));feed.addView(h);
            TextView help=text(panelMode()?"Skriv en fristående fråga. Valda modeller svarar oberoende. Domaren väger ihop anonymiserade svar. Endast den nya frågan och nya bilagor skickas.":session()==null?"Börja med ＋ och välj dina AI-deltagare.\nGe dem en fråga, en text eller ett dokument.":"Välj modeller och roller under Deltagare.\nGe dem sedan en fråga eller ett dokument.\n\nEn svarar i taget. Alla bidrar med sitt perspektiv.",16,MUTED);help.setPadding(dp(12),0,dp(12),0);feed.addView(help);
        }else for(int i=0;i<list.length();i++){
            JSONObject m=list.optJSONObject(i);LinearLayout block=col();block.setPadding(dp(14),dp(12),dp(14),dp(16));
            block.setBackground(shape(m.optString("sender").equals("user")?CARD:SURFACE));
            TextView author=text(m.optString("name")+(m.optString("model").isEmpty()?"":" · "+provider(m).name+" · "+m.optString("model")),12,GREEN);author.setTypeface(null,Typeface.BOLD);block.addView(author);
            TextView content=text(m.optString("content"),17,INK);content.setTextIsSelectable(true);content.setPadding(0,dp(6),0,0);block.addView(content);
            if(m.optString("sender").equals("user")){Button reuse=button("Återanvänd fråga");reuse.setEnabled(!busy);reuse.setOnClickListener(v->reuseQuestion(m));block.addView(reuse);}
            if(m.optBoolean("panel_source")){content.setVisibility(View.GONE);Button expand=button("Visa originalsvar ▾");expand.setOnClickListener(v->{boolean show=content.getVisibility()!=View.VISIBLE;content.setVisibility(show?View.VISIBLE:View.GONE);expand.setText(show?"Dölj originalsvar ▴":"Visa originalsvar ▾");});block.addView(expand);}
            JSONArray attachments=m.optJSONArray("attachments");if(attachments!=null)for(int j=0;j<attachments.length();j++){
                JSONObject file=attachments.optJSONObject(j);Button preview=button("📎 "+file.optString("name"));preview.setOnClickListener(v->previewFile(file));block.addView(preview);
            }
            JSONObject usage=m.optJSONObject("usage");if(usage!=null){String u=usage.optInt("prompt_tokens")+" in · "+usage.optInt("completion_tokens")+" ut";
                if(usage.has("cost")&&!usage.isNull("cost"))u+=String.format(Locale.US," · $%.5f",usage.optDouble("cost"));block.addView(text(u,11,MUTED));}
            if(m.optString("finish_reason").equals("length"))block.addView(text("Svaret nådde längdgränsen.",12,MUTED));
            LinearLayout.LayoutParams spacing=new LinearLayout.LayoutParams(-1,-2);spacing.setMargins(0,0,0,dp(12));feed.addView(block,spacing);}
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    void newChat(){
        if(storageCorrupt)return;
        final boolean first=session()==null;
        String[] counts=new String[8];for(int i=0;i<8;i++)counts[i]=(i+1)+" AI-deltagare";
        final int[] count={4};new AlertDialog.Builder(this).setTitle("Du + hur många AI?").setMessage("Varje deltagare gör ett eget modellanrop när du frågar alla.")
            .setSingleChoiceItems(counts,3,(d,n)->count[0]=n+1).setPositiveButton("Skapa",(d,n)->{
                JSONObject s=obj();JSONArray p=new JSONArray();for(int i=0;i<count[0];i++)p.put(newPerson(i));
                put(s,"people",p);put(s,"messages",new JSONArray());put(s,"title","Nytt samtal");put(s,"created",System.currentTimeMillis());
                saveDraft();sid=UUID.randomUUID().toString();put(store,sid,s);target="";if(!first){input.setText("");pendingFiles=new JSONArray();}renderPendingFiles();save();saveDraft();render();participants();
            }).setNegativeButton("Avbryt",null).show();
    }
    JSONObject newPerson(int n){JSONObject p=obj();put(p,"id",UUID.randomUUID().toString());put(p,"name","AI "+(n+1));put(p,"model","");put(p,"role","");return p;}
    JSONObject nextUniquePerson(JSONArray existing){int k=1;while(true){String candidate="AI "+k;boolean used=false;for(int i=0;i<existing.length();i++)if(existing.optJSONObject(i).optString("name").equalsIgnoreCase(candidate)){used=true;break;}if(!used)return newPerson(k-1);k++;}}
    void history(){ArrayList<String> ids=new ArrayList<>();store.keys().forEachRemaining(ids::add);ids.sort((a,b)->Long.compare(store.optJSONObject(b).optLong("created"),store.optJSONObject(a).optLong("created")));
        String[] names=new String[ids.size()];for(int i=0;i<ids.size();i++)names[i]=store.optJSONObject(ids.get(i)).optString("title");
        new AlertDialog.Builder(this).setTitle("Samtal på telefonen").setItems(names,(d,n)->{saveDraft();sid=ids.get(n);target="";restoreDraft();renderPendingFiles();save();render();status.setText("Samtalet är öppnat.");}).setPositiveButton("Nytt samtal",(d,n)->newChat()).setNegativeButton("Stäng",null).show();}
    void participants(){if(session()==null){newChat();return;}
        LinearLayout list=form();JSONArray p=people();AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Svarsordning · "+p.length()+" AI").setMessage("Alla svarar i listordning. Flytta med ↑. Varje svar skickas vidare till nästa modell.").setNegativeButton("Klart",null).create();
        for(int i=0;i<p.length();i++){final int index=i;JSONObject person=p.optJSONObject(i);LinearLayout row=new LinearLayout(this);
            Button edit=button((i+1)+". "+person.optString("name")+"\n"+provider(person).name+" · "+modelLabel(provider(person),person.optString("model"))+"\n"+(person.optString("role").isEmpty()?"Eget perspektiv":person.optString("role")));
            edit.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);row.addView(edit,new LinearLayout.LayoutParams(0,-2,1));edit.setOnClickListener(v->{dialog.dismiss();editPerson(index);});
            Button up=button("↑");up.setEnabled(i>0);row.addView(up,new LinearLayout.LayoutParams(dp(48),-1));up.setOnClickListener(v->{JSONObject prev=p.optJSONObject(index-1);try{p.put(index-1,p.get(index));p.put(index,prev);}catch(Exception e){throw new IllegalStateException(e);}save();dialog.dismiss();participants();});list.addView(row);
        }
        Button add=button("＋ Lägg till AI");add.setEnabled(p.length()<8);list.addView(add);add.setOnClickListener(v->{p.put(nextUniquePerson(p));save();render();dialog.dismiss();editPerson(p.length()-1);});
        list.addView(text("Ordningen ovan används för Alla. Tryck ↑ för att flytta en deltagare. Varje deltagare får ett eget modellanrop.",13,MUTED));
        ScrollView wrap=new ScrollView(this);wrap.addView(list);dialog.setView(wrap);dialog.show();}
    interface ModelSelected {void accept(String id);}
    void editPerson(int index){final JSONArray targetPeople=people();if(index<0||index>=targetPeople.length())return;JSONObject p=targetPeople.optJSONObject(index);LinearLayout f=form();EditText name=field("Namn",p.optString("name"));name.setSingleLine();name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});f.addView(name);
        final ChatProvider[] selectedProvider={provider(p)};
        final String[] model={p.optString("model")};Button providerButton=button(selectedProvider[0].name+" ▾");explained(f,providerButton,"Välj tjänsten som fakturerar och skickar frågan vidare till modellen.");
        Button select=button(modelLabel(selectedProvider[0],model[0])+" ▾");explained(f,select,"Välj vilken modell den här deltagaren använder. Olika deltagare kan ha olika modeller.");
        providerButton.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Leverantör").setItems(new String[]{"OpenRouter","Venice"},(d,n)->{
            ChatProvider next=ChatProvider.ALL[n];if(next!=selectedProvider[0]){selectedProvider[0]=next;model[0]="";providerButton.setText(next.name+" ▾");select.setText("Välj modell ▾");}
        }).show());
        select.setOnClickListener(v->pickModel(selectedProvider[0],id->{model[0]=id;select.setText(modelLabel(selectedProvider[0],id)+" ▾");}));
        EditText role=field("Kort roll, t.ex. granska antaganden",p.optString("role"));role.setMinLines(2);role.setMaxLines(4);role.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        Button presets=button("Välj rollförslag ▾");f.addView(presets);String[] roles={"Eget perspektiv","Moderator","Kritiker","Idéspruta","Faktagranskare","Sammanfattare"};
        String[] prompts={"","Led diskussionen: rama in frågan och föreslå vad nästa deltagare bör granska. Håll dig kort.","Granska antaganden, risker och svaga argument. Föreslå förbättringar.","Föreslå kreativa alternativ och konkreta idéer.","Granska påståenden och skilj belägg från antaganden. Var tydlig när du inte kan verifiera något.","Sammanfatta samsyn, motsättningar och nästa steg kortfattat."};
        presets.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Roll").setItems(roles,(d,n)->role.setText(prompts[n])).show());explained(f,role,"Rollen styr hur deltagaren tar sig an frågan, till exempel som kritiker eller faktagranskare. Den ersätter inte modellens egna begränsningar.");
        ScrollView wrap=new ScrollView(this);wrap.addView(f);AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Deltagare "+(index+1)).setMessage("Välj namn, tjänst, modell och hur deltagaren ska bidra.").setView(wrap).setPositiveButton("Spara",null).setNegativeButton("Avbryt",null);
        if(targetPeople.length()>1)b.setNeutralButton("Ta bort",(d,n)->{targetPeople.remove(index);target="";save();render();participants();});
        AlertDialog dialog=b.create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{String value=name.getText().toString().trim();
            if(value.isEmpty()||value.equalsIgnoreCase("Du")){name.setError("Välj ett namn som inte är Du.");return;}
            for(int i=0;i<targetPeople.length();i++)if(i!=index&&targetPeople.optJSONObject(i).optString("name").equalsIgnoreCase(value)){name.setError("Namnet används redan.");return;}
            if(model[0].isEmpty()){alert("Välj modell","Välj en modell för deltagaren.");return;}
            put(p,"name",value);put(p,"provider",selectedProvider[0].id);put(p,"model",model[0]);put(p,"role",role.getText().toString().trim());save();render();dialog.dismiss();participants();}));dialog.show();}
    boolean chatModel(JSONObject model){return ChatProvider.chatModel(model);}
    String price(JSONObject m){JSONObject p=m.optJSONObject("pricing");if(p==null)return "Pris saknas";
        try{double in=Double.parseDouble(p.getString("prompt")),out=Double.parseDouble(p.getString("completion"));
            if(in<0||out<0||Double.isNaN(in)||Double.isNaN(out))return "Pris varierar";
            return String.format(Locale.US,"$%.3f in / $%.3f ut · per 1M tokens",in*1000000,out*1000000);}catch(Exception e){return "Pris varierar";}}
    void pickModel(ChatProvider provider,ModelSelected selected){JSONArray models=catalog(provider);if(models.length()==0){alert("Modellistan saknas","Hämta modeller under ⋯ → "+provider.name+" först. Venice-katalogen kan läsas utan nyckel.");return;}
        LinearLayout f=form();EditText search=field("Sök modell eller leverantör","");search.setSingleLine();f.addView(search);
        TextView count=text("",12,MUTED);f.addView(count);f.addView(help("Priset är leverantörens visade listpris per miljon tokens. Faktisk kostnad och tillgänglighet styrs av ditt konto och modellens leverantör."));ListView list=new ListView(this);f.addView(list,new LinearLayout.LayoutParams(-1,dp(360)));
        ArrayList<JSONObject> filtered=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,labels){@Override public View getView(int position,View convert,android.view.ViewGroup parent){TextView row=(TextView)super.getView(position,convert,parent);row.setTextColor(INK);row.setTextSize(14);row.setPadding(dp(12),dp(12),dp(12),dp(12));return row;}};list.setAdapter(adapter);
        Runnable filter=()->{String query=search.getText().toString().toLowerCase(Locale.ROOT);filtered.clear();labels.clear();
            for(int i=0;i<models.length();i++){JSONObject m=models.optJSONObject(i);if((m.optString("name")+" "+m.optString("id")).toLowerCase(Locale.ROOT).contains(query)){filtered.add(m);labels.add(m.optString("name")+"\n"+m.optString("id")+"\n"+price(m)+(ChatProvider.privacy(m).isEmpty()?"":"\n"+ChatProvider.privacy(m)));}}
            count.setText(filtered.size()+" av "+models.length()+" modeller · listpris, ev. tillägg tillkommer");adapter.notifyDataSetChanged();};
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){filter.run();}public void afterTextChanged(Editable e){}});filter.run();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(provider.name+" · modeller").setView(f).setNegativeButton("Stäng",null).create();
        list.setOnItemClickListener((parent,v,pos,id)->{selected.accept(filtered.get(pos).optString("id"));dialog.dismiss();});dialog.show();}
    void pickTarget(){if(people().length()==0){newChat();return;}String[] names=new String[people().length()+2];names[0]="Chatt · alla i turordning";names[1]="Panel · oberoende svar + domare";for(int i=0;i<people().length();i++)names[i+2]="Bara "+people().optJSONObject(i).optString("name");
        new AlertDialog.Builder(this).setTitle("Svarsläge").setItems(names,(d,n)->{if(n==1){configurePanel();return;}put(session(),"panel",false);target=n==0?"":people().optJSONObject(n-2).optString("id");save();render();}).show();}
    void configurePanel(){
        JSONArray people=people();String[] labels=new String[people.length()];boolean[] checked=new boolean[people.length()];JSONArray saved=session().optJSONArray("panel_members");
        for(int i=0;i<people.length();i++){JSONObject p=people.optJSONObject(i);labels[i]=p.optString("name")+" · "+modelLabel(provider(p),p.optString("model"));checked[i]=saved==null; if(saved!=null)for(int j=0;j<saved.length();j++)if(p.optString("id").equals(saved.optString(j)))checked[i]=true;}
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Panel · välj minst två").setMultiChoiceItems(labels,checked,(d,n,on)->checked[n]=on).setPositiveButton("Välj domare",null).setNegativeButton("Avbryt",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{JSONArray ids=new JSONArray();for(int i=0;i<checked.length;i++)if(checked[i])ids.put(people.optJSONObject(i).optString("id"));if(ids.length()<2){alert("Minst två modeller","Lägg till fler under Deltagare om det behövs.");return;}
            new AlertDialog.Builder(this).setTitle("Domarens leverantör").setItems(new String[]{"OpenRouter","Venice"},(dd,n)->pickModel(ChatProvider.ALL[n],id->{JSONObject judge=obj();put(judge,"id","panel_judge");put(judge,"name","Domaren · panelsvar");put(judge,"provider",ChatProvider.ALL[n].id);put(judge,"model",id);put(session(),"panel_judge",judge);put(session(),"panel_members",ids);put(session(),"panel",true);target="";save();render();status.setText("Domare: "+modelLabel(ChatProvider.ALL[n],id)+" · "+ids.length()+" svar + 1 bedömning per fråga");dialog.dismiss();})).setNegativeButton("Avbryt",null).show();}));dialog.show();
    }
    boolean panelSelected(JSONObject p){JSONArray ids=session().optJSONArray("panel_members");if(ids!=null)for(int i=0;i<ids.length();i++)if(p.optString("id").equals(ids.optString(i)))return true;return false;}
    void settings(){new AlertDialog.Builder(this).setTitle("Leverantörer och inställningar")
        .setItems(new String[]{"OpenRouter · "+(key(ChatProvider.OPENROUTER).isEmpty()?"ingen nyckel":"ansluten"),"Venice · "+(key(ChatProvider.VENICE).isEmpty()?"ingen nyckel":"ansluten"),"Tokenbudget och historik","Utseende","Lägg till API-nycklar"},(d,n)->{
            if(n<2)providerSettings(ChatProvider.ALL[n]);else if(n==2)limits();else if(n==3)appearance();else welcome();}).setNegativeButton("Stäng",null).show();}
    void appearance(){String current=prefs.getString("appearance","dark");String[] values={"dark","light","system"};int selected=Arrays.asList(values).indexOf(current);
        new AlertDialog.Builder(this).setTitle("Utseende").setMessage("Välj ett tema för Treparts färger och text.").setSingleChoiceItems(new String[]{"Mörkt · svart och orange","Ljust · varmt och orange","Följ telefonens tema"},selected,(d,n)->{if(!values[n].equals(current)){saveDraft();prefs.edit().putString("appearance",values[n]).apply();d.dismiss();recreate();}else d.dismiss();}).setNegativeButton("Stäng",null).show();}
    void welcome(){if(onboardingOpen||busy)return;onboardingOpen=true;LinearLayout f=form();
        TextView badge=text("DINA MODELLER. DITT SAMTAL.",11,GREEN);badge.setLetterSpacing(.1f);badge.setPadding(0,0,0,dp(12));f.addView(badge);f.addView(help("En API-nyckel låter Trepart hämta modellistan och skicka dina frågor till den tjänsten. Lägg till nycklar för de tjänster du vill använda; du kan komplettera senare."));
        f.addView(text("Lägg till en eller flera API-nycklar. En nyckel ger tillgång till flera modeller hos samma leverantör.",16,INK));
        final Map<String,EditText> fields=new HashMap<>();
        for(ChatProvider provider:ChatProvider.ALL){TextView label=text(provider.name,17,INK);label.setTypeface(null,Typeface.BOLD);label.setPadding(0,dp(18),0,dp(4));f.addView(label);
            f.addView(text(key(provider).isEmpty()?(provider==ChatProvider.VENICE?"Valfri · modellistan kan läsas utan konto":"Välj bland modeller från flera leverantörer"):"✓ Nyckel sparad · lämna tomt för att behålla",12,MUTED));
            EditText field=field(provider.name+" API-nyckel","");field.setSingleLine();field.setInputType(129);field.setSaveEnabled(false);field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4096)});fields.put(provider.id,field);explained(f,field,provider==ChatProvider.VENICE?"Venice-nyckeln används bara för Venice-modeller. Du kan bläddra i den offentliga modellistan utan konto.":"OpenRouter-nyckeln ger tillgång till modeller från flera modellföretag via samma tjänst.");
        }
        TextView note=text("Nycklarna sparas krypterat på telefonen. Du betalar användningen hos respektive leverantör. Fler nycklar kan läggas till senare under ⋯.",12,MUTED);note.setPadding(0,dp(16),0,dp(8));f.addView(note);
        f.setFocusableInTouchMode(true);f.requestFocus();ScrollView wrap=new ScrollView(this);wrap.addView(f);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(prefs.getBoolean("onboardingDone",false)?"Dina API-nycklar":"Välkommen till Trepart").setView(wrap).setPositiveButton("Spara och fortsätt",null).setNegativeButton("Senare",(d,n)->prefs.edit().putBoolean("onboardingDone",true).apply()).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnCancelListener(d->prefs.edit().putBoolean("onboardingDone",true).apply());
        dialog.setOnDismissListener(d->{onboardingOpen=false;post(this::showIncomingShare);});
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{
            ArrayList<ChatProvider> selected=new ArrayList<>();Map<String,String> entered=new HashMap<>();
            for(ChatProvider provider:ChatProvider.ALL){String value=fields.get(provider.id).getText().toString().trim();if(!value.isEmpty()&&!value.matches("[\\x21-\\x7E]+")){fields.get(provider.id).setError("Nyckeln får bara innehålla vanliga ASCII-tecken utan mellanslag.");return;}if(!value.isEmpty())entered.put(provider.id,value);if(!value.isEmpty()||!key(provider).isEmpty())selected.add(provider);}
            if(selected.isEmpty()){fields.get("openrouter").setError("Lägg till minst en nyckel, eller välj Senare.");return;}
            try{for(ChatProvider provider:selected){String value=entered.get(provider.id);if(value!=null){RouterKeyStore.save(providerPrefs(provider),value);keys.put(provider.id,value);catalogs.remove(provider.id);providerPrefs(provider).edit().remove("models").apply();}}
                prefs.edit().putBoolean("onboardingDone",true).apply();setBusy(true);cancelled=false;dialog.dismiss();refreshSetup(selected);
            }catch(Exception e){alert("Nyckeln kunde inte sparas",safeError(e));}
        }));dialog.show();
    }
    void refreshSetup(ArrayList<ChatProvider> selected){Map<String,String> credentials=new HashMap<>(keys);status.setText("Hämtar dina modeller…");
        worker.execute(()->{ArrayList<String> errors=new ArrayList<>();Map<String,JSONArray> loaded=new HashMap<>();
            for(ChatProvider provider:selected){if(cancelled)break;try{loaded.put(provider.id,provider.catalog(api.request(provider,provider.modelsPath,null,credentials.get(provider.id),()->cancelled)));}catch(Exception e){if(!cancelled)errors.add(e.getMessage()==null?provider.name+": anslutningen misslyckades":e.getMessage());}}
            post(()->{for(ChatProvider provider:selected)if(loaded.containsKey(provider.id)){JSONArray result=loaded.get(provider.id);catalogs.put(provider.id,result);providerPrefs(provider).edit().putString("models",result.toString()).apply();}
                setBusy(false);status.setText(cancelled?"Hämtningen avbröts. Nycklarna är sparade.":"Nycklar sparade · välj deltagare och modeller för att börja.");
                if(!errors.isEmpty())alert("Kontrollera anslutningen",safeError(new IOException(String.join("\n\n",errors))));
                else if(!cancelled&&session()==null&&queuedShare==null)newChat();
            });
        });
    }
    void providerSettings(ChatProvider provider){
        new AlertDialog.Builder(this).setTitle(provider.name).setItems(new String[]{key(provider).isEmpty()?"Lägg till API-nyckel":"Byt / ta bort API-nyckel","Hämta modellista ("+catalog(provider).length()+")","Om integritet"},(d,n)->{
            if(n==0)keyDialog(provider);else if(n==1)fetchModels(provider);else alert("Integritet",provider==ChatProvider.VENICE?
                "Modellistan visar Venices märkning Private eller Anonymiserad. E2EE aktiveras inte av Trepart. I en blandad chatt skickas samtalsutdraget också till övriga valda leverantörer. Autentiserad chatt med Venice är ännu inte verifierad i denna version.":
                "Samtalsutdraget skickas till OpenRouter och modellens leverantör. Deras inställningar och villkor gäller.");
        }).setNegativeButton("Stäng",null).show();
    }
    void keyDialog(ChatProvider provider){SharedPreferences storage=providerPrefs(provider);LinearLayout f=form();f.addView(text("Nyckeln krypteras på telefonen och skickas bara till "+provider.name+". Meddelanden skickas till tjänsten och vald modellleverantör. API-användning debiteras på ditt konto.",14,MUTED));
        EditText keyField=field(key(provider).isEmpty()?"Klistra in API-nyckel":"Klistra in en ny nyckel","");keyField.setSingleLine();keyField.setInputType(129);keyField.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);keyField.setSaveEnabled(false);f.addView(keyField);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(provider.name+" API-nyckel").setView(f).setPositiveButton("Spara och hämta",null).setNeutralButton("Ta bort",(d,n)->{
            try{RouterKeyStore.save(storage,"");keys.remove(provider.id);catalogs.remove(provider.id);storage.edit().remove("models").apply();status.setText(provider.name+": nyckeln är borttagen.");}catch(Exception e){alert("Kunde inte spara",safeError(e));}
        }).setNegativeButton("Avbryt",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{String value=keyField.getText().toString().trim();if(value.isEmpty()||!value.matches("[\\x21-\\x7E]+")){keyField.setError("Ange en API-nyckel med vanliga ASCII-tecken utan mellanslag.");return;}
            try{RouterKeyStore.save(storage,value);keys.put(provider.id,value);catalogs.remove(provider.id);storage.edit().remove("models").apply();dialog.dismiss();fetchModels(provider);}catch(Exception e){alert("Kunde inte spara",safeError(e));}}));dialog.show();}
    void limits(){LinearLayout f=form();f.addView(text("Tokenbudget per AI-svar. Både modellens resonemang och det synliga svaret räknas in. En högre budget kan ge längre svar och högre kostnad.",14,MUTED));
        EditText reply=field("600",String.valueOf(replyLimit));reply.setInputType(2);explained(f,reply,"Gränsen gäller varje AI-svar. Resonemang kan använda en del av budgeten innan modellen skriver sitt synliga svar. Mer tokens kan öka kostnaden.");f.addView(text("Historik per anrop: högst 40 senaste meddelanden och nedanstående antal tecken. Äldre text utelämnas, men sparas i chatten. Bifogade filer skickas alltid i sin helhet utöver denna gräns (högst 60 000 tecken).",14,MUTED));
        EditText context=field("16000",String.valueOf(contextLimit));context.setInputType(2);explained(f,context,"Begränsar äldre chatttext som skickas med varje fråga. Äldre meddelanden ligger kvar i chatten men kan utelämnas från modellens vy. Dokument skickas separat inom dokumentgränsen.");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Tokenbudget och historik").setView(f).setPositiveButton("Spara",null).setNegativeButton("Avbryt",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{try{int r=Integer.parseInt(reply.getText().toString()),c=Integer.parseInt(context.getText().toString());
            if(r<128||r>8192||c<2000||c>100000)throw new Exception();replyLimit=r;contextLimit=c;prefs.edit().putInt("replyLimit",r).putInt("contextLimit",c).apply();dialog.dismiss();
        }catch(Exception e){alert("Kontrollera gränserna","Svar: 128–8192 tokens. Historik: 2 000–100 000 tecken. Modellens egen gräns gäller också.");}}));dialog.show();}
    void fetchModels(ChatProvider provider){if(key(provider).isEmpty()&&!provider.publicCatalog()){keyDialog(provider);return;}setBusy(true);cancelled=false;status.setText("Hämtar "+provider.name+"-modeller…");final String credential=key(provider);
        worker.execute(()->{try{JSONArray result=provider.catalog(api.request(provider,provider.modelsPath,null,credential,()->cancelled));
            if(cancelled){post(()->{setBusy(false);status.setText("Hämtningen avbröts.");});return;}
            post(()->{catalogs.put(provider.id,result);providerPrefs(provider).edit().putString("models",result.toString()).apply();setBusy(false);status.setText(provider.name+": "+result.length()+" modeller"+(credential.isEmpty()?" · offentlig katalog, nyckel krävs för chatt":" · välj under Deltagare"));});
        }catch(Exception e){post(()->{setBusy(false);status.setText(cancelled?"Hämtningen avbröts.":"Modellistan kunde inte hämtas.");if(!cancelled)alert(provider.name,safeError(e));});}});}
    String safeError(Exception e){String s=e.getMessage();if(s==null)s="Anslutningen misslyckades.";for(String key:keys.values())if(!key.isEmpty())s=s.replace(key,"[nyckel]");return s.length()>600?s.substring(0,600):s;}
    void stop(){cancelled=true;send.setEnabled(false);status.setText("Stoppar omgången… Redan påbörjade anrop kan debiteras.");api.stop();}
    void previewFile(JSONObject file){ScrollView wrap=new ScrollView(this);TextView content=text(file.optString("content"),15,INK);content.setTextIsSelectable(true);content.setPadding(dp(18),dp(10),dp(18),dp(10));wrap.addView(content);new AlertDialog.Builder(this).setTitle(file.optString("name")).setView(wrap).setPositiveButton("Stäng",null).show();}
    void renderPendingFiles(){if(attachmentChips==null)return;attachmentChips.removeAllViews();for(int i=0;i<pendingFiles.length();i++){
        final int index=i;JSONObject file=pendingFiles.optJSONObject(i);LinearLayout card=col();card.setPadding(dp(12),dp(6),dp(12),dp(6));card.setBackground(shape(CARD));
        TextView title=text(file.optString("name"),14,INK);title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);card.addView(title);
        String content=file.optString("content");card.addView(text(String.format(Locale.US,"%,d tecken · %.1f kB",content.length(),content.getBytes(StandardCharsets.UTF_8).length/1024.0),11,MUTED));
        LinearLayout actions=new LinearLayout(this);Button preview=button("Visa"),remove=button("Ta bort");preview.setOnClickListener(v->previewFile(file));remove.setEnabled(!busy);remove.setOnClickListener(v->{pendingFiles.remove(index);renderPendingFiles();saveDraft();});actions.addView(preview,new LinearLayout.LayoutParams(0,dp(40),1));actions.addView(remove,new LinearLayout.LayoutParams(0,dp(40),1));card.addView(actions);
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(dp(250),-2);layout.setMargins(0,0,dp(8),0);attachmentChips.addView(card,layout);
    }}
    void saveDraft(){if(prefs==null||input==null)return;try{JSONObject drafts=new JSONObject(prefs.getString("drafts","{}"));drafts.put(sid,new JSONObject().put("files",pendingFiles).put("text",input.getText().toString()));prefs.edit().putString("drafts",drafts.toString()).apply();}catch(Exception e){status.setText("Utkastet kunde inte sparas.");}}
    void restoreDraft(){pendingFiles=new JSONArray();input.setText("");try{JSONObject draft=new JSONObject(prefs.getString("drafts","{}")).optJSONObject(sid);if(draft!=null){pendingFiles=draft.optJSONArray("files");if(pendingFiles==null)pendingFiles=new JSONArray();input.setText(draft.optString("text"));}else if(prefs.getString("draftSid","!missing").equals(sid)){pendingFiles=new JSONArray(prefs.getString("draftFiles","[]"));input.setText(prefs.getString("draftText",""));}}catch(Exception e){status.setText("Utkastet kunde inte läsas.");}}
    void pasteDocument(){LinearLayout f=form();EditText title=field("Namn (valfritt)","");title.setSingleLine();f.addView(title);EditText content=field("Klistra in din text här","");content.setMinLines(5);content.setMaxLines(10);content.setGravity(Gravity.TOP);f.addView(content);f.addView(help("Dokumenttexten skickas till varje vald modell. Skriv vad du vill att de ska göra med texten i chattens frågefält."));ScrollView wrap=new ScrollView(this);wrap.addView(f);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Klistra in text").setView(wrap).setPositiveButton("Lägg till dokument",null).setNegativeButton("Avbryt",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{try{JSONArray next=new JSONArray(pendingFiles.toString());next.put(TextAttachments.fromText(title.getText().toString(),content.getText().toString()));TextAttachments.validate(messages(),next);pendingFiles=next;renderPendingFiles();saveDraft();dialog.dismiss();status.setText("Dokumentet är redo. Skriv din fråga nedanför.");}catch(Exception e){content.setError(safeError(e));}}));dialog.show();}
    void pickFiles(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(intent,43);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=43||result!=RESULT_OK||data==null)return;
        ArrayList<android.net.Uri> uris=new ArrayList<>();if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());}else if(data.getData()!=null)uris.add(data.getData());readMaterial(uris,null,"");}
    void readMaterial(ArrayList<android.net.Uri> uris,CharSequence sharedText,String sharedTitle){
        if(uris.size()+pendingFiles.length()+(sharedText==null?0:1)>TextAttachments.MAX_FILES){alert("För många dokument","Högst tio dokument per samtal.");return;}
        final JSONArray draftFiles;final JSONArray existing;try{draftFiles=new JSONArray(pendingFiles.toString());existing=new JSONArray(messages().toString());}catch(Exception e){alert("Kunde inte läsa material",safeError(e));return;}
        setBusy(true);cancelled=false;status.setText("Läser material på telefonen…");worker.execute(()->{try{
            if(sharedText!=null&&sharedText.length()>0)draftFiles.put(TextAttachments.fromText(sharedTitle,sharedText.toString()));
            for(android.net.Uri uri:uris){if(cancelled)break;if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Dela filen via Androids filväljare eller en app som ger läsåtkomst.");String name="fil";
                try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst()){String found=cursor.getString(0);if(found!=null)name=found;}}
                try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Filen kunde inte öppnas.");draftFiles.put(TextAttachments.read(name,in));}
                TextAttachments.validate(existing,draftFiles);
            }
            TextAttachments.validate(existing,draftFiles);
            post(()->{if(!cancelled)pendingFiles=draftFiles;setBusy(false);saveDraft();status.setText(cancelled?"Importen avbröts.":"Materialet är redo. Skriv din fråga nedanför; inget skickas förrän du trycker Fråga.");});
        }catch(Exception e){post(()->{setBusy(false);status.setText("Inget nytt material lades till.");alert("Kunde inte läsa material",safeError(e));});}});
    }
    boolean isShare(Intent intent){return intent!=null&&(Intent.ACTION_SEND.equals(intent.getAction())||Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction()));}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(isShare(intent)){queuedShare=new Intent(intent);showIncomingShare();}}
    void showIncomingShare(){if(storageCorrupt||busy||onboardingOpen||queuedShare==null||shareDialogOpen)return;final Intent share=queuedShare;queuedShare=null;shareDialogOpen=true;
        String[] choices=session()==null?new String[]{"Nytt samtal"}:new String[]{"Aktuellt samtal","Nytt samtal"};
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Lägg till delat material").setItems(choices,(d,n)->{try{
            if(session()==null||n==1){saveDraft();JSONObject s=obj();JSONArray participants=new JSONArray();JSONArray previous=people();
                if(previous.length()>0)participants=new JSONArray(previous.toString());else for(int i=0;i<4;i++)participants.put(newPerson(i));
                put(s,"people",participants);put(s,"messages",new JSONArray());put(s,"title","Delat material");put(s,"created",System.currentTimeMillis());sid=UUID.randomUUID().toString();put(store,sid,s);target="";input.setText("");pendingFiles=new JSONArray();save();render();renderPendingFiles();}
            ArrayList<android.net.Uri> uris=new ArrayList<>();if(Intent.ACTION_SEND_MULTIPLE.equals(share.getAction())){ArrayList<android.net.Uri> streams=share.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(streams!=null)uris.addAll(streams);}else{android.net.Uri uri=share.getParcelableExtra(Intent.EXTRA_STREAM);if(uri!=null)uris.add(uri);}
            if(uris.isEmpty()&&share.getClipData()!=null)for(int i=0;i<share.getClipData().getItemCount();i++){android.net.Uri uri=share.getClipData().getItemAt(i).getUri();if(uri!=null)uris.add(uri);}
            CharSequence sharedText=share.getCharSequenceExtra(Intent.EXTRA_TEXT);String title=share.getStringExtra(Intent.EXTRA_SUBJECT);
            if(uris.isEmpty()&&(sharedText==null||sharedText.length()==0)){alert("Inget material","Appen skickade ingen text eller läsbar fil.");return;}
            readMaterial(uris,sharedText,title==null?"Delad text":title);
        }catch(Exception e){alert("Kunde inte ta emot material",safeError(e));}}).setNegativeButton("Avbryt",null).create();
        dialog.setOnDismissListener(d->{shareDialogOpen=false;post(this::showIncomingShare);});dialog.show();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putBoolean("shareHandled",queuedShare==null&&!shareDialogOpen);state.putString("target",target);saveDraft();}
    @Override protected void onPause(){saveDraft();super.onPause();}
    void reuseQuestion(JSONObject question){
        if(busy||storageCorrupt)return;
        try{input.setText(question.optString("content"));JSONArray files=question.optJSONArray("attachments");pendingFiles=files==null?new JSONArray():new JSONArray(files.toString());renderPendingFiles();saveDraft();status.setText("Frågan är återställd. Tryck Fråga för en ny omgång med nya anrop.");}
        catch(Exception e){alert("Kunde inte återställa frågan",safeError(e));}
    }
    void runTurn(boolean withMessage){
        if(storageCorrupt)return;
        if(busy)return;if(session()==null){newChat();return;}
        final boolean panel=panelMode();
        if(panel&&!withMessage){configurePanel();return;}
        String draft=input.getText().toString().trim();if(withMessage&&draft.isEmpty()&&pendingFiles.length()==0){
            AlertDialog.Builder notice=new AlertDialog.Builder(this).setTitle("Skriv eller återanvänd en fråga").setMessage("Skrivfältet är tomt. Frågan ovanför är sparad historik och skickas inte igen automatiskt.").setNegativeButton("Stäng",null);
            JSONObject last=null;JSONArray history=messages();for(int i=history.length()-1;i>=0;i--)if(history.optJSONObject(i).optString("sender").equals("user")){last=history.optJSONObject(i);break;}
            if(last!=null){final JSONObject question=last;notice.setPositiveButton("Återanvänd senaste frågan",(d,n)->reuseQuestion(question));}
            notice.show();return;
        }
        if(withMessage&&draft.isEmpty())draft=panel?"Analysera de bifogade filerna.":"Analysera de bifogade filerna utifrån din roll.";
        if(!withMessage&&(!draft.isEmpty()||pendingFiles.length()>0)){alert("Text i skrivfältet","Tryck Fråga för att ta med text och dokument, eller ta bort dem före Fortsätt.");return;}
        ArrayList<JSONObject> order=new ArrayList<>();StringBuilder roster=new StringBuilder();
        JSONArray candidates=new JSONArray();for(int i=0;i<people().length();i++)if(!panel||panelSelected(people().optJSONObject(i)))candidates.put(people().optJSONObject(i));
        if(panel){if(candidates.length()<2||session().optJSONObject("panel_judge")==null){configurePanel();return;}candidates.put(session().optJSONObject("panel_judge"));}
        for(int i=0;i<candidates.length();i++){JSONObject p=candidates.optJSONObject(i);if(i>0)roster.append(", ");roster.append(p.optString("name"));
            if(panel||target.isEmpty()||target.equals(p.optString("id"))){ChatProvider service=provider(p);JSONArray models=catalog(service);
                if(key(service).isEmpty()){alert("Nyckel saknas",p.optString("name")+" använder "+service.name+". Lägg till dess API-nyckel under ⋯. Inga anrop har skickats.");return;}
                if(p.optString("model").isEmpty()){alert("Välj modeller",p.optString("name")+" saknar modell. Öppna Deltagare.");return;}JSONObject selected=obj();put(selected,"id",p.optString("model"));
                for(int j=0;j<models.length();j++)if(models.optJSONObject(j).optString("id").equals(p.optString("model")))selected=models.optJSONObject(j);
                if(!chatModel(selected)){alert("Byt modell för "+p.optString("name"),p.optString("model")+" kan inte användas i vanlig chatt. Välj en annan modell under Deltagare. Inga anrop har skickats.");return;}
                order.add(p);}}
        if(order.isEmpty()){alert("Välj deltagare","Välj vem som ska svara.");return;}
        try{
            JSONArray transcript=new JSONArray(messages().toString());
            if(withMessage){JSONObject m=obj();put(m,"sender","user");put(m,"name","Du");put(m,"content",draft);if(pendingFiles.length()>0)put(m,"attachments",new JSONArray(pendingFiles.toString()));transcript.put(m);}
            TextAttachments.validate(transcript,new JSONArray());
            final String panelQuestion=panel?PanelProtocol.question(transcript.getJSONObject(transcript.length()-1)):"";
            if(panel)PanelProtocol.prompt(panelQuestion,null,new Random());else RouterConversation.context(entries(transcript),40,contextLimit);
            if(withMessage){put(session(),"messages",new JSONArray(transcript.toString()));if(messages().length()==1){int end=draft.codePointCount(0,draft.length())>50?draft.offsetByCodePoints(0,50):draft.length();put(session(),"title",draft.substring(0,end));}save();input.setText("");pendingFiles=new JSONArray();renderPendingFiles();saveDraft();render();}
            if(transcript.length()==0){alert("Börja samtalet","Skriv en fråga först.");return;}
            final String selectedSid=sid,rosterText=roster.toString();final Map<String,String> credentials=new HashMap<>(keys);final int outputBudget=replyLimit,historyBudget=contextLimit;
            setBusy(true);cancelled=false;status.setText("Startar omgången · "+order.size()+" svar…");
            worker.execute(()->{
                int completed=0;ArrayList<String> panelAnswers=new ArrayList<>();
                try{for(JSONObject p:order){if(cancelled)break;
                    boolean judging=panel&&completed==order.size()-1;
                    RouterConversation.Context context=panel?new RouterConversation.Context("",0):RouterConversation.context(entries(transcript),40,historyBudget);
                    String name=p.optString("name"),model=p.optString("model");int turn=completed+1;
                    post(()->status.setText(name+" tänker · "+turn+"/"+order.size()+(context.omitted>0?" · "+context.omitted+" äldre meddelanden utelämnade":"")));
                    JSONArray prompt=new JSONArray();if(!panel){JSONObject sys=obj();put(sys,"role","system");put(sys,"content",RouterConversation.system(name,p.optString("role"),rosterText));prompt.put(sys);
                    JSONObject user=obj();put(user,"role","user");put(user,"content",TextAttachments.prompt(transcript,context.text,name));prompt.put(user);}
                    if(panel)prompt=PanelProtocol.prompt(panelQuestion,judging?panelAnswers:null,new java.security.SecureRandom());
                    ChatProvider service=provider(p);JSONObject body=service.completion(model,prompt,outputBudget);
                    JSONObject response=api.request(service,"/chat/completions",body,credentials.getOrDefault(service.id,""),()->cancelled);
                    JSONArray choices=response.optJSONArray("choices");JSONObject choice=choices==null?null:choices.optJSONObject(0);
                    JSONObject message=choice==null?null:choice.optJSONObject("message");String answer=RouterProtocol.answer(message==null?null:message.opt("content"));
                    if(answer.trim().isEmpty())throw new IOException(name+(choice!=null&&choice.optString("finish_reason").equals("length")?
                        " nådde svarslängdens gräns utan att ge något textsvar. Modellens reasoning kan ha förbrukat budgeten. Höj Tokenbudget under ⋯ och försök med bara denna deltagare.":
                        " gav inget textsvar. Prova en annan modell eller högre svarslängd.")+" Anropet kan ändå ha debiterats.");
                    JSONObject m=obj();put(m,"sender",p.optString("id"));put(m,"provider",service.id);put(m,"name",name);put(m,"model",response.optString("model",model));put(m,"content",answer);put(m,"finish_reason",choice.optString("finish_reason"));
                    if(panel){put(m,"panel_source",!judging);put(m,"panel_verdict",judging);if(!judging)panelAnswers.add(answer);}
                    if(response.optJSONObject("usage")!=null)put(m,"usage",response.optJSONObject("usage"));transcript.put(m);completed++;
                    final JSONArray snapshot=new JSONArray(transcript.toString());main.post(()->{JSONObject s=store.optJSONObject(selectedSid);if(s!=null){put(s,"messages",snapshot);save();if(!dead)render();}});
                    if(cancelled)break;
                }
                final int done=completed;post(()->{setBusy(false);status.setText(cancelled?"Stoppad · "+done+" svar sparade. Påbörjat anrop kan debiteras.":panel?"Panelens slutsvar är klart · originalen kan fällas ut.":"Din tur · "+done+" svar klara. Fortsätt startar en ny omgång.");});
                }catch(Exception e){post(()->{setBusy(false);status.setText(cancelled?"Stoppad. Klara svar är sparade.":"Omgången stannade. Klara svar är sparade.");if(!cancelled)alert("Svaret kunde inte slutföras",safeError(e)+(panel?"\n\nPanelen avbröts. Färdiga originalsvar är sparade. Skicka frågan igen för en ny panelomgång; den gör nya anrop.":"\n\nVälj en deltagare och tryck Fortsätt för att försöka igen. Inga automatiska återförsök görs."));});}
            });
        }catch(Exception e){alert("Kontrollera samtalet",safeError(e));}
    }
    ArrayList<RouterConversation.Entry> entries(JSONArray transcript){ArrayList<RouterConversation.Entry> entries=new ArrayList<>();for(int i=0;i<transcript.length();i++){JSONObject m=transcript.optJSONObject(i);entries.add(new RouterConversation.Entry(m.optString("name"),m.optString("model"),m.optString("content")));}return entries;}
    @Override public void onBackPressed(){if(busy){new AlertDialog.Builder(this).setMessage("Stoppa pågående omgång och lämna?").setPositiveButton("Stoppa",(d,n)->{stop();finish();}).setNegativeButton("Stanna",null).show();}else super.onBackPressed();}
    @Override protected void onDestroy(){dead=true;cancelled=true;api.stop();worker.shutdownNow();super.onDestroy();}
}
