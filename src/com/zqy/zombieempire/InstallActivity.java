package com.zqy.zombieempire;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Bundle;
import android.widget.Toast;

/** 接收 PackageInstaller 回调；需要用户确认时拉起系统确认界面。 */
public class InstallActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent it = getIntent();
        int status = it.getIntExtra(PackageInstaller.EXTRA_STATUS, -1);
        String msg = it.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = it.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                try {
                    startActivity(confirm);
                    finish();
                    return;
                } catch (Throwable ignored) {}
            }
            Toast.makeText(this, "没能打开安装界面", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        String text;
        switch (status) {
            case PackageInstaller.STATUS_SUCCESS: text = "更新完成"; break;
            case PackageInstaller.STATUS_FAILURE_ABORTED: text = "安装被取消"; break;
            case PackageInstaller.STATUS_FAILURE_BLOCKED: text = "安装被系统拦截，请允许安装未知应用"; break;
            case PackageInstaller.STATUS_FAILURE_CONFLICT: text = "签名冲突，无法覆盖安装"; break;
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE: text = "与当前系统不兼容"; break;
            case PackageInstaller.STATUS_FAILURE_INVALID: text = "安装包无效"; break;
            case PackageInstaller.STATUS_FAILURE_STORAGE: text = "存储空间不足"; break;
            default: text = "安装未完成（" + status + "）"; break;
        }
        android.util.Log.i("ZombieEmpire", text + " / " + msg);
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        finish();
    }
}
