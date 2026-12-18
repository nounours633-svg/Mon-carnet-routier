package fr.nounours79.moncarnetroutier.widget;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.graphics.Color;
import android.graphics.Typeface;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.*;

public class WidgetEditActivity extends Activity {
    private final ExecutorServiceHolder executor = new ExecutorServiceHolder();
    private LinearLayout root, operations;
    private EditText startCity, departure, endCity, arrival, drive, work, km, kmDeduct, meals, nights, remarks;
    private TextView status;
    private final List<OperationFields> rows = new ArrayList<>();
    private String date, expectedUpdatedAt = "";

    static class ExecutorServiceHolder { final java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newSingleThreadExecutor(); }
    static class OperationFields { Spinner type; EditText time, city; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        buildUi();
        loadDay();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private TextView label(String value) {
        TextView t=new TextView(this); t.setText(value); t.setTextColor(Color.rgb(185,215,245)); t.setTextSize(13); t.setTypeface(null,Typeface.BOLD); t.setPadding(0,dp(12),0,dp(5)); return t;
    }
    private EditText field(String hint, String value, int inputType) {
        EditText e=new EditText(this); e.setSingleLine(true); e.setText(value==null?"":value); e.setHint(hint); e.setTextColor(Color.WHITE); e.setHintTextColor(0xFF91A9C3); e.setTextSize(16); e.setInputType(inputType); e.setPadding(dp(12),dp(8),dp(12),dp(8)); e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF329BFA)); return e;
    }
    private void buildUi() {
        ScrollView scroll=new ScrollView(this); scroll.setBackgroundColor(0xFF071A33);
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(18),dp(16),dp(18),dp(24)); scroll.addView(root);
        TextView title=label("MA JOURNÉE · "+date); title.setTextSize(18); title.setTextColor(Color.WHITE); root.addView(title);
        root.addView(label("DÉPART ET ARRIVÉE"));
        startCity=field("Ville de départ","", android.text.InputType.TYPE_CLASS_TEXT); root.addView(startCity);
        departure=field("Heure de départ (HH:MM)","",android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_TIME); root.addView(departure);
        endCity=field("Ville d’arrivée","",android.text.InputType.TYPE_CLASS_TEXT); root.addView(endCity);
        arrival=field("Heure d’arrivée (HH:MM)","",android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_TIME); root.addView(arrival);
        root.addView(label("HEURES ET KILOMÈTRES"));
        drive=field("Conduite (ex. 08:30)","",android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_TIME); root.addView(drive);
        work=field("Travail (ex. 10:00)","",android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_TIME); root.addView(work);
        km=field("Kilomètres parcourus","",android.text.InputType.TYPE_CLASS_NUMBER); root.addView(km);
        kmDeduct=field("Kilomètres à déduire (benne)","",android.text.InputType.TYPE_CLASS_NUMBER); root.addView(kmDeduct);
        meals=field("Nombre de repas","0",android.text.InputType.TYPE_CLASS_NUMBER); root.addView(meals);
        nights=field("Nombre de nuitées","0",android.text.InputType.TYPE_CLASS_NUMBER); root.addView(nights);
        root.addView(label("CHARGEMENTS, DÉCHARGEMENTS ET ÉTAPES"));
        operations=new LinearLayout(this); operations.setOrientation(LinearLayout.VERTICAL); root.addView(operations);
        Button add=new Button(this); add.setText("+ Ajouter une étape"); add.setOnClickListener(v->addOperation(null)); root.addView(add);
        root.addView(label("REMARQUES"));
        remarks=field("Remarque (facultatif)","",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE); remarks.setSingleLine(false); remarks.setMinLines(2); root.addView(remarks);
        status=new TextView(this); status.setTextColor(0xFFFFD27A); status.setPadding(0,dp(10),0,dp(6)); root.addView(status);
        Button save=new Button(this); save.setText("ENREGISTRER LA JOURNÉE"); save.setOnClickListener(v->saveDay()); root.addView(save);
        setContentView(scroll);
    }
    private void addOperation(JSONObject value) {
        OperationFields f=new OperationFields();
        LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.VERTICAL); row.setPadding(0,dp(5),0,dp(8));
        f.type=new Spinner(this); String[] types={"Chargement","Trajet","Déchargement","Pause / repas","Attente","Repos / nuitée"}; f.type.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,types));
        String type=value==null?"loading":value.optString("type","loading");
        String[] keys={"loading","trip","unloading","pause","waiting","rest"}; for(int i=0;i<keys.length;i++) if(keys[i].equals(type)) f.type.setSelection(i);
        row.addView(f.type);
        f.time=field("Heure (facultative)","",android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_TIME); row.addView(f.time);
        f.city=field("Ville / lieu","",android.text.InputType.TYPE_CLASS_TEXT); row.addView(f.city);
        if(value!=null){f.time.setText(value.optString("time",""));f.city.setText(value.optString("city",""));}
        Button remove=new Button(this); remove.setText("Supprimer cette étape"); remove.setOnClickListener(v->{operations.removeView(row);rows.remove(f);}); row.addView(remove);
        operations.addView(row); rows.add(f);
    }
    private void loadDay() {
        executor.pool.execute(()->{try{
            String token=WidgetTokenStore.read(this); if(token==null) throw new Exception("Widget non associé.");
            JSONObject req=new JSONObject();req.put("action","snapshot");req.put("token",token);req.put("date",date);
            JSONObject response=WidgetApi.post(this,req); JSONObject day=response.optJSONObject("day"); expectedUpdatedAt=response.optString("synced_at","");
            runOnUiThread(()->populate(day));
        }catch(Exception e){runOnUiThread(()->status.setText("Chargement impossible : "+e.getMessage()));}});
    }
    private void populate(JSONObject d) {
        if(d==null)return;
        startCity.setText(d.optString("startCity",""));departure.setText(d.optString("departure",""));
        endCity.setText(d.optString("endCity",""));arrival.setText(d.optString("arrival",""));
        drive.setText(format(d.optInt("drive",0)));work.setText(format(d.optInt("work",0)));
        km.setText(d.optString("km",""));kmDeduct.setText(d.optString("kmDeduct",""));
        meals.setText(String.valueOf(d.optInt("meals",0)));nights.setText(String.valueOf(d.optInt("nights",0)));
        remarks.setText(d.optString("remarks",""));
        JSONArray ops=d.optJSONArray("operations");if(ops!=null)for(int i=0;i<ops.length();i++)addOperation(ops.optJSONObject(i));
    }
    private String format(int mins){return String.format(Locale.FRANCE,"%02d:%02d",mins/60,mins%60);}
    private int minutes(EditText e) throws Exception {String s=e.getText().toString().trim().replace('h',':');if(s.isEmpty())return 0;String[] p=s.split(":");if(p.length!=2)throw new Exception("Saisis les durées au format HH:MM.");int h=Integer.parseInt(p[0]),m=Integer.parseInt(p[1]);if(h<0||m<0||m>59)throw new Exception("Durée invalide.");return h*60+m;}
    private int number(EditText e) throws Exception {String s=e.getText().toString().trim();if(s.isEmpty())return 0;int n=Integer.parseInt(s);if(n<0)throw new Exception("Les nombres doivent être positifs.");return n;}
    private void saveDay() {
        try {
            JSONObject day=new JSONObject();day.put("date",date);
            day.put("startCity",startCity.getText().toString().trim());day.put("departure",departure.getText().toString().trim());
            day.put("endCity",endCity.getText().toString().trim());day.put("arrival",arrival.getText().toString().trim());
            day.put("drive",minutes(drive));day.put("work",minutes(work));day.put("km",number(km));day.put("kmDeduct",number(kmDeduct));
            day.put("meals",number(meals));day.put("nights",number(nights));day.put("remarks",remarks.getText().toString().trim());
            JSONArray ops=new JSONArray();String[] keys={"loading","trip","unloading","pause","waiting","rest"};
            for(OperationFields f:rows){JSONObject o=new JSONObject();o.put("type",keys[f.type.getSelectedItemPosition()]);o.put("time",f.time.getText().toString().trim());o.put("city",f.city.getText().toString().trim());if(!o.optString("city").isEmpty()||!o.optString("time").isEmpty())ops.put(o);}
            day.put("operations",ops);status.setText("Enregistrement…");
            executor.pool.execute(()->{try{String token=WidgetTokenStore.read(this);JSONObject req=new JSONObject();req.put("action","save_day");req.put("token",token);req.put("date",date);req.put("day",day);req.put("expected_updated_at",expectedUpdatedAt.isEmpty()?JSONObject.NULL:expectedUpdatedAt);WidgetApi.post(this,req);runOnUiThread(()->{status.setText("Journée enregistrée. Le widget va s’actualiser.");CarnetWidgetProvider.refreshAll(this);});}catch(Exception e){runOnUiThread(()->status.setText("Erreur : "+e.getMessage()));}});
        } catch(Exception e){status.setText(e.getMessage());}
    }
    @Override protected void onDestroy(){executor.pool.shutdownNow();super.onDestroy();}
}