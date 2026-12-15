package com.deyan.evsaat;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Xiaomi bulut (Mi Home) istemcisi: QR / şifre ile giriş, cihaz listesi, MIoT komutları. */
public class MiCloud {

    public String userId = "", ssecurity = "", serviceToken = "", region = "de";
    private final String deviceId;
    private final String userAgent;
    private final Map<String, String> loginCookies = new LinkedHashMap<>();

    public static class NeedsVerification extends Exception {
        public final String url;
        NeedsVerification(String url) { super("Xiaomi ek doğrulama istiyor"); this.url = url; }
    }

    public MiCloud(String deviceId) {
        this.deviceId = deviceId;
        Random r = new SecureRandom();
        StringBuilder a = new StringBuilder();
        for (int i = 0; i < 13; i++) a.append((char) ('A' + r.nextInt(5)));
        userAgent = "Android-7.1.1-1.0.0-ONEPLUS A3010-136-" + a + " APP/xiaomi.smarthome APPV/62830";
    }

    public boolean isLoggedIn() {
        return !userId.isEmpty() && !ssecurity.isEmpty() && !serviceToken.isEmpty();
    }

    // ------------------------------------------------------------------ HTTP

    static class Resp { int code; String body; String location; Map<String, List<String>> headers; }

    private Resp http(String method, String url, String form, Map<String, String> headers, int readTimeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(readTimeoutMs);
        c.setRequestMethod(method);
        c.setRequestProperty("User-Agent", userAgent);
        c.setRequestProperty("Accept-Encoding", "identity");
        if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) c.setRequestProperty(h.getKey(), h.getValue());
        if (form != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            OutputStream o = c.getOutputStream();
            o.write(form.getBytes("UTF-8"));
            o.close();
        }
        Resp r = new Resp();
        r.code = c.getResponseCode();
        r.headers = c.getHeaderFields();
        r.location = c.getHeaderField("Location");
        InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
        r.body = in == null ? "" : readAll(in);
        // çerezleri topla
        for (Map.Entry<String, List<String>> e : r.headers.entrySet()) {
            if (e.getKey() == null || !e.getKey().equalsIgnoreCase("Set-Cookie")) continue;
            for (String v : e.getValue()) {
                String kv = v.split(";", 2)[0];
                int eq = kv.indexOf('=');
                if (eq > 0) {
                    String val = kv.substring(eq + 1).trim();
                    if (!val.isEmpty() && !val.equals("EXPIRED")) loginCookies.put(kv.substring(0, eq).trim(), val);
                }
            }
        }
        c.disconnect();
        return r;
    }

    static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }

    private String loginCookieHeader() {
        StringBuilder s = new StringBuilder("sdkVersion=accountsdk-18.8.15; deviceId=" + deviceId);
        for (Map.Entry<String, String> e : loginCookies.entrySet())
            if (!e.getKey().equals("sdkVersion") && !e.getKey().equals("deviceId"))
                s.append("; ").append(e.getKey()).append('=').append(e.getValue());
        return s.toString();
    }

    private static JSONObject startJson(String body) throws Exception {
        String b = body.replace("&&&START&&&", "").trim();
        return new JSONObject(b);
    }

    private static String enc(String s) throws Exception { return URLEncoder.encode(s, "UTF-8"); }

    // ------------------------------------------------------------------ GİRİŞ (QR)

    public static class QrInfo { public String qrImageUrl, loginUrl, lp; public int timeout; }

    public QrInfo qrStart() throws Exception {
        loginCookies.clear();
        String url = "https://account.xiaomi.com/longPolling/loginUrl?_qrsize=360"
                + "&qs=" + enc("%3Fsid%3Dxiaomiio%26_json%3Dtrue")
                + "&callback=" + enc("https://sts.api.io.mi.com/sts")
                + "&_hasLogo=false&sid=xiaomiio&serviceParam=&_locale=tr_TR&_dc=" + System.currentTimeMillis();
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Cookie", loginCookieHeader());
        JSONObject j = startJson(http("GET", url, null, h, 20000).body);
        QrInfo q = new QrInfo();
        q.qrImageUrl = j.getString("qr");
        q.loginUrl = j.optString("loginUrl");
        q.lp = j.getString("lp");
        q.timeout = j.optInt("timeout", 300);
        return q;
    }

    /** QR okutulana kadar bekler. true = giriş tamam, false = zaman aşımı (tekrar çağrılabilir). */
    public boolean qrWait(QrInfo q) throws Exception {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Cookie", loginCookieHeader());
        Resp r;
        try {
            r = http("GET", q.lp, null, h, 60000);
        } catch (java.net.SocketTimeoutException e) {
            return false;
        }
        if (r.body == null || !r.body.contains("{")) return false;
        JSONObject j = startJson(r.body);
        if (!j.has("ssecurity")) return false;
        finishLogin(j);
        return true;
    }

    // ------------------------------------------------------------------ GİRİŞ (şifre)

    public void passwordLogin(String user, String password) throws Exception {
        loginCookies.clear();
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Cookie", loginCookieHeader());
        JSONObject s1 = startJson(http("GET", "https://account.xiaomi.com/pass/serviceLogin?sid=xiaomiio&_json=true", null, h, 20000).body);
        String sign = s1.optString("_sign", "");

        String form = "sid=xiaomiio"
                + "&hash=" + md5Upper(password)
                + "&callback=" + enc("https://sts.api.io.mi.com/sts")
                + "&qs=" + enc("%3Fsid%3Dxiaomiio%26_json%3Dtrue")
                + "&user=" + enc(user)
                + "&_sign=" + enc(sign)
                + "&_json=true";
        h.put("Cookie", loginCookieHeader());
        JSONObject s2 = startJson(http("POST", "https://account.xiaomi.com/pass/serviceLoginAuth2", form, h, 20000).body);
        if (s2.has("notificationUrl") && !s2.isNull("notificationUrl") && s2.optString("ssecurity", "").isEmpty())
            throw new NeedsVerification(s2.getString("notificationUrl"));
        if (s2.optString("ssecurity", "").isEmpty()) {
            int code = s2.optInt("code", -1);
            if (code == 70016) throw new Exception("E-posta/telefon ya da şifre hatalı");
            if (s2.has("captchaUrl") && !s2.isNull("captchaUrl")) throw new Exception("Xiaomi resim doğrulaması istiyor. QR ile giriş yapın.");
            throw new Exception("Giriş reddedildi (kod " + code + ")");
        }
        finishLogin(s2);
    }

    // ------------------------------------------------------------------ İKİ ADIMLI DOĞRULAMA (e-posta / SMS kodu)

    private String tfaContext = "";
    private int tfaFlag = 8; // 8 = e-posta, 4 = telefon

    private static String abs(String base, String loc) throws Exception {
        return new URL(new URL(base), loc).toString();
    }

    private Map<String, String> hdr() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Cookie", loginCookieHeader());
        return h;
    }

    /** Yönlendirmeleri elle takip ederek GET (çerezleri toplar). */
    private Resp getFollow(String url) throws Exception {
        Resp r = null;
        for (int i = 0; i < 10 && url != null; i++) {
            r = http("GET", url, null, hdr(), 20000);
            if (r.code >= 300 && r.code < 400 && r.location != null) url = abs(url, r.location);
            else break;
        }
        return r;
    }

    private static String queryParam(String url, String name) throws Exception {
        String q = new URL(url).getQuery();
        if (q == null) return "";
        for (String kv : q.split("&")) {
            int e = kv.indexOf('=');
            if (e > 0 && kv.substring(0, e).equals(name)) return java.net.URLDecoder.decode(kv.substring(e + 1), "UTF-8");
        }
        return "";
    }

    /** Doğrulama kodunu gönderir. Dönen değer: "email" ya da "phone". */
    public String start2fa(String notificationUrl) throws Exception {
        getFollow(notificationUrl);
        tfaContext = queryParam(notificationUrl, "context");
        String ctx = enc(tfaContext);
        getFollow("https://account.xiaomi.com/identity/list?sid=xiaomiio&context=" + ctx + "&_locale=tr_TR");
        String[][] ways = {{"sendEmailTicket", "8", "email"}, {"sendPhoneTicket", "4", "phone"}};
        String lastErr = "Kod gönderilemedi";
        for (String[] w : ways) {
            String url = "https://account.xiaomi.com/identity/auth/" + w[0] + "?_dc=" + System.currentTimeMillis()
                    + "&sid=xiaomiio&context=" + ctx + "&mask=0&_locale=tr_TR";
            String ick = loginCookies.containsKey("ick") ? loginCookies.get("ick") : "";
            Resp r = http("POST", url, "retry=0&icode=&_json=true&ick=" + enc(ick), hdr(), 20000);
            try {
                JSONObject j = startJson(r.body);
                int code = j.optInt("code", -1);
                if (code == 0) { tfaFlag = Integer.parseInt(w[1]); return w[2]; }
                if (code == 70022) throw new Exception("Çok fazla deneme. Biraz bekleyip tekrar deneyin.");
                lastErr = j.optString("tips", j.optString("description", lastErr));
            } catch (org.json.JSONException ignored) { }
        }
        throw new Exception(lastErr);
    }

    /** Kullanıcının girdiği kodu doğrular ve oturumu tamamlar. */
    public void finish2fa(String code) throws Exception {
        String ctx = enc(tfaContext);
        String ick = loginCookies.containsKey("ick") ? loginCookies.get("ick") : "";
        String verify = tfaFlag == 4 ? "verifyPhone" : "verifyEmail";
        String url = "https://account.xiaomi.com/identity/auth/" + verify + "?_flag=" + tfaFlag
                + "&_json=true&sid=xiaomiio&context=" + ctx + "&mask=0&_locale=tr_TR";
        Resp r = http("POST", url, "_flag=" + tfaFlag + "&ticket=" + enc(code.trim()) + "&trust=true&_json=true&ick=" + enc(ick), hdr(), 20000);
        String finish = null;
        try {
            JSONObject j = startJson(r.body);
            int c = j.optInt("code", 0);
            if (c != 0) throw new Exception(c == 70014 ? "Kod hatalı" : j.optString("tips", "Kod doğrulanamadı (" + c + ")"));
            finish = j.optString("location", null);
        } catch (org.json.JSONException je) {
            finish = r.location;
            if (finish == null && r.body != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("https://account\\.xiaomi\\.com/identity/result/check\\?[^\"']+").matcher(r.body);
                if (m.find()) finish = m.group();
            }
        }
        if (finish == null || finish.isEmpty()) {
            String chk = "https://account.xiaomi.com/identity/result/check?sid=xiaomiio&context=" + ctx + "&_locale=tr_TR";
            Resp r0 = http("GET", chk, null, hdr(), 20000);
            if (r0.location != null) finish = abs(chk, r0.location);
        }
        if (finish == null || finish.isEmpty()) throw new Exception("Doğrulama tamamlanamadı");

        String endUrl = finish;
        if (finish.contains("identity/result/check")) {
            Resp r1 = http("GET", finish, null, hdr(), 20000);
            endUrl = r1.location != null ? abs(finish, r1.location) : null;
        }
        if (endUrl == null) throw new Exception("Doğrulama tamamlanamadı (adım 2)");

        Resp e = http("GET", endUrl, null, hdr(), 20000);
        if (e.code == 200 && e.body != null && e.body.contains("Tips")) e = http("GET", endUrl, null, hdr(), 20000);
        String prag = null;
        for (Map.Entry<String, List<String>> h : e.headers.entrySet())
            if (h.getKey() != null && h.getKey().equalsIgnoreCase("extension-pragma") && !h.getValue().isEmpty()) prag = h.getValue().get(0);
        if (prag != null) {
            JSONObject pj = new JSONObject(prag);
            if (pj.optString("ssecurity", "").length() > 4) ssecurity = pj.getString("ssecurity");
        }
        if (ssecurity.isEmpty()) throw new Exception("Güvenlik anahtarı alınamadı");

        String sts = e.location != null ? abs(endUrl, e.location) : null;
        if (sts == null && e.body != null) {
            int i = e.body.indexOf("https://sts.api.io.mi.com/sts");
            if (i >= 0) { int end = e.body.indexOf('"', i); sts = e.body.substring(i, end > i ? end : Math.min(e.body.length(), i + 300)).replace("\\u0026", "&").replace("&amp;", "&"); }
        }
        if (sts == null) throw new Exception("Oturum adresi alınamadı");
        getFollow(sts);
        serviceToken = loginCookies.containsKey("serviceToken") ? loginCookies.get("serviceToken") : "";
        if (serviceToken.isEmpty()) throw new Exception("Oturum anahtarı alınamadı");
        if (loginCookies.containsKey("userId")) userId = loginCookies.get("userId");
        if (userId == null || userId.isEmpty()) throw new Exception("Kullanıcı kimliği alınamadı");
    }

    private void finishLogin(JSONObject j) throws Exception {
        ssecurity = j.getString("ssecurity");
        userId = String.valueOf(j.get("userId"));
        String loc = j.getString("location");
        Map<String, String> h = new LinkedHashMap<>();
        // yönlendirmeleri elle takip et, serviceToken çerezini yakala
        for (int i = 0; i < 6 && loc != null; i++) {
            h.put("Cookie", loginCookieHeader());
            Resp r = http("GET", loc, null, h, 20000);
            if (loginCookies.containsKey("serviceToken")) break;
            loc = r.location;
        }
        serviceToken = loginCookies.containsKey("serviceToken") ? loginCookies.get("serviceToken") : "";
        if (serviceToken.isEmpty()) throw new Exception("Oturum anahtarı alınamadı");
    }

    // ------------------------------------------------------------------ API (RC4 şifreli)

    private String apiBase() {
        return region.equals("cn") ? "https://api.io.mi.com/app" : "https://" + region + ".api.io.mi.com/app";
    }

    public JSONObject api(String path, String data) throws Exception {
        byte[] rnd = new byte[8];
        new SecureRandom().nextBytes(rnd);
        long minutes = System.currentTimeMillis() / 60000L;
        byte[] nb = new byte[12];
        System.arraycopy(rnd, 0, nb, 0, 8);
        nb[8] = (byte) (minutes >> 24); nb[9] = (byte) (minutes >> 16); nb[10] = (byte) (minutes >> 8); nb[11] = (byte) minutes;
        String nonce = b64(nb);
        byte[] sec = b64d(ssecurity);
        byte[] cat = new byte[sec.length + nb.length];
        System.arraycopy(sec, 0, cat, 0, sec.length);
        System.arraycopy(nb, 0, cat, sec.length, nb.length);
        String signedNonce = b64(sha("SHA-256", cat));

        String hash = b64(sha("SHA-1", ("POST&" + path + "&data=" + data + "&" + signedNonce).getBytes("UTF-8")));
        String encData = rc4b64(signedNonce, data);
        String encHash = rc4b64(signedNonce, hash);
        String signature = b64(sha("SHA-1", ("POST&" + path + "&data=" + encData + "&rc4_hash__=" + encHash + "&" + signedNonce).getBytes("UTF-8")));

        String form = "data=" + enc(encData) + "&rc4_hash__=" + enc(encHash) + "&signature=" + enc(signature)
                + "&ssecurity=" + enc(ssecurity) + "&_nonce=" + enc(nonce);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-xiaomi-protocal-flag-cli", "PROTOCAL-HTTP2");
        h.put("MIOT-ENCRYPT-ALGORITHM", "ENCRYPT-RC4");
        h.put("Cookie", "userId=" + userId + "; yetAnotherServiceToken=" + serviceToken + "; serviceToken=" + serviceToken
                + "; locale=tr_TR; timezone=GMT+03:00; is_daylight=0; dst_offset=0; channel=MI_APP_STORE");
        Resp r = http("POST", apiBase() + path, form, h, 20000);
        if (r.code == 401 || r.code == 403) throw new AuthError();
        String body = r.body.trim();
        JSONObject j;
        if (body.startsWith("{")) j = new JSONObject(body);
        else j = new JSONObject(rc4dec(signedNonce, body));
        int code = j.optInt("code", 0);
        if (code == 3 || code == -6 || code == 401) throw new AuthError();
        if (code != 0) throw new Exception(j.optString("message", "Sunucu hatası " + code));
        return j;
    }

    public static class AuthError extends Exception { AuthError() { super("Oturum süresi doldu"); } }

    // ------------------------------------------------------------------ KAMERA (bulut hareket kayıtları)

    private String hostUrl(String host, String path) {
        String h = region.equals("cn") ? host : region + "." + host;
        return "https://" + h + path;
    }

    private static class Signed { String query; String signedNonce; }

    /** GET için RC4 imzalı sorgu dizesi üretir. path: /app/ öneki olmadan imzalanan yol. */
    private Signed signGet(String signPath, String data) throws Exception {
        byte[] rnd = new byte[8];
        new SecureRandom().nextBytes(rnd);
        long minutes = System.currentTimeMillis() / 60000L;
        byte[] nb = new byte[12];
        System.arraycopy(rnd, 0, nb, 0, 8);
        nb[8] = (byte) (minutes >> 24); nb[9] = (byte) (minutes >> 16); nb[10] = (byte) (minutes >> 8); nb[11] = (byte) minutes;
        String nonce = b64(nb);
        byte[] sec = b64d(ssecurity);
        byte[] cat = new byte[sec.length + nb.length];
        System.arraycopy(sec, 0, cat, 0, sec.length);
        System.arraycopy(nb, 0, cat, sec.length, nb.length);
        String signedNonce = b64(sha("SHA-256", cat));
        String hash = b64(sha("SHA-1", ("GET&" + signPath + "&data=" + data + "&" + signedNonce).getBytes("UTF-8")));
        String encData = rc4b64(signedNonce, data);
        String encHash = rc4b64(signedNonce, hash);
        String signature = b64(sha("SHA-1", ("GET&" + signPath + "&data=" + encData + "&rc4_hash__=" + encHash + "&" + signedNonce).getBytes("UTF-8")));
        Signed s = new Signed();
        s.signedNonce = signedNonce;
        s.query = "data=" + enc(encData) + "&rc4_hash__=" + enc(encHash) + "&signature=" + enc(signature)
                + "&ssecurity=" + enc(ssecurity) + "&_nonce=" + enc(nonce);
        return s;
    }

    private HttpURLConnection openApiGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", userAgent);
        c.setRequestProperty("Accept-Encoding", "identity");
        c.setRequestProperty("x-xiaomi-protocal-flag-cli", "PROTOCAL-HTTP2");
        c.setRequestProperty("MIOT-ENCRYPT-ALGORITHM", "ENCRYPT-RC4");
        c.setRequestProperty("Cookie", "userId=" + userId + "; yetAnotherServiceToken=" + serviceToken + "; serviceToken=" + serviceToken
                + "; locale=tr_TR; timezone=GMT+03:00; is_daylight=0; dst_offset=0; channel=MI_APP_STORE");
        return c;
    }

    public static class CamEvent { public String fileId, imgStoreId, type; public long time; }

    /** Kameranın buluttaki son hareket olayları (en yeni önce). */
    public List<CamEvent> cameraEvents(String did, String model, int limit) throws Exception {
        JSONObject d = new JSONObject();
        d.put("did", did); d.put("model", model); d.put("doorBell", false); d.put("eventType", "Default");
        d.put("needMerge", true); d.put("sortType", "DESC"); d.put("region", region.toUpperCase());
        d.put("language", "tr_TR"); d.put("beginTime", System.currentTimeMillis() - 7L * 24 * 3600 * 1000);
        d.put("endTime", System.currentTimeMillis() + 999); d.put("limit", limit);
        String path = "/common/app/get/eventlist";
        Signed s = signGet(path, d.toString());
        HttpURLConnection c = openApiGet(hostUrl("business.smartcamera.api.io.mi.com", path) + "?" + s.query);
        int code = c.getResponseCode();
        if (code == 401 || code == 403) throw new AuthError();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = in == null ? "" : readAll(in).trim();
        c.disconnect();
        JSONObject j = body.startsWith("{") ? new JSONObject(body) : new JSONObject(rc4dec(s.signedNonce, body));
        int rc = j.optInt("code", 0);
        if (rc == 3) throw new AuthError();
        if (rc != 0) throw new Exception(j.optString("message", "Kamera kayıtları alınamadı (" + rc + ")"));
        List<CamEvent> out = new java.util.ArrayList<>();
        JSONObject data = j.optJSONObject("data");
        JSONArray arr = data == null ? null : data.optJSONArray("thirdPartPlayUnits");
        if (arr == null && data != null) arr = data.optJSONArray("playUnits");
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject e = arr.getJSONObject(i);
            CamEvent ev = new CamEvent();
            ev.fileId = e.optString("fileId");
            ev.imgStoreId = e.optString("imgStoreId");
            ev.type = e.optString("eventType", "");
            ev.time = e.optLong("createTime", 0);
            if (!ev.fileId.isEmpty() && !ev.imgStoreId.isEmpty()) out.add(ev);
        }
        return out;
    }

    /** Olay fotoğrafını indirir ve şifresini çözer (JPEG baytları). */
    public byte[] cameraImage(String did, CamEvent ev) throws Exception {
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        JSONObject d = new JSONObject();
        d.put("did", did); d.put("fileId", ev.fileId); d.put("stoId", ev.imgStoreId); d.put("segmentIv", b64(iv));
        String path = "/miot/camera/app/v1/img";
        Signed s = signGet(path, d.toString());
        HttpURLConnection c = openApiGet(hostUrl("processor.smartcamera.api.io.mi.com", path) + "?" + s.query);
        int code = c.getResponseCode();
        if (code == 401 || code == 403) throw new AuthError();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while (in != null && (n = in.read(buf)) > 0) b.write(buf, 0, n);
        if (in != null) in.close();
        c.disconnect();
        byte[] raw = b.toByteArray();
        if (raw.length > 2 && (raw[0] & 0xff) == 0xFF && (raw[1] & 0xff) == 0xD8) return raw; // zaten JPEG
        byte[] key = b64d(ssecurity);
        try {
            javax.crypto.Cipher ci = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding");
            ci.init(javax.crypto.Cipher.DECRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"), new javax.crypto.spec.IvParameterSpec(iv));
            return ci.doFinal(raw);
        } catch (Exception e) {
            if (raw.length % 16 != 0) throw new Exception("Görüntü alınamadı");
            javax.crypto.Cipher ci = javax.crypto.Cipher.getInstance("AES/CBC/NoPadding");
            ci.init(javax.crypto.Cipher.DECRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"), new javax.crypto.spec.IvParameterSpec(iv));
            return ci.doFinal(raw);
        }
    }

    public JSONArray deviceList() throws Exception {
        JSONObject j = api("/home/device_list", "{\"getVirtualModel\":false,\"getHuamiDevices\":0}");
        JSONObject res = j.optJSONObject("result");
        return res == null ? new JSONArray() : res.optJSONArray("list") == null ? new JSONArray() : res.getJSONArray("list");
    }

    public JSONArray getProps(JSONArray params) throws Exception {
        JSONObject d = new JSONObject();
        d.put("params", params);
        JSONObject j = api("/miotspec/prop/get", d.toString());
        return j.optJSONArray("result") == null ? new JSONArray() : j.getJSONArray("result");
    }

    public void setProp(String did, int siid, int piid, Object value) throws Exception {
        JSONObject p = new JSONObject();
        p.put("did", did); p.put("siid", siid); p.put("piid", piid); p.put("value", value);
        JSONObject d = new JSONObject();
        d.put("params", new JSONArray().put(p));
        JSONObject j = api("/miotspec/prop/set", d.toString());
        JSONArray res = j.optJSONArray("result");
        if (res != null && res.length() > 0) {
            int c = res.getJSONObject(0).optInt("code", 0);
            if (c == -704042011) throw new Exception("Cihaz çevrimdışı");
            if (c < 0) throw new Exception("Cihaz komutu reddetti (" + c + ")");
        }
    }

    public void action(String did, int siid, int aiid) throws Exception {
        JSONObject p = new JSONObject();
        p.put("did", did); p.put("siid", siid); p.put("aiid", aiid); p.put("in", new JSONArray());
        JSONObject d = new JSONObject();
        d.put("params", p);
        JSONObject j = api("/miotspec/action", d.toString());
        JSONObject res = j.optJSONObject("result");
        if (res != null) {
            int c = res.optInt("code", 0);
            if (c == -704042011) throw new Exception("Cihaz çevrimdışı");
            if (c < 0) throw new Exception("Cihaz komutu reddetti (" + c + ")");
        }
    }

    // ------------------------------------------------------------------ yardımcılar

    static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }
    static byte[] b64d(String s) { return Base64.decode(s, Base64.DEFAULT); }

    static byte[] sha(String alg, byte[] in) throws Exception { return MessageDigest.getInstance(alg).digest(in); }

    static String md5Upper(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format("%02X", x & 0xff));
        return sb.toString();
    }

    /** RC4, ilk 1024 bayt atılarak (Xiaomi biçimi). */
    static byte[] rc4(byte[] key, byte[] data) {
        int[] S = new int[256];
        for (int i = 0; i < 256; i++) S[i] = i;
        for (int i = 0, j = 0; i < 256; i++) {
            j = (j + S[i] + (key[i % key.length] & 0xff)) & 0xff;
            int t = S[i]; S[i] = S[j]; S[j] = t;
        }
        int i = 0, j = 0;
        for (int k = 0; k < 1024; k++) {
            i = (i + 1) & 0xff; j = (j + S[i]) & 0xff;
            int t = S[i]; S[i] = S[j]; S[j] = t;
        }
        byte[] out = new byte[data.length];
        for (int k = 0; k < data.length; k++) {
            i = (i + 1) & 0xff; j = (j + S[i]) & 0xff;
            int t = S[i]; S[i] = S[j]; S[j] = t;
            out[k] = (byte) (data[k] ^ S[(S[i] + S[j]) & 0xff]);
        }
        return out;
    }

    static String rc4b64(String signedNonce, String plain) throws Exception {
        return b64(rc4(b64d(signedNonce), plain.getBytes("UTF-8")));
    }

    static String rc4dec(String signedNonce, String b64) throws Exception {
        return new String(rc4(b64d(signedNonce), b64d(b64)), "UTF-8");
    }
}
