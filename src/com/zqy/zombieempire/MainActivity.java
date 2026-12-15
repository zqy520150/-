package com.zqy.zombieempire;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;

/** 主界面：全屏竖屏承载 GameView，并负责自动更新流程。 */
public class MainActivity extends Activity implements GameView.Host {
    private GameView gameView;
    private boolean checking = false;
    private boolean downloading = false;
    private boolean awaitingPermission = false;
    private UpdateInfo pendingInfo;
    private File pendingApk;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // 让画面铺满刘海/挖孔屏：默认模式在横屏时会把刘海一侧留成黑边（截图左边的黑条）
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                // 直接写字段会在 android-23 编译包里找不到符号，用反射兼容各版本
                java.lang.reflect.Field f = WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode");
                f.setInt(lp, (Build.VERSION.SDK_INT >= 30) ? 3 : 1); // ALWAYS / SHORT_EDGES
                getWindow().setAttributes(lp);
            } catch (Throwable ignored) {}
        }
        applyImmersive();
        gameView = new GameView(this);
        gameView.setHost(this);
        setContentView(gameView);
        gameView.postDelayed(new Runnable() {
            @Override
            public void run() {
                checkUpdate(false);
            }
        }, 1800);
    }

    private void applyImmersive() {
        try {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (gameView != null) gameView.onAppResume();
        if (awaitingPermission) {
            awaitingPermission = false;
            if (pendingApk != null && pendingApk.exists() && canInstall()) {
                installUpdate();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (gameView != null) gameView.onAppPause();
    }

    private String installedVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable e) {
            return "0.0.0";
        }
    }

    private boolean canInstall() {
        if (android.os.Build.VERSION.SDK_INT < 26) return true;
        try {
            Object r = getPackageManager().getClass().getMethod("canRequestPackageInstalls")
                    .invoke(getPackageManager());
            return Boolean.TRUE.equals(r);
        } catch (Throwable e) {
            return true;
        }
    }

    @Override
    public void checkUpdate(final boolean manual) {
        if (checking || downloading) {
            if (manual) gameView.showToast("正在处理更新中…");
            return;
        }
        checking = true;
        if (manual) gameView.showToast("正在检查更新…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String local = installedVersion();
                UpdateInfo info = null;
                String err = null;
                try {
                    UpdateInfo latest = Updater.fetchLatest();
                    if (VersionUtil.isNewer(latest.version, local)) info = latest;
                } catch (Throwable e) {
                    err = String.valueOf(e.getMessage());
                }
                final UpdateInfo fInfo = info;
                final String fErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        checking = false;
                        if (gameView == null) return;
                        if (fInfo != null) {
                            pendingInfo = fInfo;
                            gameView.onUpdateFound(fInfo);
                        } else if (fErr != null) {
                            gameView.onUpdateCheckError(fErr, manual);
                        } else {
                            gameView.onUpdateNone(manual);
                        }
                    }
                });
            }
        }).start();
    }

    @Override
    public void downloadUpdate(final UpdateInfo info) {
        if (downloading) return;
        downloading = true;
        final File out = new File(getCacheDir(), "update.apk");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                try {
                    Updater.download(info.url, out, new Updater.Progress() {
                        @Override
                        public void onProgress(final int pct, final String note) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    if (gameView != null) gameView.onUpdateProgress(pct, note);
                                }
                            });
                        }
                    });
                } catch (Throwable e) {
                    err = String.valueOf(e.getMessage());
                }
                final String fErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        downloading = false;
                        if (gameView == null) return;
                        if (fErr == null) {
                            pendingApk = out;
                            pendingInfo = info;
                            gameView.onUpdateDownloaded();
                        } else {
                            gameView.onUpdateError(fErr);
                        }
                    }
                });
            }
        }).start();
    }

    @Override
    public void installUpdate() {
        if (pendingApk == null || !pendingApk.exists()) {
            if (gameView != null) gameView.onUpdateError("安装包不存在，请重新下载");
            return;
        }
        if (!canInstall()) {
            awaitingPermission = true;
            try {
                Intent it = new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES",
                        Uri.parse("package:" + getPackageName()));
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(it);
                if (gameView != null) gameView.showToast("请允许“僵尸与帝国”安装未知应用，返回后会自动安装");
            } catch (Throwable e) {
                if (gameView != null) gameView.showToast("无法打开安装权限设置，请手动允许安装未知应用");
            }
            return;
        }
        try {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            int id = installer.createSession(params);
            PackageInstaller.Session session = installer.openSession(id);
            FileInputStream fin = new FileInputStream(pendingApk);
            OutputStream os = session.openWrite("zombies-empire", 0, pendingApk.length());
            byte[] buf = new byte[16384];
            int n;
            while ((n = fin.read(buf)) > 0) os.write(buf, 0, n);
            session.fsync(os);
            os.close();
            fin.close();
            Intent cb = new Intent(this, InstallActivity.class);
            int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT | (1 << 25);
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(this, id, cb, flags);
            session.commit(pi.getIntentSender());
            session.close();
            if (gameView != null) gameView.onUpdateInstalling();
        } catch (Throwable e) {
            if (gameView != null) gameView.onUpdateError("安装失败：" + e.getMessage());
        }
    }
}
