package com.deyan.evsaat;

import android.content.SharedPreferences;
import android.util.JsonReader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** miot-spec.org üzerinden cihaz yeteneklerini bulur ve önbelleğe alır. */
public class Spec {

    public static class Dev {
        public String did, name, model, cat = "other";
        public boolean online = true;
        public int onS = -1, onP = -1; public Boolean on;
        public int motS = -1, motP = -1; public Boolean motion;
        public int stS = -1, stP = -1; public Integer status; public Map<Integer, String> statusNames = new HashMap<>();
        public int batS = -1, batP = -1; public Integer battery;
        public int[] aStart, aPause, aStop, aCharge, aFind;
        public boolean usable() { return onS > 0 || aStart != null || aCharge != null; }
    }

    private final SharedPreferences prefs;
    public Spec(SharedPreferences prefs) { this.prefs = prefs; }

    static String category(String model) {
        String m = model.toLowerCase();
        if (m.contains(".vacuum.") || m.contains("sweeper") || m.contains(".robot")) return "vacuum";
        if (m.contains(".camera.") || m.contains("ipc")) return "camera";
        if (m.contains(".light.") || m.contains(".lamp") || m.contains(".bulb") || m.contains("yeelink") || m.contains("philips.light")) return "light";
        if (m.contains(".plug.") || m.contains(".outlet") || m.contains(".switch.") || m.contains(".ctrl_") || m.contains("powerstrip")) return "plug";
        return "other";
    }

    /** Eksik spec'leri indirir. Gerekirse büyük model listesini akış hâlinde tarar. */
    public void ensure(Set<String> models) throws Exception {
        Set<String> missingType = new HashSet<>();
        for (String m : models) if (!prefs.contains("spec:" + m) && !prefs.contains("type:" + m)) missingType.add(m);
        if (!missingType.isEmpty()) {
            Map<String, String> best = new HashMap<>();
            Map<String, Integer> bestScore = new HashMap<>();
            HttpURLConnection c = (HttpURLConnection) new URL("https://miot-spec.org/miot-spec-v2/instances?status=all").openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(60000);
            JsonReader r = new JsonReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
            r.beginObject();
            while (r.hasNext()) {
                if (!r.nextName().equals("instances")) { r.skipValue(); continue; }
                r.beginArray();
                while (r.hasNext()) {
                    String model = null, type = null, status = ""; int ver = 0;
                    r.beginObject();
                    while (r.hasNext()) {
                        String n = r.nextName();
                        switch (n) {
                            case "model": model = r.nextString(); break;
                            case "type": type = r.nextString(); break;
                            case "status": status = r.nextString(); break;
                            case "version": ver = r.nextInt(); break;
                            default: r.skipValue();
                        }
                    }
                    r.endObject();
                    if (model != null && type != null && missingType.contains(model)) {
                        int score = (status.equals("released") ? 1000 : 0) + ver;
                        Integer old = bestScore.get(model);
                        if (old == null || score > old) { bestScore.put(model, score); best.put(model, type); }
                    }
                }
                r.endArray();
            }
            r.close();
            c.disconnect();
            SharedPreferences.Editor e = prefs.edit();
            for (String m : missingType) e.putString("type:" + m, best.containsKey(m) ? best.get(m) : "");
            e.apply();
        }
        for (String m : models) {
            if (prefs.contains("spec:" + m)) continue;
            String type = prefs.getString("type:" + m, "");
            if (type.isEmpty()) continue;
            HttpURLConnection c = (HttpURLConnection) new URL("https://miot-spec.org/miot-spec-v2/instance?type=" + type).openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(30000);
            String body = MiCloud.readAll(c.getInputStream());
            c.disconnect();
            prefs.edit().putString("spec:" + m, compact(new JSONObject(body)).toString()).apply();
        }
    }

    /** Sadece ihtiyaç duyulan parçaları sakla (servis adı, özellik adı, erişim, durum listesi, eylemler). */
    static JSONObject compact(JSONObject spec) throws Exception {
        JSONArray out = new JSONArray();
        JSONArray ss = spec.optJSONArray("services");
        if (ss != null) for (int i = 0; i < ss.length(); i++) {
            JSONObject s = ss.getJSONObject(i);
            JSONObject o = new JSONObject();
            o.put("i", s.getInt("iid"));
            o.put("t", name(s.getString("type")));
            JSONArray ps = new JSONArray();
            JSONArray sp = s.optJSONArray("properties");
            if (sp != null) for (int k = 0; k < sp.length(); k++) {
                JSONObject p = sp.getJSONObject(k);
                String pn = name(p.getString("type"));
                if (!pn.equals("on") && !pn.equals("status") && !pn.equals("battery-level") && !pn.equals("motion-detection")) continue;
                JSONObject q = new JSONObject();
                q.put("i", p.getInt("iid")); q.put("t", pn);
                JSONArray acc = p.optJSONArray("access");
                q.put("w", acc != null && acc.toString().contains("write"));
                JSONArray vl = p.optJSONArray("value-list");
                if (vl != null) {
                    JSONObject m = new JSONObject();
                    for (int v = 0; v < vl.length(); v++) m.put(String.valueOf(vl.getJSONObject(v).optInt("value")), vl.getJSONObject(v).optString("description"));
                    q.put("v", m);
                }
                ps.put(q);
            }
            o.put("p", ps);
            JSONArray as = new JSONArray();
            JSONArray sa = s.optJSONArray("actions");
            if (sa != null) for (int k = 0; k < sa.length(); k++) {
                JSONObject a = sa.getJSONObject(k);
                as.put(new JSONObject().put("i", a.getInt("iid")).put("t", name(a.getString("type"))));
            }
            o.put("a", as);
            out.put(o);
        }
        return new JSONObject().put("s", out);
    }

    static String name(String urn) {
        String[] p = urn.split(":");
        return p.length > 3 ? p[3] : urn;
    }

    /** Cihazın yeteneklerini spec'ten doldurur. */
    public Dev build(JSONObject d) throws Exception {
        Dev v = new Dev();
        v.did = d.getString("did");
        v.name = d.optString("name", v.did);
        v.model = d.optString("model", "");
        v.online = d.optBoolean("isOnline", true);
        v.cat = category(v.model);
        String raw = prefs.getString("spec:" + v.model, null);
        if (raw == null) return v;
        JSONArray ss = new JSONObject(raw).getJSONArray("s");
        String[] onPriority = {"light", "switch", "outlet", "camera-control", "fan", "air-purifier", "heater", "humidifier"};
        int bestRank = 999;
        for (int i = 0; i < ss.length(); i++) {
            JSONObject s = ss.getJSONObject(i);
            String st = s.getString("t");
            int si = s.getInt("i");
            JSONArray ps = s.getJSONArray("p");
            for (int k = 0; k < ps.length(); k++) {
                JSONObject p = ps.getJSONObject(k);
                String pt = p.getString("t");
                if (pt.equals("on") && p.optBoolean("w")) {
                    if (st.contains("indicator") || st.contains("physical")) continue;
                    int rank = 50;
                    for (int x = 0; x < onPriority.length; x++) if (st.equals(onPriority[x])) rank = x;
                    if (rank < bestRank) { bestRank = rank; v.onS = si; v.onP = p.getInt("i"); }
                } else if (pt.equals("motion-detection") && p.optBoolean("w")) {
                    v.motS = si; v.motP = p.getInt("i");
                } else if (pt.equals("status") && (st.contains("vacuum") || st.contains("sweep")) && v.stS < 0) {
                    v.stS = si; v.stP = p.getInt("i");
                    JSONObject m = p.optJSONObject("v");
                    if (m != null) for (java.util.Iterator<String> it = m.keys(); it.hasNext(); ) {
                        String key = it.next();
                        v.statusNames.put(Integer.parseInt(key), m.getString(key));
                    }
                } else if (pt.equals("battery-level") && v.batS < 0) {
                    v.batS = si; v.batP = p.getInt("i");
                }
            }
            JSONArray as = s.getJSONArray("a");
            for (int k = 0; k < as.length(); k++) {
                JSONObject a = as.getJSONObject(k);
                String at = a.getString("t");
                int[] ref = {si, a.getInt("i")};
                if (at.equals("start-sweep") || (at.equals("start-clean") && v.aStart == null)) v.aStart = ref;
                else if (at.equals("pause") || at.equals("pause-sweeping")) { if (v.aPause == null) v.aPause = ref; }
                else if (at.equals("stop-sweeping") || at.equals("stop-clean")) v.aStop = ref;
                else if (at.equals("start-charge")) v.aCharge = ref;
                else if (at.equals("find-device") || at.equals("identify")) { if (v.aFind == null) v.aFind = ref; }
            }
        }
        if (v.aStart != null || v.aCharge != null) v.cat = "vacuum";
        return v;
    }

    /** Durum açıklamasını Türkçeye çevirir. */
    public static String statusTr(String en) {
        if (en == null) return "Bilinmiyor";
        String s = en.toLowerCase();
        if (s.contains("go charg") || s.contains("returning") || s.contains("back")) return "Şarja dönüyor";
        if (s.contains("charged") || s.contains("full")) return "Şarj dolu";
        if (s.contains("charg")) return "Şarj oluyor";
        if (s.contains("sweep") && s.contains("mop")) return "Süpürüp siliyor";
        if (s.contains("mop")) return "Siliyor";
        if (s.contains("sweep") || s.contains("clean") || s.contains("busy") || s.contains("working")) return "Temizliyor";
        if (s.contains("pause")) return "Duraklatıldı";
        if (s.contains("idle") || s.contains("standby") || s.contains("ready")) return "Beklemede";
        if (s.contains("sleep")) return "Uyku modunda";
        if (s.contains("error") || s.contains("fault")) return "Hata var";
        return en;
    }
}
