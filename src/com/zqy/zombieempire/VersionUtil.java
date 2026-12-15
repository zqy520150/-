package com.zqy.zombieempire;

/** 版本号比较（供自动更新使用，纯 Java，可单测）。 */
public final class VersionUtil {
    private VersionUtil() {}

    /** 解析形如 "v0.12.3" 的版本号为主版本数组；非法返回 null。 */
    static int[] parse(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        if (s.length() == 0) return null;
        String[] parts = s.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            int n = 0;
            int digits = 0;
            for (int j = 0; j < p.length(); j++) {
                char c = p.charAt(j);
                if (c >= '0' && c <= '9') {
                    if (n > 100000000) break;
                    n = n * 10 + (c - '0');
                    digits++;
                } else {
                    break;
                }
            }
            if (digits == 0) return null;
            out[i] = n;
        }
        return out;
    }

    /** a 比 b 新返回正数，旧返回负数，相同返回 0；非法按相同处理。 */
    public static int compare(String a, String b) {
        int[] pa = parse(a);
        int[] pb = parse(b);
        if (pa == null || pb == null) return 0;
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? pa[i] : 0;
            int y = i < pb.length ? pb[i] : 0;
            if (x != y) return x > y ? 1 : -1;
        }
        return 0;
    }

    public static boolean isNewer(String remoteVersion, String localVersion) {
        return compare(remoteVersion, localVersion) > 0;
    }
}
