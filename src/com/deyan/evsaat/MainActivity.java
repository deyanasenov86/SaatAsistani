package com.deyan.evsaat;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    // Renkler
    static final int BG = 0xFF000000, CARD = 0xFF1C1C1E, CARD2 = 0xFF2C2C2E, TXT = 0xFFFFFFFF, SUB = 0xFF9A9AA0;
    static final int ORANGE = 0xFFFF6900, AMBER = 0xFFFFB020, GREEN = 0xFF34C759, BLUE = 0xFF0A84FF, PURPLE = 0xFFBF5AF2, RED = 0xFFFF453A;

    static final String[] REGIONS = {"de", "sg", "ru", "i2", "us", "cn"};

    SharedPreferences prefs;
    MiCloud cloud;
    Spec spec;
    final Handler ui = new Handler(Looper.getMainLooper());
    List<Spec.Dev> devs = new ArrayList<>();
    ScrollView scroller;
    String screen = "";
    Spec.Dev current;
    String homeMsg = null;
    boolean loading = false;
    int gen = 0; // ekran değişince eski işleri geçersiz kılar
    float u;     // 466 px'lik saat ekranına göre ölçek
    int W, H;

    // ================================================================== yaşam döngüsü

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setBackgroundColor(BG);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        W = dm.widthPixels; H = dm.heightPixels;
        u = Math.min(W, H) / 466f;

        prefs = getSharedPreferences("evsaat", MODE_PRIVATE);
        String devId = prefs.getString("devid", null);
        if (devId == null) {
            StringBuilder s = new StringBuilder();
            SecureRandom r = new SecureRandom();
            for (int i = 0; i < 16; i++) s.append((char) ('a' + r.nextInt(26)));
            devId = s.toString();
            prefs.edit().putString("devid", devId).apply();
        }
        cloud = new MiCloud(devId);
        cloud.userId = prefs.getString("uid", "");
        cloud.ssecurity = prefs.getString("sec", "");
        cloud.serviceToken = prefs.getString("tok", "");
        cloud.region = prefs.getString("region", "de");
        spec = new Spec(prefs);

        if (cloud.isLoggedIn()) { showHome(); loadDevices(true); }
        else showWelcome(null);
    }

    @Override protected void onResume() {
        super.onResume();
        if (screen.equals("home") && cloud.isLoggedIn()) loadDevices(false);
        scheduleRefresh();
    }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(refresher); }

    final Runnable refresher = new Runnable() {
        @Override public void run() {
            if (screen.equals("home") || screen.equals("vacuum") || screen.equals("camera")) loadDevices(false);
            scheduleRefresh();
        }
    };
    void scheduleRefresh() {
        ui.removeCallbacks(refresher);
        ui.postDelayed(refresher, screen.equals("vacuum") ? 8000 : 20000);
    }

    @Override public void onBackPressed() {
        if (screen.equals("camimg") && current != null) { showCamera(current, false); return; }
        if (screen.equals("vacuum") || screen.equals("camera")) { showHome(); return; }
        if (screen.equals("qr") || screen.equals("password")) { showWelcome(null); return; }
        super.onBackPressed();
    }

    /** Saat tacı (döner düğme) ile kaydırma. */
    @Override public boolean dispatchGenericMotionEvent(MotionEvent ev) {
        if (ev.getAction() == MotionEvent.ACTION_SCROLL && scroller != null
                && (ev.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER) || ev.isFromSource(InputDevice.SOURCE_CLASS_POINTER))) {
            float d = -ev.getAxisValue(MotionEvent.AXIS_SCROLL);
            if (d == 0) d = -ev.getAxisValue(MotionEvent.AXIS_VSCROLL);
            scroller.smoothScrollBy(0, Math.round(d * 64 * u));
            return true;
        }
        return super.dispatchGenericMotionEvent(ev);
    }

    // ================================================================== yardımcı görünümler

    int px(float v) { return Math.round(v * u); }

    TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        return t;
    }

    GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius * u);
        return g;
    }

    LinearLayout.LayoutParams lp(int w, int h, float top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = px(top);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    /** Hap şeklinde düğme. */
    View pill(String label, String icon, int bg, int fg, float width, View.OnClickListener click) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        l.setBackground(round(bg, 40));
        l.setPadding(px(18), 0, px(18), 0);
        if (icon != null) {
            final String k = icon;
            final int f = fg;
            View ic = new View(this) {
                final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(android.graphics.Canvas c) { Icons.draw(c, k, getWidth() / 2f, getHeight() / 2f, getWidth() * 0.4f, f, p); }
            };
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(px(30), px(30));
            ip.rightMargin = px(10);
            l.addView(ic, ip);
        }
        l.addView(text(label, 24, fg, true));
        l.setClickable(true);
        l.setOnClickListener(v -> { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); click.onClick(v); });
        l.setMinimumHeight(px(68));
        l.setTag(width);
        return l;
    }

    LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(0, px(70), 0, px(110));
        return col;
    }

    /** Kaydırılabilir, yuvarlak ekrana uygun kök. */
    void setScrollScreen(String name, LinearLayout col) {
        screen = name;
        gen++;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setFillViewport(true);
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(px(60));
        // düğmeleri genişliklerine göre yerleştir
        for (int i = 0; i < col.getChildCount(); i++) {
            View v = col.getChildAt(i);
            if (v.getTag() instanceof Float) {
                LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) v.getLayoutParams();
                if (p == null) p = lp(0, px(68), 14);
                p.width = px((Float) v.getTag());
                p.height = px(68);
                p.gravity = Gravity.CENTER_HORIZONTAL;
                v.setLayoutParams(p);
            }
        }
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroller = sv;
        setContentView(sv);
        scheduleRefresh();
    }

    void toast(String s) {
        Toast t = Toast.makeText(this, s, Toast.LENGTH_SHORT);
        t.setGravity(Gravity.CENTER, 0, 0);
        t.show();
    }

    void bg(Runnable r) { new Thread(r).start(); }

    // ================================================================== giriş ekranları

    void showWelcome(String msg) {
        LinearLayout col = column();
        col.setPadding(0, px(84), 0, px(90));
        Icons.DeviceIcon logo = new Icons.DeviceIcon(this, "home", true, ORANGE);
        col.addView(logo, lp(px(76), px(76), 0));
        col.addView(text("Saat Asistanı", 34, TXT, true), lp(-2, -2, 14));
        col.addView(text("Xiaomi hesabına bağlan", 21, SUB, false), lp(-2, -2, 8));
        if (msg != null) {
            TextView m = text(msg, 19, AMBER, false);
            m.setPadding(px(60), 0, px(60), 0);
            col.addView(m, lp(-1, -2, 12));
        }
        View qr = pill("QR ile bağlan", null, ORANGE, 0xFF000000, 300, v -> showQr());
        col.addView(qr, lp(px(300), px(68), 22));
        View pw = pill("Şifre ile giriş", null, CARD2, TXT, 300, v -> showPassword());
        col.addView(pw, lp(px(300), px(68), 12));
        setScrollScreen("welcome", col);
    }

    void showQr() {
        LinearLayout col = column();
        col.setPadding(0, px(48), 0, px(80));
        col.addView(text("Telefonla okut", 26, TXT, true), lp(-2, -2, 0));
        final FrameLayout box = new FrameLayout(this);
        box.setBackground(round(0xFFFFFFFF, 24));
        int sz = px(250);
        final ProgressBar pb = new ProgressBar(this);
        box.addView(pb, new FrameLayout.LayoutParams(px(60), px(60), Gravity.CENTER));
        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setPadding(px(10), px(10), px(10), px(10));
        box.addView(img, new FrameLayout.LayoutParams(-1, -1));
        col.addView(box, lp(sz, sz, 12));
        final TextView info = text("Redmi: Ayarlar › Xiaomi Hesabı › QR tara", 18, SUB, false);
        info.setPadding(px(70), 0, px(70), 0);
        col.addView(info, lp(-1, -2, 12));
        setScrollScreen("qr", col);
        final int myGen = gen;

        bg(() -> {
            try {
                MiCloud.QrInfo q = cloud.qrStart();
                HttpURLConnection c = (HttpURLConnection) new URL(q.qrImageUrl).openConnection();
                InputStream in = c.getInputStream();
                final Bitmap bmp = BitmapFactory.decodeStream(in);
                in.close();
                ui.post(() -> { if (gen == myGen) { img.setImageBitmap(bmp); pb.setVisibility(View.GONE); } });
                long end = System.currentTimeMillis() + q.timeout * 1000L;
                while (System.currentTimeMillis() < end) {
                    if (gen != myGen) return;
                    if (cloud.qrWait(q)) {
                        ui.post(() -> { if (gen == myGen) { info.setText("Bağlandı ✓"); info.setTextColor(GREEN); } });
                        afterLogin(myGen);
                        return;
                    }
                }
                ui.post(() -> { if (gen == myGen) showWelcome("QR kodun süresi doldu. Tekrar deneyin."); });
            } catch (Exception e) {
                ui.post(() -> { if (gen == myGen) showWelcome("Bağlantı hatası: " + e.getMessage()); });
            }
        });
    }

    EditText field(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF6C6C70);
        e.setTextColor(TXT);
        e.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22 * u);
        e.setSingleLine(true);
        e.setBackground(round(CARD, 34));
        e.setPadding(px(24), 0, px(24), 0);
        e.setInputType(password ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        e.setImeOptions(password ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
        return e;
    }

    void showPassword() {
        LinearLayout col = column();
        col.setPadding(0, px(70), 0, px(120));
        col.addView(text("Xiaomi Hesabı", 28, TXT, true), lp(-2, -2, 0));
        final EditText user = field("E-posta / telefon / ID", false);
        user.setText(prefs.getString("user", ""));
        col.addView(user, lp(px(330), px(68), 16));
        final EditText pass = field("Şifre", true);
        col.addView(pass, lp(px(330), px(68), 10));
        final TextView status = text("", 19, AMBER, false);
        status.setPadding(px(60), 0, px(60), 0);
        col.addView(status, lp(-1, -2, 10));
        View go = pill("Giriş yap", null, ORANGE, 0xFF000000, 300, null);
        col.addView(go, lp(px(300), px(68), 10));
        setScrollScreen("password", col);
        final int myGen = gen;
        go.setOnClickListener(v -> {
            final String us = user.getText().toString().trim(), pw = pass.getText().toString();
            if (us.isEmpty() || pw.isEmpty()) { status.setText("Bilgileri girin"); return; }
            status.setTextColor(SUB);
            status.setText("Bağlanıyor…");
            bg(() -> {
                try {
                    cloud.passwordLogin(us, pw);
                    prefs.edit().putString("user", us).putString("pass", pw).apply();
                    afterLogin(myGen);
                } catch (MiCloud.NeedsVerification nv) {
                    prefs.edit().putString("user", us).putString("pass", pw).apply();
                    ui.post(() -> { status.setTextColor(SUB); status.setText("Doğrulama kodu gönderiliyor…"); });
                    try {
                        final String where = cloud.start2fa(nv.url);
                        ui.post(() -> { if (gen == myGen) showCode(where, us); });
                    } catch (Exception e2) {
                        ui.post(() -> { status.setTextColor(RED); status.setText(e2.getMessage()); });
                    }
                } catch (Exception e) {
                    ui.post(() -> { status.setTextColor(RED); status.setText(e.getMessage()); });
                }
            });
        });
    }

    /** Xiaomi'nin gönderdiği doğrulama kodunu girme ekranı. */
    void showCode(String where, final String user) {
        LinearLayout col = column();
        col.setPadding(0, px(70), 0, px(120));
        col.addView(text("Doğrulama kodu", 28, TXT, true), lp(-2, -2, 0));
        TextView info = text(where.equals("phone") ? "Telefonuna SMS ile kod gönderildi" : "E-postana kod gönderildi\n(" + user + ")", 18, SUB, false);
        info.setPadding(px(60), 0, px(60), 0);
        col.addView(info, lp(-1, -2, 8));
        final EditText code = field("6 haneli kod", false);
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        code.setGravity(Gravity.CENTER);
        code.setTextSize(TypedValue.COMPLEX_UNIT_PX, 30 * u);
        col.addView(code, lp(px(260), px(72), 14));
        final TextView status = text("", 19, AMBER, false);
        status.setPadding(px(60), 0, px(60), 0);
        col.addView(status, lp(-1, -2, 10));
        View go = pill("Onayla", null, ORANGE, 0xFF000000, 260, null);
        col.addView(go, lp(px(260), px(68), 10));
        TextView back = text("Geri", 18, 0xFF6C6C70, false);
        back.setPadding(px(20), px(14), px(20), px(14));
        back.setOnClickListener(v -> showPassword());
        col.addView(back, lp(-2, -2, 8));
        setScrollScreen("password", col);
        final int myGen = gen;
        go.setOnClickListener(v -> {
            final String c = code.getText().toString().trim();
            if (c.length() < 4) { status.setText("Kodu girin"); return; }
            status.setTextColor(SUB);
            status.setText("Doğrulanıyor…");
            bg(() -> {
                try {
                    cloud.finish2fa(c);
                    ui.post(() -> { status.setTextColor(GREEN); status.setText("Bağlandı ✓"); });
                    afterLogin(myGen);
                } catch (Exception e) {
                    ui.post(() -> { status.setTextColor(RED); status.setText(e.getMessage()); });
                }
            });
        });
    }

    /** Girişten sonra: doğru sunucuyu bul, oturumu kaydet. (arka plan iş parçacığında çağrılır) */
    void afterLogin(int myGen) {
        String found = null;
        List<String> order = new ArrayList<>();
        order.add(cloud.region);
        for (String r : REGIONS) if (!order.contains(r)) order.add(r);
        for (String r : order) {
            cloud.region = r;
            try {
                if (cloud.deviceList().length() > 0) { found = r; break; }
            } catch (Exception ignored) { }
        }
        cloud.region = found != null ? found : "de";
        prefs.edit().putString("uid", cloud.userId).putString("sec", cloud.ssecurity)
                .putString("tok", cloud.serviceToken).putString("region", cloud.region).apply();
        final boolean none = found == null;
        ui.post(() -> {
            homeMsg = none ? "Hesapta cihaz bulunamadı" : null;
            showHome();
            loadDevices(true);
        });
    }

    void logout() {
        prefs.edit().remove("uid").remove("sec").remove("tok").remove("pass").apply();
        cloud.userId = ""; cloud.ssecurity = ""; cloud.serviceToken = "";
        devs.clear();
        showWelcome(null);
    }

    /** Oturum düştüyse kayıtlı şifreyle sessizce yenile. */
    boolean reauth() {
        String us = prefs.getString("user", ""), pw = prefs.getString("pass", "");
        if (us.isEmpty() || pw.isEmpty()) return false;
        try {
            cloud.passwordLogin(us, pw);
            prefs.edit().putString("uid", cloud.userId).putString("sec", cloud.ssecurity).putString("tok", cloud.serviceToken).apply();
            return true;
        } catch (Exception e) { return false; }
    }

    // ================================================================== veri

    void loadDevices(final boolean firstTime) {
        if (loading) return;
        loading = true;
        if (firstTime && devs.isEmpty() && screen.equals("home")) { homeMsg = "Cihazlar yükleniyor…"; renderHome(); }
        bg(() -> {
            String err = null;
            boolean authFail = false;
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    JSONArray list = cloud.deviceList();
                    Set<String> models = new HashSet<>();
                    for (int i = 0; i < list.length(); i++) models.add(list.getJSONObject(i).optString("model"));
                    boolean needDownload = false;
                    for (String m : models) if (!prefs.contains("spec:" + m) && !prefs.contains("type:" + m)) needDownload = true;
                    if (needDownload) ui.post(() -> { if (devs.isEmpty()) { homeMsg = "İlk kurulum: cihaz bilgileri indiriliyor (1 dk sürebilir)…"; if (screen.equals("home")) renderHome(); } });
                    spec.ensure(models);
                    List<Spec.Dev> out = new ArrayList<>();
                    for (int i = 0; i < list.length(); i++) {
                        Spec.Dev d = spec.build(list.getJSONObject(i));
                        if (d.usable()) out.add(d);
                    }
                    final String[] order = {"light", "plug", "vacuum", "camera", "other"};
                    Collections.sort(out, (a, b) -> {
                        int ia = 9, ib = 9;
                        for (int k = 0; k < order.length; k++) { if (order[k].equals(a.cat)) ia = k; if (order[k].equals(b.cat)) ib = k; }
                        return ia != ib ? ia - ib : a.name.compareToIgnoreCase(b.name);
                    });
                    readStates(out);
                    final List<Spec.Dev> fin = out;
                    ui.post(() -> {
                        devs = fin;
                        homeMsg = fin.isEmpty() ? "Kontrol edilebilir cihaz bulunamadı" : null;
                        if (current != null) for (Spec.Dev d : fin) if (d.did.equals(current.did)) current = d;
                        refreshScreen();
                    });
                    loading = false;
                    return;
                } catch (MiCloud.AuthError ae) {
                    if (attempt == 0 && reauth()) continue;
                    authFail = true;
                    break;
                } catch (Exception e) {
                    err = e.getMessage();
                    break;
                }
            }
            loading = false;
            final String fe = err;
            final boolean fa = authFail;
            ui.post(() -> {
                if (fa) { logout(); showWelcome("Oturum süresi doldu, tekrar bağlanın."); return; }
                if (devs.isEmpty()) { homeMsg = "Bağlantı yok: " + fe; if (screen.equals("home")) renderHome(); }
            });
        });
    }

    void readStates(List<Spec.Dev> list) throws Exception {
        JSONArray params = new JSONArray();
        for (Spec.Dev d : list) {
            if (!d.online) continue;
            if (d.onS > 0) params.put(new JSONObject().put("did", d.did).put("siid", d.onS).put("piid", d.onP));
            if (d.motS > 0) params.put(new JSONObject().put("did", d.did).put("siid", d.motS).put("piid", d.motP));
            if (d.stS > 0) params.put(new JSONObject().put("did", d.did).put("siid", d.stS).put("piid", d.stP));
            if (d.batS > 0) params.put(new JSONObject().put("did", d.did).put("siid", d.batS).put("piid", d.batP));
        }
        if (params.length() == 0) return;
        JSONArray res = cloud.getProps(params);
        for (int i = 0; i < res.length(); i++) {
            JSONObject r = res.getJSONObject(i);
            if (r.optInt("code", 0) != 0 || !r.has("value")) continue;
            String did = r.optString("did");
            int s = r.optInt("siid"), p = r.optInt("piid");
            for (Spec.Dev d : list) {
                if (!d.did.equals(did)) continue;
                Object v = r.get("value");
                if (s == d.onS && p == d.onP) d.on = asBool(v);
                else if (s == d.motS && p == d.motP) d.motion = asBool(v);
                else if (s == d.stS && p == d.stP) d.status = ((Number) v).intValue();
                else if (s == d.batS && p == d.batP) d.battery = ((Number) v).intValue();
            }
        }
    }

    static boolean asBool(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).intValue() != 0;
        return "true".equalsIgnoreCase(String.valueOf(v));
    }

    void refreshScreen() {
        if (screen.equals("home")) renderHome();
        else if (screen.equals("vacuum") && current != null) showVacuum(current, true);
        else if (screen.equals("camera") && current != null) showCamera(current, true);
    }

    int colorOf(String cat) {
        switch (cat) {
            case "light": return AMBER;
            case "plug": return GREEN;
            case "vacuum": return BLUE;
            case "camera": return PURPLE;
            default: return ORANGE;
        }
    }

    // ================================================================== ana ekran

    void showHome() { current = null; screen = "home"; renderHome(); }

    void renderHome() {
        int keepScroll = (scroller != null && screen.equals("home")) ? scroller.getScrollY() : 0;
        LinearLayout col = column();
        col.setPadding(0, px(40), 0, px(120));
        col.addView(text(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()), 20, SUB, false), lp(-2, -2, 0));
        col.addView(text("Evim", 34, TXT, true), lp(-2, -2, 4));

        if (homeMsg != null) {
            if (devs.isEmpty() && (homeMsg.contains("yükleniyor") || homeMsg.contains("indiriliyor"))) {
                ProgressBar pb = new ProgressBar(this);
                col.addView(pb, lp(px(56), px(56), 24));
            }
            TextView m = text(homeMsg, 20, SUB, false);
            m.setPadding(px(60), 0, px(60), 0);
            col.addView(m, lp(-1, -2, 16));
        }

        boolean anyLightOn = false;
        for (Spec.Dev d : devs) {
            col.addView(card(d), lp(px(380), px(96), 12));
            if (("light".equals(d.cat) || "plug".equals(d.cat)) && Boolean.TRUE.equals(d.on) && "light".equals(d.cat)) anyLightOn = true;
        }

        if (!devs.isEmpty()) {
            if (anyLightOn) col.addView(pill("Tüm ışıkları kapat", "power", CARD2, AMBER, 330, v -> allLightsOff()), lp(px(330), px(68), 22));
            col.addView(pill("Yenile", "refresh", CARD2, TXT, 220, v -> { toast("Yenileniyor…"); loadDevices(false); }), lp(px(220), px(68), 12));
        } else if (homeMsg != null && !homeMsg.contains("yükleniyor") && !homeMsg.contains("indiriliyor")) {
            col.addView(pill("Tekrar dene", "refresh", CARD2, TXT, 260, v -> loadDevices(true)), lp(px(260), px(68), 18));
        }
        TextView out = text("Çıkış yap", 18, 0xFF6C6C70, false);
        out.setPadding(px(20), px(14), px(20), px(14));
        out.setOnClickListener(v -> logout());
        col.addView(out, lp(-2, -2, 18));

        setScrollScreen("home", col);
        final int y = keepScroll;
        scroller.post(() -> scroller.scrollTo(0, y));
    }

    View card(final Spec.Dev d) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(round(CARD, 48));
        c.setPadding(px(14), 0, px(22), 0);
        boolean active;
        String sub;
        int col = colorOf(d.cat);
        if (!d.online) { active = false; sub = "Çevrimdışı"; }
        else if (d.cat.equals("vacuum")) {
            String st = d.status == null ? "—" : Spec.statusTr(d.statusNames.get(d.status));
            active = st.equals("Temizliyor") || st.contains("Sil") || st.equals("Şarja dönüyor");
            sub = st + (d.battery != null ? "  ·  %" + d.battery : "");
        } else if (d.cat.equals("camera")) {
            active = Boolean.TRUE.equals(d.on);
            sub = d.on == null ? "—" : d.on ? "Açık" : "Uykuda";
        } else {
            active = Boolean.TRUE.equals(d.on);
            sub = d.on == null ? "—" : d.on ? "Açık" : "Kapalı";
        }
        String iconKind = d.cat.equals("other") ? "power" : d.cat;
        c.addView(new Icons.DeviceIcon(this, iconKind, active, col), new LinearLayout.LayoutParams(px(68), px(68)));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(d.name, 24, d.online ? TXT : SUB, true);
        name.setGravity(Gravity.START);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView s = text(sub, 19, active ? col : SUB, false);
        s.setGravity(Gravity.START);
        s.setSingleLine(true);
        txt.addView(name);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = px(6);
        txt.addView(s, sp);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = px(16);
        c.addView(txt, tp);

        if (d.cat.equals("vacuum") || d.cat.equals("camera")) {
            TextView arrow = text("›", 40, SUB, false);
            c.addView(arrow, new LinearLayout.LayoutParams(-2, -2));
            c.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (d.cat.equals("vacuum")) showVacuum(d, false); else showCamera(d, false);
            });
        } else {
            Icons.Switch sw = new Icons.Switch(this, Boolean.TRUE.equals(d.on), col);
            c.addView(sw, new LinearLayout.LayoutParams(px(64), px(38)));
            c.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (!d.online) { toast("Cihaz çevrimdışı"); return; }
                toggle(d, d.onS, d.onP, !Boolean.TRUE.equals(d.on), true);
            });
        }
        return c;
    }

    void toggle(final Spec.Dev d, final int s, final int p, final boolean value, final boolean isOn) {
        final Boolean old = isOn ? d.on : d.motion;
        if (isOn) d.on = value; else d.motion = value;
        refreshScreen();
        bg(() -> {
            try {
                cloud.setProp(d.did, s, p, value);
            } catch (Exception e) {
                ui.post(() -> {
                    if (isOn) d.on = old; else d.motion = old;
                    refreshScreen();
                    toast(e.getMessage());
                });
            }
        });
    }

    void allLightsOff() {
        final List<Spec.Dev> lights = new ArrayList<>();
        for (Spec.Dev d : devs) if (d.cat.equals("light") && Boolean.TRUE.equals(d.on) && d.online) { lights.add(d); d.on = false; }
        renderHome();
        bg(() -> {
            int fail = 0;
            for (Spec.Dev d : lights) {
                try { cloud.setProp(d.did, d.onS, d.onP, false); } catch (Exception e) { fail++; d.on = true; }
            }
            final int f = fail;
            ui.post(() -> { if (f > 0) toast(f + " lamba kapatılamadı"); renderHome(); });
        });
    }

    // ================================================================== süpürge ekranı

    void showVacuum(final Spec.Dev d, boolean refresh) {
        current = d;
        int keep = (refresh && scroller != null) ? scroller.getScrollY() : 0;
        String st = d.status == null ? "Durum alınıyor…" : Spec.statusTr(d.statusNames.get(d.status));
        if (!d.online) st = "Çevrimdışı";
        boolean cleaning = st.equals("Temizliyor") || st.contains("Sil");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        Icons.Ring ring = new Icons.Ring(this);
        int bat = d.battery == null ? 0 : d.battery;
        ring.set(bat / 100f, bat > 50 ? GREEN : bat > 20 ? AMBER : RED);
        root.addView(ring, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = column();
        col.setPadding(0, px(52), 0, px(90));
        TextView back = text("‹  " + d.name, 21, SUB, false);
        back.setPadding(px(20), px(8), px(20), px(8));
        back.setOnClickListener(v -> showHome());
        col.addView(back, lp(-2, -2, 0));
        col.addView(text(d.battery == null ? "—" : "%" + d.battery, 70, TXT, true), lp(-2, -2, 8));
        col.addView(text(st, 24, cleaning ? BLUE : SUB, true), lp(-2, -2, 8));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        if (cleaning && (d.aPause != null || d.aStop != null))
            row.addView(actionBtn(d, "pause", "Duraklat", BLUE, d.aPause != null ? d.aPause : d.aStop));
        else if (d.aStart != null)
            row.addView(actionBtn(d, "play", "Başlat", GREEN, d.aStart));
        if (d.aStop != null) row.addView(actionBtn(d, "stop", "Durdur", RED, d.aStop));
        if (d.aCharge != null) row.addView(actionBtn(d, "home", "Şarja", AMBER, d.aCharge));
        col.addView(row, lp(-2, -2, 20));

        if (d.aFind != null) {
            View f = pill("Neredesin?", null, CARD2, TXT, 230, v -> runAction(d, d.aFind, "Süpürge ses verecek"));
            col.addView(f, lp(px(230), px(60), 18));
        }

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setFillViewport(true);
        for (int i = 0; i < col.getChildCount(); i++) {
            View v = col.getChildAt(i);
            if (v.getTag() instanceof Float) { v.getLayoutParams().width = px((Float) v.getTag()); v.getLayoutParams().height = px(60); }
        }
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        if (!screen.equals("vacuum")) gen++;
        screen = "vacuum";
        scroller = sv;
        setContentView(root);
        final int y = keep;
        sv.post(() -> sv.scrollTo(0, y));
        scheduleRefresh();
    }

    View actionBtn(final Spec.Dev d, String icon, String label, int color, final int[] ref) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        Icons.CircleButton b = new Icons.CircleButton(this, icon, CARD2, color);
        l.addView(b, new LinearLayout.LayoutParams(px(92), px(92)));
        TextView t = text(label, 18, SUB, false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = px(8);
        tp.gravity = Gravity.CENTER_HORIZONTAL;
        l.addView(t, tp);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = px(9); p.rightMargin = px(9);
        l.setLayoutParams(p);
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            runAction(d, ref, label + " komutu gönderildi");
        });
        return l;
    }

    void runAction(final Spec.Dev d, final int[] ref, final String okMsg) {
        if (!d.online) { toast("Cihaz çevrimdışı"); return; }
        bg(() -> {
            try {
                cloud.action(d.did, ref[0], ref[1]);
                ui.post(() -> toast(okMsg));
                Thread.sleep(2500);
                ui.post(() -> loadDevices(false));
            } catch (Exception e) {
                ui.post(() -> toast(e.getMessage()));
            }
        });
    }

    // ================================================================== kamera ekranı

    void showCamera(final Spec.Dev d, boolean refresh) {
        current = d;
        LinearLayout col = column();
        col.setPadding(0, px(56), 0, px(110));
        TextView back = text("‹  Geri", 21, SUB, false);
        back.setPadding(px(20), px(8), px(20), px(8));
        back.setOnClickListener(v -> showHome());
        col.addView(back, lp(-2, -2, 0));
        col.addView(new Icons.DeviceIcon(this, "camera", Boolean.TRUE.equals(d.on), PURPLE), lp(px(84), px(84), 8));
        TextView name = text(d.name, 26, TXT, true);
        name.setPadding(px(50), 0, px(50), 0);
        col.addView(name, lp(-1, -2, 10));
        if (!d.online) col.addView(text("Çevrimdışı", 20, RED, false), lp(-2, -2, 6));

        if (d.onS > 0) col.addView(toggleRow("Kamera", Boolean.TRUE.equals(d.on) ? "Açık" : "Uykuda", Boolean.TRUE.equals(d.on),
                v -> { if (d.online) toggle(d, d.onS, d.onP, !Boolean.TRUE.equals(d.on), true); }), lp(px(370), px(90), 16));
        if (d.motS > 0) col.addView(toggleRow("Hareket algılama", Boolean.TRUE.equals(d.motion) ? "Açık" : "Kapalı", Boolean.TRUE.equals(d.motion),
                v -> { if (d.online) toggle(d, d.motS, d.motP, !Boolean.TRUE.equals(d.motion), false); }), lp(px(370), px(90), 10));

        addCameraEvents(col, d);
        TextView note = text("Canlı görüntü saatte yok, telefonda Xiaomi Home'u açın", 17, 0xFF6C6C70, false);
        note.setPadding(px(70), 0, px(70), 0);
        col.addView(note, lp(-1, -2, 18));

        int keep = (refresh && scroller != null) ? scroller.getScrollY() : 0;
        if (!screen.equals("camera")) gen++;
        screen = "camera";
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        scroller = sv;
        setContentView(sv);
        final int y = keep;
        sv.post(() -> sv.scrollTo(0, y));
        scheduleRefresh();
    }

    // ---------------------------------------------------------------- kamera hareket fotoğrafları

    final java.util.Map<String, List<MiCloud.CamEvent>> camEvents = new java.util.HashMap<>();
    final java.util.Map<String, Bitmap> camImgs = new java.util.HashMap<>();
    final Set<String> camImgLoading = new HashSet<>();
    final java.util.Map<String, String> camErr = new java.util.HashMap<>();
    final Set<String> camLoading = new HashSet<>();

    static String eventTr(String t) {
        String s = t == null ? "" : t.toLowerCase();
        if (s.contains("people") || s.contains("human") || s.contains("person")) return "İnsan algılandı";
        if (s.contains("face")) return "Yüz algılandı";
        if (s.contains("cry")) return "Bebek ağlaması";
        if (s.contains("pet")) return "Evcil hayvan";
        if (s.contains("sound") || s.contains("noise")) return "Ses algılandı";
        return "Hareket algılandı";
    }

    String whenTr(long ms) {
        java.util.Calendar now = java.util.Calendar.getInstance(), c = java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        String hm = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(ms));
        if (now.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) && now.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR)) return "Bugün " + hm;
        now.add(java.util.Calendar.DAY_OF_YEAR, -1);
        if (now.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) && now.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR)) return "Dün " + hm;
        return new SimpleDateFormat("dd.MM  HH:mm", Locale.getDefault()).format(new Date(ms));
    }

    void addCameraEvents(LinearLayout col, final Spec.Dev d) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text("Son hareketler", 23, TXT, true));
        TextView rf = text("  Yenile", 19, PURPLE, false);
        rf.setPadding(px(12), px(10), px(12), px(10));
        rf.setOnClickListener(v -> { camEvents.remove(d.did); camErr.remove(d.did); loadCamEvents(d); showCamera(d, true); });
        head.addView(rf);
        col.addView(head, lp(-2, -2, 22));

        List<MiCloud.CamEvent> evs = camEvents.get(d.did);
        if (evs == null && !camLoading.contains(d.did) && !camErr.containsKey(d.did)) loadCamEvents(d);
        if (camErr.containsKey(d.did)) {
            TextView e = text(camErr.get(d.did), 18, RED, false);
            e.setPadding(px(60), 0, px(60), 0);
            col.addView(e, lp(-1, -2, 8));
            return;
        }
        if (evs == null) {
            col.addView(new ProgressBar(this), lp(px(50), px(50), 10));
            return;
        }
        if (evs.isEmpty()) {
            TextView e = text("Son 7 günde kayıtlı hareket yok", 18, SUB, false);
            e.setPadding(px(60), 0, px(60), 0);
            col.addView(e, lp(-1, -2, 8));
            return;
        }
        int n = Math.min(evs.size(), 8);
        for (int i = 0; i < n; i++) {
            final MiCloud.CamEvent ev = evs.get(i);
            col.addView(text(whenTr(ev.time) + "  ·  " + eventTr(ev.type), 18, SUB, false), lp(-2, -2, 14));
            FrameLayout box = new FrameLayout(this);
            box.setBackground(round(CARD, 22));
            box.setClipToOutline(true);
            Bitmap bm = camImgs.get(ev.fileId);
            if (bm != null) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageBitmap(bm);
                box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
                box.setOnClickListener(v -> showCamImage(d, ev));
            } else {
                box.addView(new ProgressBar(this), new FrameLayout.LayoutParams(px(44), px(44), Gravity.CENTER));
                loadCamImage(d, ev);
            }
            col.addView(box, lp(px(330), px(186), 6));
        }
    }

    void loadCamEvents(final Spec.Dev d) {
        if (camLoading.contains(d.did)) return;
        camLoading.add(d.did);
        bg(() -> {
            try {
                final List<MiCloud.CamEvent> evs = cloud.cameraEvents(d.did, d.model, 10);
                ui.post(() -> { camLoading.remove(d.did); camEvents.put(d.did, evs); if (screen.equals("camera") && current != null && current.did.equals(d.did)) showCamera(current, true); });
            } catch (Exception e) {
                final String m = (e instanceof MiCloud.AuthError) ? "Oturum süresi doldu" : "Kayıtlar alınamadı: " + e.getMessage();
                ui.post(() -> { camLoading.remove(d.did); camErr.put(d.did, m); if (screen.equals("camera") && current != null && current.did.equals(d.did)) showCamera(current, true); });
            }
        });
    }

    static Bitmap decodeScaled(byte[] b, int maxW) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        int s = 1;
        while (o.outWidth / (s * 2) >= maxW) s *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = s;
        return BitmapFactory.decodeByteArray(b, 0, b.length, o2);
    }

    void loadCamImage(final Spec.Dev d, final MiCloud.CamEvent ev) {
        if (camImgLoading.contains(ev.fileId)) return;
        camImgLoading.add(ev.fileId);
        bg(() -> {
            Bitmap bm = null;
            try { bm = decodeScaled(cloud.cameraImage(d.did, ev), Math.max(W, 640)); } catch (Exception ignored) { }
            final Bitmap fb = bm;
            ui.post(() -> {
                if (fb != null) camImgs.put(ev.fileId, fb);
                if (fb != null && screen.equals("camera") && current != null && current.did.equals(d.did)) showCamera(current, true);
            });
        });
    }

    /** Fotoğrafı tam ekran göster. */
    void showCamImage(final Spec.Dev d, MiCloud.CamEvent ev) {
        current = d;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(camImgs.get(ev.fileId));
        root.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        TextView t = text(whenTr(ev.time), 20, TXT, true);
        t.setShadowLayer(6, 0, 0, 0xFF000000);
        root.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        ((FrameLayout.LayoutParams) t.getLayoutParams()).topMargin = px(40);
        TextView close = text("Kapat", 20, TXT, true);
        close.setBackground(round(0xCC2C2C2E, 30));
        close.setPadding(px(28), px(12), px(28), px(12));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        cp.bottomMargin = px(36);
        root.addView(close, cp);
        root.setOnClickListener(v -> showCamera(d, false));
        close.setOnClickListener(v -> showCamera(d, false));
        gen++;
        screen = "camimg";
        scroller = null;
        setContentView(root);
    }

    View toggleRow(String title, String sub, boolean on, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(round(CARD, 45));
        c.setPadding(px(30), 0, px(24), 0);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView a = text(title, 23, TXT, true);
        a.setGravity(Gravity.START);
        TextView b = text(sub, 18, on ? PURPLE : SUB, false);
        b.setGravity(Gravity.START);
        t.addView(a);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.topMargin = px(6);
        t.addView(b, bp);
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(new Icons.Switch(this, on, PURPLE), new LinearLayout.LayoutParams(px(64), px(38)));
        c.setOnClickListener(v -> { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); click.onClick(v); });
        return c;
    }
}
