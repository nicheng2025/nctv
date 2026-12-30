package com.fongmi.android.tv.account;

import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.bean.Config;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 拟诚影视账号/会员（对接自建后端 /api/v2/*）
 * 仅做网络与本地状态，不依赖 UI；阻塞方法须在子线程调用。
 */
public final class NcAuth {

    public static final String BASE = "https://nctv.kkuu.top";
    private static final String PREF = "nc_auth";

    public static class Result {
        public boolean reachable;
        public boolean ok;
        public boolean vip;
        public String status = "";
        public String message = "";
        public String token = "";
        public String username = "";
        public String groupName = "";
        public String expireText = "";
    }

    private NcAuth() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String token(Context c) {
        return sp(c).getString("token", "");
    }

    public static boolean hasToken(Context c) {
        return !token(c).isEmpty();
    }

    public static void saveToken(Context c, String t) {
        sp(c).edit().putString("token", t == null ? "" : t).apply();
    }

    public static void clearToken(Context c) {
        sp(c).edit().remove("token").apply();
    }

    /** 记录上一次生效的配置 id，用于配置/token 变化后迁移本地观看历史 */
    public static int lastCid(Context c) {
        return sp(c).getInt("last_cid", 0);
    }

    public static void saveLastCid(Context c, int cid) {
        sp(c).edit().putInt("last_cid", cid).apply();
    }

    /** 用户选定的站点 key，重新登录换 cid 后仍可恢复 */
    public static String lastSiteKey(Context c) {
        return sp(c).getString("last_site_key", "");
    }

    public static void saveLastSiteKey(Context c, String key) {
        sp(c).edit().putString("last_site_key", key == null ? "" : key).apply();
    }

    public static String lastAccount(Context c) {
        return sp(c).getString("account", "");
    }

    public static void saveAccount(Context c, String account) {
        sp(c).edit().putString("account", account == null ? "" : account).apply();
    }

    public static void saveProfile(Context c, String username, String group, String expire) {
        sp(c).edit()
                .putString("p_user", username == null ? "" : username)
                .putString("p_group", group == null ? "" : group)
                .putString("p_expire", expire == null ? "" : expire)
                .apply();
    }

    /** 给设置页展示的一行会员信息 */
    public static String profile(Context c) {
        String u = sp(c).getString("p_user", "");
        if (u.isEmpty()) return "未登录";
        String g = sp(c).getString("p_group", "");
        String e = sp(c).getString("p_expire", "");
        return u + (g.isEmpty() ? "" : " · " + g) + (e.isEmpty() ? "" : "（" + e + "）");
    }

    /** 退出登录：通知后端 /api/v2/logout 并清本地 token（阻塞，子线程） */
    public static void logout(Context c) {
        String t = token(c);
        if (!t.isEmpty()) {
            try {
                post("/api/v2/logout", "", t);
            } catch (Exception ignored) {
            }
        }
        clearToken(c);
        saveProfile(c, "", "", "");
    }

    /** 当前 token 对应的配置地址（后端代发多仓，带 token） */
    public static String configUrl(Context c) {
        return BASE + "/api/v2/cfg?tk=" + token(c);
    }

    /** 把代发配置地址设为 App 当前点播配置；沿用原 Config 行（只改 URL），保持 cid 不变，观看历史/收藏才不会看起来丢失 */
    public static void applyConfig(Context c) {
        String t = token(c);
        if (t.isEmpty()) return;
        String url = configUrl(c);
        String prefix = BASE + "/api/v2/cfg";
        int keepId = 0;
        try {
            Config cur = Config.vod();
            if (cur != null && cur.getId() != 0 && cur.getUrl() != null && cur.getUrl().startsWith(prefix)) {
                if (!cur.getUrl().equals(url)) {
                    cur.setUrl(url);
                    cur.name("拟诚影视");
                    cur.update();
                }
                keepId = cur.getId();
            } else {
                Config it = Config.find(url, 0).name("拟诚影视").update();
                keepId = it.getId();
            }
            for (Config x : Config.getAll(0)) {
                if (x.getId() != keepId && x.getUrl() != null && x.getUrl().startsWith(prefix)) {
                    x.delete();
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** 登录（阻塞，子线程） */
    public static Result login(Context c, String account, String password) {
        Result r = new Result();
        try {
            String form = "account=" + URLEncoder.encode(account, "UTF-8")
                    + "&password=" + URLEncoder.encode(password, "UTF-8");
            JSONObject obj = post("/api/v2/login", form, null);
            r.reachable = true;
            r.ok = obj.optBoolean("ok", false);
            r.status = obj.optString("status", "");
            r.message = obj.optString("msg", "");
            if (r.ok) {
                JSONObject data = obj.optJSONObject("data");
                if (data != null) {
                    r.token = data.optString("token", "");
                    fillUser(r, data.optJSONObject("user"));
                    if (!r.token.isEmpty()) saveToken(c, r.token);
                    saveProfile(c, r.username, r.groupName, r.expireText);
                }
            }
        } catch (Exception e) {
            r.reachable = false;
            r.message = "网络异常，请检查网络后重试";
        }
        return r;
    }

    /** 校验当前 token 与会员状态（阻塞，子线程） */
    public static Result check(Context c) {
        Result r = new Result();
        String t = token(c);
        if (t.isEmpty()) {
            r.reachable = true;
            r.status = "no_token";
            r.message = "请先登录";
            return r;
        }
        try {
            JSONObject obj = get("/api/v2/me", t);
            r.reachable = true;
            r.ok = obj.optBoolean("ok", false);
            r.status = obj.optString("status", "");
            r.message = obj.optString("msg", "");
            if (r.ok) {
                fillUser(r, obj.optJSONObject("data"));
                saveProfile(c, r.username, r.groupName, r.expireText);
            } else if ("bad_token".equals(r.status) || "disabled".equals(r.status)) {
                clearToken(c);
            }
        } catch (Exception e) {
            r.reachable = false;
            r.message = "网络异常";
        }
        return r;
    }

    private static void fillUser(Result r, JSONObject u) {
        if (u == null) return;
        r.vip = u.optBoolean("vip", false);
        r.username = u.optString("username", "");
        r.groupName = u.optString("group_name", "");
        r.expireText = u.optString("vip_expire_text", "");
    }

    private static JSONObject get(String path, String token) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(BASE + path).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("token", token);
        return read(conn);
    }

    private static JSONObject post(String path, String form, String token) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(BASE + path).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        conn.setRequestProperty("Accept", "application/json");
        if (token != null) conn.setRequestProperty("token", token);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(form.getBytes(StandardCharsets.UTF_8));
        }
        return read(conn);
    }

    private static JSONObject read(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        StringBuilder sb = new StringBuilder();
        if (is != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        conn.disconnect();
        return new JSONObject(sb.toString());
    }
}
