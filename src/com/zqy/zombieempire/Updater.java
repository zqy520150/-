package com.zqy.zombieempire;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipFile;

/** 检查 GitHub Release、下载新 APK（带国内加速镜像）。纯 java.net + org.json，不依赖第三方库。 */
public final class Updater {
    public interface Progress {
        void onProgress(int pct, String note);
    }

    public static final String REPO = "zqy520150/-";

    private Updater() {}

    public static UpdateInfo fetchLatest() throws Exception {
        Exception last = null;
        for (int i = 0; i < 2; i++) {
            try {
                String body = getText("https://api.github.com/repos/" + REPO + "/releases/latest", 6500);
                JSONObject o = new JSONObject(body);
                String tag = o.optString("tag_name", "").trim();
                if (tag.startsWith("v") || tag.startsWith("V")) tag = tag.substring(1);
                String notes = o.optString("body", "");
                String url = null, name = null;
                JSONArray arr = o.optJSONArray("assets");
                if (arr != null) {
                    for (int a = 0; a < arr.length(); a++) {
                        JSONObject as = arr.getJSONObject(a);
                        String nm = as.optString("name", "");
                        if (nm.toLowerCase().endsWith(".apk")) {
                            url = as.optString("browser_download_url", "");
                            name = nm;
                            if (nm.contains("ZombiesAndEmpire")) break;
                        }
                    }
                }
                if (tag.length() == 0 || url == null || url.length() == 0) {
                    throw new Exception("仓库里还没有可下载的安装包");
                }
                UpdateInfo info = new UpdateInfo();
                info.version = tag;
                info.notes = notes;
                info.url = url;
                info.assetName = name;
                return info;
            } catch (Exception e) {
                last = e;
                if (i == 0) sleep(900);
            }
        }
        throw last != null ? last : new Exception("检查更新失败");
    }

    static String getText(String url, int timeout) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeout);
        c.setReadTimeout(timeout);
        c.setRequestProperty("User-Agent", "zombies-empire-app");
        c.setRequestProperty("Accept", "application/vnd.github+json");
        int code = c.getResponseCode();
        if (code >= 400) {
            c.disconnect();
            throw new Exception("HTTP " + code);
        }
        InputStream in = c.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
            if (bos.size() > 512 * 1024) break;
        }
        in.close();
        c.disconnect();
        return new String(bos.toByteArray(), "UTF-8");
    }

    private static final String[] MIRROR_PREFIX = {
            "https://ghfast.top/", "https://gh-proxy.com/", "https://ghproxy.net/", ""};

    public static void download(String url, File out, Progress cb) throws Exception {
        Exception last = null;
        for (int i = 0; i < MIRROR_PREFIX.length; i++) {
            try {
                String note = MIRROR_PREFIX[i].length() == 0 ? "直连下载中" : "加速通道 " + (i + 1) + " 下载中";
                if (cb != null) cb.onProgress(0, note);
                downloadOne(MIRROR_PREFIX[i] + url, out, cb);
                verify(out);
                return;
            } catch (Exception e) {
                last = e;
                sleep(500);
            }
        }
        throw last != null ? last : new Exception("下载失败");
    }

    private static void downloadOne(String url, File out, Progress cb) throws Exception {
        String current = url;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(7000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", "zombies-empire-app");
            c.setRequestProperty("Accept", "application/octet-stream");
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new Exception("跳转地址缺失");
                if (loc.startsWith("/")) {
                    URL u = new URL(current);
                    loc = u.getProtocol() + "://" + u.getHost() + loc;
                }
                current = loc;
                continue;
            }
            if (code >= 400) {
                c.disconnect();
                throw new Exception("HTTP " + code);
            }
            int total = c.getContentLength();
            InputStream in = c.getInputStream();
            File tmp = new File(out.getAbsolutePath() + ".part");
            FileOutputStream fos = new FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            long done = 0;
            int lastPct = -1;
            long lastNote = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    int pct = (int) Math.min(100, done * 100 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        if (cb != null) cb.onProgress(pct, null);
                    }
                } else if (done - lastNote > 65536) {
                    lastNote = done;
                    if (cb != null) cb.onProgress(-1, (done / 1024) + " KB");
                }
            }
            fos.flush();
            fos.close();
            in.close();
            c.disconnect();
            if (done < 20000) throw new Exception("文件太小，下载可能不完整");
            if (out.exists()) out.delete();
            if (!tmp.renameTo(out)) {
                copy(tmp, out);
                tmp.delete();
            }
            return;
        }
        throw new Exception("重定向次数过多");
    }

    private static void verify(File apk) throws Exception {
        ZipFile z = null;
        try {
            z = new ZipFile(apk);
            boolean m = z.getEntry("AndroidManifest.xml") != null;
            boolean d = z.getEntry("classes.dex") != null;
            if (!m || !d) throw new Exception("安装包内容不完整");
        } finally {
            if (z != null) {
                try { z.close(); } catch (Exception ignored) {}
            }
        }
    }

    private static void copy(File a, File b) throws Exception {
        FileInputStream in = new FileInputStream(a);
        FileOutputStream out = new FileOutputStream(b);
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        out.close();
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (Exception ignored) {}
    }
}
