package com.myra.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private static final int REQ_SPEECH = 1;
    private static final int REQ_CONTACTS = 2;

    private LinearLayout chat;
    private ScrollView scroll;
    private EditText input;
    private Button speakBtn;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean speakOn = true;
    private SharedPreferences sp;
    private final JSONArray history = new JSONArray();
    private final Handler ui = new Handler(Looper.getMainLooper());

    // ------------------------------------------------------------ lifecycle
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("myra", MODE_PRIVATE);
        tts = new TextToSpeech(this, this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        buildUi();
        addMsg("আমি Myra। বলুন, কী করতে পারি?", false);
        if (apiKey().isEmpty()) showSettings();
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int r = tts.setLanguage(new Locale("bn", "BD"));
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault());
            }
            ttsReady = true;
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------ UI
    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private Button mk(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        return b;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFF5F5F7);

        // top bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xFF5B3FD9);
        top.setPadding(dp(16), dp(8), dp(8), dp(8));
        TextView title = new TextView(this);
        title.setText("Myra");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        speakBtn = mk("🔊");
        speakBtn.setBackgroundColor(Color.TRANSPARENT);
        speakBtn.setTextSize(20);
        speakBtn.setOnClickListener(v -> {
            speakOn = !speakOn;
            speakBtn.setText(speakOn ? "🔊" : "🔇");
            if (!speakOn && tts != null) tts.stop();
        });
        Button gear = mk("⚙");
        gear.setBackgroundColor(Color.TRANSPARENT);
        gear.setTextColor(Color.WHITE);
        gear.setTextSize(20);
        gear.setOnClickListener(v -> showSettings());
        top.addView(speakBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(gear, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // chat area
        scroll = new ScrollView(this);
        chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        chat.setPadding(dp(10), dp(10), dp(10), dp(10));
        scroll.addView(chat, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // bottom bar
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setBackgroundColor(Color.WHITE);
        bottom.setPadding(dp(8), dp(6), dp(8), dp(6));
        input = new EditText(this);
        input.setHint("কিছু বলুন বা লিখুন");
        input.setMaxLines(4);
        bottom.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button mic = mk("🎤");
        mic.setOnClickListener(v -> startVoice());
        Button send = mk("➤");
        send.setOnClickListener(v -> {
            String t = input.getText().toString().trim();
            if (!t.isEmpty()) {
                input.setText("");
                send(t);
            }
        });
        bottom.addView(mic, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bottom.addView(send, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private TextView addMsg(String text, boolean user) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(16);
        tv.setTextColor(0xFF1B1B1F);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        tv.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.85));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(user ? 0xFFDCD3FF : Color.WHITE);
        bg.setCornerRadius(dp(14));
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = user ? Gravity.END : Gravity.START;
        lp.setMargins(0, dp(4), 0, dp(4));
        chat.addView(tv, lp);
        scrollDown();
        return tv;
    }

    private void scrollDown() {
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        TextView hint = new TextView(this);
        hint.setText("ফ্রি Gemini API key: aistudio.google.com/apikey");
        box.addView(hint);
        final EditText k = new EditText(this);
        k.setHint("API key");
        k.setSingleLine(true);
        k.setText(apiKey());
        box.addView(k);
        final EditText m = new EditText(this);
        m.setHint("Model");
        m.setSingleLine(true);
        m.setText(sp.getString("model", "gemini-flash-latest"));
        box.addView(m);
        new AlertDialog.Builder(this)
                .setTitle("সেটিংস")
                .setView(box)
                .setPositiveButton("সেভ", (d, w) -> {
                    String model = m.getText().toString().trim();
                    sp.edit()
                            .putString("key", k.getText().toString().trim())
                            .putString("model", model.isEmpty() ? "gemini-flash-latest" : model)
                            .apply();
                    Toast.makeText(this, "সেভ হয়েছে", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("বাতিল", null)
                .show();
    }

    private String apiKey() {
        return sp.getString("key", "");
    }

    // ------------------------------------------------------------ voice in/out
    private void startVoice() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "বলুন...");
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "এই ফোনে ভয়েস ইনপুট নেই (Google অ্যাপ লাগবে)", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_SPEECH && res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) send(r.get(0));
        }
    }

    private void speak(String text) {
        if (speakOn && ttsReady) {
            tts.speak(text.replaceAll("[*_`#>]", ""), TextToSpeech.QUEUE_FLUSH, null, "myra");
        }
    }

    // ------------------------------------------------------------ chat flow
    private void send(final String text) {
        addMsg(text, true);
        final TextView typing = addMsg("…", false);
        if (apiKey().isEmpty()) {
            typing.setText("আগে ⚙ চেপে API key দিন।");
            return;
        }
        new Thread(() -> {
            String out;
            try {
                out = ask(text);
                if (out.isEmpty()) out = "ঠিক আছে।";
            } catch (Exception e) {
                out = "ত্রুটি: " + e.getMessage();
            }
            final String reply = out;
            ui.post(() -> {
                typing.setText(reply);
                scrollDown();
                speak(reply);
            });
        }).start();
    }

    private JSONObject textContent(String role, String text) throws Exception {
        return new JSONObject()
                .put("role", role)
                .put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    private boolean isUserText(JSONObject c) {
        if (!"user".equals(c.optString("role"))) return false;
        JSONArray p = c.optJSONArray("parts");
        return p != null && p.length() > 0 && p.optJSONObject(0) != null && p.optJSONObject(0).has("text");
    }

    private void trimHistory() {
        while (history.length() > 30) {
            history.remove(0);
            while (history.length() > 0 && !isUserText(history.optJSONObject(0))) {
                history.remove(0);
            }
        }
    }

    private String ask(String text) throws Exception {
        synchronized (history) {
            trimHistory();
            history.put(textContent("user", text));
            for (int i = 0; i < 8; i++) {
                JSONObject resp = gemini();
                JSONArray cands = resp.optJSONArray("candidates");
                if (cands == null || cands.length() == 0) {
                    return "উত্তর পাইনি: " + cut(resp.toString(), 200);
                }
                JSONObject content = cands.getJSONObject(0).optJSONObject("content");
                if (content == null) return "উত্তর খালি এসেছে।";
                content.put("role", "model");
                history.put(content);
                JSONArray parts = content.optJSONArray("parts");
                StringBuilder sb = new StringBuilder();
                JSONArray results = new JSONArray();
                if (parts != null) {
                    for (int p = 0; p < parts.length(); p++) {
                        JSONObject part = parts.getJSONObject(p);
                        if (part.has("functionCall")) {
                            JSONObject fc = part.getJSONObject("functionCall");
                            String name = fc.getString("name");
                            JSONObject args = fc.optJSONObject("args");
                            if (args == null) args = new JSONObject();
                            String res;
                            try {
                                res = exec(name, args);
                            } catch (Exception e) {
                                res = "error: " + e.getMessage();
                            }
                            results.put(new JSONObject().put("functionResponse",
                                    new JSONObject().put("name", name)
                                            .put("response", new JSONObject().put("result", res))));
                        } else if (part.has("text")) {
                            sb.append(part.optString("text"));
                        }
                    }
                }
                if (results.length() == 0) return sb.toString().trim();
                history.put(new JSONObject().put("role", "user").put("parts", results));
            }
            return "কাজটা শেষ করতে পারিনি।";
        }
    }

    private String cut(String s, int n) {
        return s.length() > n ? s.substring(0, n) + "…" : s;
    }

    // ------------------------------------------------------------ Gemini
    private String systemPrompt() {
        StringBuilder mem = new StringBuilder();
        JSONArray m = load("memory");
        for (int i = 0; i < m.length(); i++) mem.append(m.optString(i)).append("; ");
        return "You are Myra, a friendly personal AI assistant inside the user's Android phone app. "
                + "Reply in the same language the user uses (Bengali by default). Keep answers short and natural "
                + "because they may be read aloud; no markdown. Use the tools to actually do things on the phone. "
                + "For calls/SMS with a name, call find_contact first. For current info use web_search. "
                + "Calls and messages only open the dialer/messaging app prefilled; the user taps to confirm. "
                + "Never invent phone numbers.\nNow: "
                + new SimpleDateFormat("EEEE, d MMMM yyyy, hh:mm a", Locale.getDefault()).format(new Date())
                + "\n" + (mem.length() > 0 ? "Known facts about the user: " + mem : "");
    }

    private JSONObject gemini() throws Exception {
        String model = sp.getString("model", "gemini-flash-latest");
        URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
        JSONObject body = new JSONObject();
        body.put("systemInstruction", new JSONObject().put("parts",
                new JSONArray().put(new JSONObject().put("text", systemPrompt()))));
        body.put("contents", history);
        body.put("tools", new JSONArray().put(new JSONObject().put("functionDeclarations", declarations())));
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);

        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("x-goog-api-key", apiKey());
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setDoOutput(true);
            c.getOutputStream().write(payload);
            int code = c.getResponseCode();
            String resp = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            if (code == 429) {
                Thread.sleep(4000L * (attempt + 1));
                continue;
            }
            if (code != 200) throw new Exception("API " + code + ": " + cut(resp, 250));
            return new JSONObject(resp);
        }
        throw new Exception("ফ্রি লিমিট শেষ (429)। একটু পরে চেষ্টা করুন।");
    }

    private String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }

    // param format: "name:TYPE:description", prefix name with ? if optional
    private JSONObject decl(String name, String desc, String... params) throws Exception {
        JSONObject d = new JSONObject().put("name", name).put("description", desc);
        if (params.length > 0) {
            JSONObject props = new JSONObject();
            JSONArray req = new JSONArray();
            for (String p : params) {
                String[] s = p.split(":", 3);
                boolean opt = s[0].startsWith("?");
                String pn = opt ? s[0].substring(1) : s[0];
                props.put(pn, new JSONObject().put("type", s[1]).put("description", s[2]));
                if (!opt) req.put(pn);
            }
            JSONObject schema = new JSONObject().put("type", "OBJECT").put("properties", props);
            if (req.length() > 0) schema.put("required", req);
            d.put("parameters", schema);
        }
        return d;
    }

    private JSONArray declarations() throws Exception {
        JSONArray a = new JSONArray();
        a.put(decl("get_time", "Current date and time."));
        a.put(decl("battery_status", "Phone battery level and charging state."));
        a.put(decl("open_app", "Open an installed app by its name (e.g. WhatsApp, YouTube, Camera).", "app:STRING:app name"));
        a.put(decl("open_url", "Open a web link in the browser.", "url:STRING:full URL"));
        a.put(decl("navigate", "Open a place in the maps app.", "place:STRING:place or address"));
        a.put(decl("call", "Open the dialer with a number ready to call.", "number:STRING:phone number"));
        a.put(decl("send_sms", "Open the SMS app with a message ready to send.", "number:STRING:phone number", "text:STRING:message"));
        a.put(decl("whatsapp_message", "Open WhatsApp chat with a message ready to send.", "number:STRING:phone number with country code", "text:STRING:message"));
        a.put(decl("set_alarm", "Set an alarm for a time of day (24h).", "hour:INTEGER:0-23", "minute:INTEGER:0-59", "?message:STRING:label"));
        a.put(decl("set_timer", "Start a countdown timer / reminder after some seconds.", "seconds:INTEGER:duration in seconds", "?message:STRING:label"));
        a.put(decl("flashlight", "Turn the flashlight on or off.", "on:BOOLEAN:true to turn on"));
        a.put(decl("find_contact", "Look up a contact's phone number by name.", "name:STRING:contact name"));
        a.put(decl("web_search", "Search the web for current information.", "query:STRING:search query"));
        a.put(decl("weather", "Current weather for a city.", "city:STRING:city name"));
        a.put(decl("save_note", "Save a note for the user.", "text:STRING:note text"));
        a.put(decl("read_notes", "Read the user's saved notes."));
        a.put(decl("remember", "Remember a long-term fact about the user.", "fact:STRING:the fact"));
        return a;
    }

    // ------------------------------------------------------------ tools
    private String start(Intent i, String ok) {
        try {
            startActivity(i);
            return ok;
        } catch (ActivityNotFoundException e) {
            return "no app on this phone can do that";
        }
    }

    private JSONArray load(String key) {
        try {
            return new JSONArray(sp.getString(key, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private String exec(String name, JSONObject a) throws Exception {
        switch (name) {
            case "get_time":
                return new SimpleDateFormat("EEEE, d MMMM yyyy, hh:mm a", Locale.getDefault()).format(new Date());

            case "battery_status": {
                Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (bi == null) return "unknown";
                int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                boolean ch = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
                return (lv * 100 / sc) + "%, charging=" + ch;
            }

            case "open_app": {
                String q = a.getString("app").toLowerCase(Locale.ROOT).trim();
                PackageManager pm = getPackageManager();
                Intent mi = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo ri : pm.queryIntentActivities(mi, 0)) {
                    String label = ri.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
                    if (label.isEmpty()) continue;
                    if (label.contains(q) || q.contains(label)) {
                        Intent li = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
                        if (li != null) return start(li, "opened " + label);
                    }
                }
                return "app not found";
            }

            case "open_url":
                return start(new Intent(Intent.ACTION_VIEW, Uri.parse(a.getString("url"))), "opened");

            case "navigate":
                return start(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("geo:0,0?q=" + Uri.encode(a.getString("place")))), "opened maps");

            case "call":
                return start(new Intent(Intent.ACTION_DIAL,
                        Uri.parse("tel:" + a.getString("number").replaceAll("[^\\d+]", ""))), "dialer opened, user must press call");

            case "send_sms": {
                Intent i = new Intent(Intent.ACTION_SENDTO,
                        Uri.parse("smsto:" + a.getString("number").replaceAll("[^\\d+]", "")));
                i.putExtra("sms_body", a.getString("text"));
                return start(i, "sms app opened, user must press send");
            }

            case "whatsapp_message": {
                String num = a.getString("number").replaceAll("[^\\d]", "");
                return start(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://wa.me/" + num + "?text=" + Uri.encode(a.getString("text")))),
                        "whatsapp opened, user must press send");
            }

            case "set_alarm": {
                Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, a.getInt("hour"))
                        .putExtra(AlarmClock.EXTRA_MINUTES, a.getInt("minute"))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("message", "Myra"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
                return start(i, "alarm set");
            }

            case "set_timer": {
                Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, a.getInt("seconds"))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("message", "Myra"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
                return start(i, "timer started");
            }

            case "flashlight": {
                CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
                cm.setTorchMode(cm.getCameraIdList()[0], a.getBoolean("on"));
                return "ok";
            }

            case "find_contact": {
                if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_CONTACTS));
                    return "contacts permission requested; ask the user to allow it and try again";
                }
                String n = a.getString("name");
                StringBuilder sb = new StringBuilder();
                Cursor c = getContentResolver().query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                                ContactsContract.CommonDataKinds.Phone.NUMBER},
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                        new String[]{"%" + n + "%"}, null);
                int count = 0;
                if (c != null) {
                    while (c.moveToNext() && count < 5) {
                        sb.append(c.getString(0)).append(": ").append(c.getString(1)).append("\n");
                        count++;
                    }
                    c.close();
                }
                return count == 0 ? "no contact found" : sb.toString();
            }

            case "web_search":
                return webSearch(a.getString("query"));

            case "weather":
                return http("https://wttr.in/" + Uri.encode(a.getString("city"))
                        + "?format=%l:+%C,+%t,+humidity+%h,+wind+%w", null).trim();

            case "save_note": {
                JSONArray n = load("notes");
                n.put(new SimpleDateFormat("d MMM hh:mm a", Locale.getDefault()).format(new Date())
                        + " - " + a.getString("text"));
                sp.edit().putString("notes", n.toString()).apply();
                return "saved";
            }

            case "read_notes": {
                JSONArray n = load("notes");
                return n.length() == 0 ? "no notes" : n.toString();
            }

            case "remember": {
                JSONArray m = load("memory");
                m.put(a.getString("fact"));
                sp.edit().putString("memory", m.toString()).apply();
                return "remembered";
            }

            default:
                return "unknown tool " + name;
        }
    }

    private String http(String u, String form) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        if (form != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            c.getOutputStream().write(form.getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        return readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
    }

    private String webSearch(String q) throws Exception {
        String html = http("https://html.duckduckgo.com/html/", "q=" + Uri.encode(q));
        Pattern pa = Pattern.compile("class=\"result__a\" href=\"(.*?)\">(.*?)</a>", Pattern.DOTALL);
        Pattern ps = Pattern.compile("class=\"result__snippet\"[^>]*>(.*?)</a>", Pattern.DOTALL);
        List<String> snippets = new ArrayList<>();
        Matcher ms = ps.matcher(html);
        while (ms.find()) snippets.add(ms.group(1).replaceAll("<.*?>", "").trim());
        StringBuilder sb = new StringBuilder();
        Matcher ma = pa.matcher(html);
        int i = 0;
        while (ma.find() && i < 6) {
            String href = ma.group(1);
            Matcher m2 = Pattern.compile("uddg=([^&]+)").matcher(href);
            String url = m2.find() ? URLDecoder.decode(m2.group(1), "UTF-8") : href;
            sb.append(ma.group(2).replaceAll("<.*?>", "").trim()).append(" | ")
                    .append(i < snippets.size() ? snippets.get(i) : "").append(" | ")
                    .append(url).append("\n");
            i++;
        }
        return sb.length() == 0 ? "no results" : sb.toString();
    }
}
