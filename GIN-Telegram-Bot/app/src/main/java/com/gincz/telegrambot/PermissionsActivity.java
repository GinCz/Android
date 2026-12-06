package com.gincz.telegrambot;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * One-screen permission onboarding. Requests every capability the bot can use
 * (SMS, calls, contacts, camera, microphone, location, storage, notifications),
 * plus the two system-level switches that keep the service alive:
 * notification-listener access and battery optimization exemption.
 */
public class PermissionsActivity extends Activity {

    private static final int REQ_RUNTIME = 301;

    private static final String[][] PERMISSIONS = {
            {"android.permission.READ_SMS", "SMS — чтение и пересылка"},
            {"android.permission.RECEIVE_SMS", "SMS — приём входящих"},
            {"android.permission.READ_PHONE_STATE", "Состояние телефона и SIM"},
            {"android.permission.READ_CALL_LOG", "Журнал звонков"},
            {"android.permission.READ_CONTACTS", "Контакты"},
            {"android.permission.CAMERA", "Камера (фото и видео)"},
            {"android.permission.RECORD_AUDIO", "Микрофон (запись звука)"},
            {"android.permission.ACCESS_FINE_LOCATION", "Местоположение (GPS)"},
            {"android.permission.ACCESS_COARSE_LOCATION", "Местоположение (сеть)"}
    };

    private LinearLayout statusContainer;
    private TextView summary;
    private boolean autoRequestPending;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        autoRequestPending = getIntent() != null && getIntent().getBooleanExtra("auto_request", false);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF121212);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("Разрешения GIN-Telegram-Bot");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView intro = new TextView(this);
        intro.setText("Приложению нужны доступы, чтобы удалённо управлять телефоном: "
                + "читать SMS и звонки, снимать фото и видео, записывать звук, определять "
                + "местоположение и работать в фоне без остановки системой.\n\n"
                + "Все действия камеры и микрофона запускаются только по вашей команде из "
                + "Telegram и сопровождаются постоянным уведомлением службы.");
        intro.setTextColor(0xFFBDBDBD);
        intro.setTextSize(13);
        intro.setPadding(0, dp(12), 0, dp(16));
        root.addView(intro);

        summary = new TextView(this);
        summary.setTextColor(0xFFFFD54F);
        summary.setTextSize(14);
        summary.setPadding(0, 0, 0, dp(12));
        root.addView(summary);

        statusContainer = new LinearLayout(this);
        statusContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(statusContainer);

        root.addView(makeButton("✅ Запросить все разрешения", 0xFF2E7D32, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestRuntimePermissions();
            }
        }));

        root.addView(makeButton("🔔 Доступ к уведомлениям", 0xFF37474F, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                } catch (Exception e) {
                    Toast.makeText(PermissionsActivity.this, "Раздел недоступен на этом устройстве", Toast.LENGTH_SHORT).show();
                }
            }
        }));

        root.addView(makeButton("🔋 Отключить оптимизацию батареи", 0xFF37474F, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestBatteryExemption();
            }
        }));

        root.addView(makeButton("🚀 Автозапуск в фоне", 0xFF37474F, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAutostartSettings();
            }
        }));

        root.addView(makeButton("⚙️ Настройки приложения", 0xFF37474F, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception ignored) {}
            }
        }));

        setContentView(scroll);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        if (autoRequestPending) {
            autoRequestPending = false;
            if (!runtimeMissing().isEmpty()) {
                statusContainer.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        requestRuntimePermissions();
                    }
                }, 400);
            }
        }
    }

    private Button makeButton(String text, int color, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(15);
        button.setTextColor(0xFFFFFFFF);
        button.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        button.setLayoutParams(lp);
        button.setOnClickListener(listener);
        return button;
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private boolean granted(String permission) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private List<String> runtimeMissing() {
        List<String> missing = new ArrayList<>();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return missing;
        for (String[] entry : PERMISSIONS) {
            if (!granted(entry[0])) missing.add(entry[0]);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !granted("android.permission.POST_NOTIFICATIONS")) {
            missing.add("android.permission.POST_NOTIFICATIONS");
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !granted("android.permission.READ_EXTERNAL_STORAGE")) {
            missing.add("android.permission.READ_EXTERNAL_STORAGE");
        }
        return missing;
    }

    private void requestRuntimePermissions() {
        List<String> missing = runtimeMissing();
        if (missing.isEmpty()) {
            Toast.makeText(this, "Все разрешения уже выданы", Toast.LENGTH_SHORT).show();
            refresh();
            return;
        }
        requestPermissions(missing.toArray(new String[0]), REQ_RUNTIME);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_RUNTIME) {
            refresh();
            if (runtimeMissing().isEmpty()) {
                Toast.makeText(this, "✅ Все разрешения выданы", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Часть разрешений отклонена — выдайте их вручную", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void requestBatteryExemption() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            Toast.makeText(this, "Оптимизация батареи отсутствует на этой версии Android", Toast.LENGTH_SHORT).show();
            return;
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
            Toast.makeText(this, "Оптимизация батареи уже отключена", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this, "Раздел недоступен", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openAutostartSettings() {
        String[][] intents = {
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.letv.android.letvsafe", "com.letv.android.letvsafe.AutobootManageActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
                {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
                {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
                {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"},
                {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                {"com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"},
                {"com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"}
        };
        for (String[] target : intents) {
            try {
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(target[0], target[1]));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            } catch (Exception ignored) {}
        }
        Toast.makeText(this,
                "Автозапуск настраивается вручную в настройках прошивки (раздел «Автозапуск» или «Запуск приложений»)",
                Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {}
    }

    private boolean isNotificationAccessGranted() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (!TextUtils.isEmpty(flat)) {
            String[] names = flat.split(":");
            for (String name : names) {
                ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null && TextUtils.equals(getPackageName(), cn.getPackageName())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isBatteryExempt() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void refresh() {
        statusContainer.removeAllViews();

        int grantedCount = 0;
        for (String[] entry : PERMISSIONS) {
            boolean ok = granted(entry[0]);
            if (ok) grantedCount++;
            statusContainer.addView(makeRow(entry[1], ok));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            boolean ok = granted("android.permission.POST_NOTIFICATIONS");
            if (ok) grantedCount++;
            statusContainer.addView(makeRow("Уведомления (Android 13+)", ok));
        }
        statusContainer.addView(makeRow("Доступ к уведомлениям (пересылка Push)",
                isNotificationAccessGranted()));
        statusContainer.addView(makeRow("Оптимизация батареи отключена", isBatteryExempt()));

        int total = PERMISSIONS.length
                + (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? 1 : 0)
                + 2;
        summary.setText("Выдано " + grantedCount + " из " + total + " ключевых доступов (без учёта служебных)");
    }

    private View makeRow(String label, boolean ok) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView icon = new TextView(this);
        icon.setText(ok ? "✅" : "⛔");
        icon.setTextSize(16);
        row.addView(icon);

        TextView text = new TextView(this);
        text.setText("  " + label);
        text.setTextSize(14);
        text.setTextColor(ok ? 0xFFE0E0E0 : 0xFFFF8A80);
        row.addView(text);

        return row;
    }
}
