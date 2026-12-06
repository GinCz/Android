package com.gincz.telegrambot;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.gincz.telegrambot.data.ConfigManager;
import com.gincz.telegrambot.data.AccessManager;
import com.gincz.telegrambot.data.OfflineQueue;
import com.gincz.telegrambot.service.HeartbeatManager;
import com.gincz.telegrambot.service.NotificationListener;
import com.gincz.telegrambot.service.TelegramPollingService;
import com.gincz.telegrambot.transport.KumaPinger;
import com.gincz.telegrambot.transport.TelegramClient;
import com.gincz.telegrambot.util.UpdateManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {

    private TextView tvMaskedToken;
    private Button btnEditToken;
    private Button btnToggleService;
    private TextView tvChatId;
    private Button btnEditChatId;
    private TextView tvDeviceName;
    private Button btnEditDeviceName;
    private TextView tvSim1Name;
    private Button btnEditSim1Name;
    private View layoutSim1Name;
    private TextView tvSim1Number;
    private Button btnEditSim1Number;
    private View layoutSim1Number;
    private TextView tvSim2Name;
    private Button btnEditSim2Name;
    private View layoutSim2Name;
    private TextView tvSim2Number;
    private Button btnEditSim2Number;
    private View layoutSim2Number;
    private CheckBox cbChargingStatus;
    private CheckBox cbBatteryLow;
    private CheckBox cbMissedCalls;
    private CheckBox cbIncomingCalls;
    private CheckBox cbUssdMessages;
    private CheckBox cbPairingAllowed;
    private Button btnPairingCode;
    private TextView tvQueueStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Enforce IPv4 priority to eliminate 5-10 second dual-stack IPv6 connection timeouts on Android 5.0+
        try {
            System.setProperty("java.net.preferIPv4Stack", "true");
            System.setProperty("java.net.preferIPv6Addresses", "false");
            System.setProperty("http.keepAlive", "true");
            System.setProperty("http.maxConnections", "8");
        } catch (Exception ignored) {}

        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        setContentView(R.layout.activity_main);

        tvMaskedToken = findViewById(R.id.tv_masked_token);
        btnEditToken = findViewById(R.id.btn_edit_token);
        btnToggleService = findViewById(R.id.btn_toggle_service);
        if (btnEditToken != null) {
            btnEditToken.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEditTokenDialog();
                }
            });
        }

        tvDeviceName = findViewById(R.id.tv_device_name);
        btnEditDeviceName = findViewById(R.id.btn_edit_device_name);
        View layoutDeviceName = findViewById(R.id.layout_device_name);
        View.OnClickListener editDeviceNameListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editDeviceName();
            }
        };
        if (btnEditDeviceName != null) btnEditDeviceName.setOnClickListener(editDeviceNameListener);
        if (layoutDeviceName != null) layoutDeviceName.setOnClickListener(editDeviceNameListener);

        tvChatId = findViewById(R.id.tv_chat_id);
        btnEditChatId = findViewById(R.id.btn_edit_chat_id);
        View layoutChatId = findViewById(R.id.layout_chat_id);
        View.OnClickListener editChatIdListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editChatId();
            }
        };
        if (btnEditChatId != null) btnEditChatId.setOnClickListener(editChatIdListener);
        if (layoutChatId != null) layoutChatId.setOnClickListener(editChatIdListener);

        tvSim1Name = findViewById(R.id.tv_sim1_name);
        btnEditSim1Name = findViewById(R.id.btn_edit_sim1_name);
        layoutSim1Name = findViewById(R.id.layout_sim1_name);
        View.OnClickListener editSim1NameListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editSim1Name();
            }
        };
        if (btnEditSim1Name != null) btnEditSim1Name.setOnClickListener(editSim1NameListener);
        if (layoutSim1Name != null) layoutSim1Name.setOnClickListener(editSim1NameListener);

        tvSim1Number = findViewById(R.id.tv_sim1_number);
        btnEditSim1Number = findViewById(R.id.btn_edit_sim1_number);
        layoutSim1Number = findViewById(R.id.layout_sim1_number);
        View.OnClickListener editSim1NumberListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editSim1Number();
            }
        };
        if (btnEditSim1Number != null) btnEditSim1Number.setOnClickListener(editSim1NumberListener);
        if (layoutSim1Number != null) layoutSim1Number.setOnClickListener(editSim1NumberListener);

        tvSim2Name = findViewById(R.id.tv_sim2_name);
        btnEditSim2Name = findViewById(R.id.btn_edit_sim2_name);
        layoutSim2Name = findViewById(R.id.layout_sim2_name);
        View.OnClickListener editSim2NameListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editSim2Name();
            }
        };
        if (btnEditSim2Name != null) btnEditSim2Name.setOnClickListener(editSim2NameListener);
        if (layoutSim2Name != null) layoutSim2Name.setOnClickListener(editSim2NameListener);

        tvSim2Number = findViewById(R.id.tv_sim2_number);
        btnEditSim2Number = findViewById(R.id.btn_edit_sim2_number);
        layoutSim2Number = findViewById(R.id.layout_sim2_number);
        View.OnClickListener editSim2NumberListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editSim2Number();
            }
        };
        if (btnEditSim2Number != null) btnEditSim2Number.setOnClickListener(editSim2NumberListener);
        if (layoutSim2Number != null) layoutSim2Number.setOnClickListener(editSim2NumberListener);

        cbChargingStatus = findViewById(R.id.cb_charging_status);
        cbBatteryLow = findViewById(R.id.cb_battery_low);
        cbMissedCalls = findViewById(R.id.cb_missed_calls);
        cbIncomingCalls = findViewById(R.id.cb_incoming_calls);
        cbUssdMessages = findViewById(R.id.cb_ussd_messages);
        cbPairingAllowed = findViewById(R.id.cb_pairing_allowed);
        btnPairingCode = findViewById(R.id.btn_pairing_code);
        tvQueueStatus = findViewById(R.id.tv_queue_status);

        if (btnToggleService != null) {
            btnToggleService.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean newState = !ConfigManager.getInstance(MainActivity.this).isServiceActive();
                    ConfigManager.getInstance(MainActivity.this).setServiceActive(newState);
                    updateServiceStateUi(newState);
                    if (newState) {
                        HeartbeatManager.scheduleNext(MainActivity.this);
                        TelegramPollingService.start(MainActivity.this);
                        Toast.makeText(MainActivity.this, "✅ Telegram-бот запущен", Toast.LENGTH_SHORT).show();
                    } else {
                        HeartbeatManager.cancel(MainActivity.this);
                        TelegramPollingService.stop(MainActivity.this);
                        Toast.makeText(MainActivity.this, "⏸️ Telegram-бот остановлен", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        if (cbChargingStatus != null) {
            cbChargingStatus.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    ConfigManager.getInstance(MainActivity.this).setChargingAlertsEnabled(isChecked);
                }
            });
        }

        if (cbBatteryLow != null) {
            cbBatteryLow.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    ConfigManager.getInstance(MainActivity.this).setBatteryLowAlertsEnabled(isChecked);
                }
            });
        }

        if (cbMissedCalls != null) {
            cbMissedCalls.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    ConfigManager.getInstance(MainActivity.this).setMissedCallsAlertsEnabled(isChecked);
                }
            });
        }

        if (cbIncomingCalls != null) {
            cbIncomingCalls.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    ConfigManager.getInstance(MainActivity.this).setIncomingCallsAlertsEnabled(isChecked);
                }
            });
        }

        if (cbPairingAllowed != null) {
            cbPairingAllowed.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    ConfigManager.getInstance(MainActivity.this).setPairingAllowed(isChecked);
                }
            });
        }

        if (btnPairingCode != null) {
            btnPairingCode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPairingCodeDialog();
                }
            });
        }

        if (cbUssdMessages != null) {
            cbUssdMessages.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    ConfigManager.getInstance(MainActivity.this).setUssdAlertsEnabled(isChecked);
                }
            });
        }

        Button btnSave = findViewById(R.id.btn_save);
        Button btnTestTg = findViewById(R.id.btn_test_tg);
        Button btnWhitelist = findViewById(R.id.btn_whitelist);
        Button btnNotifPermission = findViewById(R.id.btn_notif_permission);
        Button btnUpdateSignature = findViewById(R.id.btn_update_signature);

        String currentVer = UpdateManager.getCurrentVersionName(this);
        btnUpdateSignature.setText(String.format(getString(R.string.footer_signature), currentVer));
        btnUpdateSignature.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UpdateManager.checkForUpdates(MainActivity.this, false);
            }
        });

        loadSettings();
        ensurePairingOnFreshInstall();
        ensurePermissionsOnboarding();

        Button btnAllPermissions = findViewById(R.id.btn_all_permissions);
        if (btnAllPermissions != null) {
            btnAllPermissions.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, PermissionsActivity.class));
                }
            });
        }

        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                Toast.makeText(MainActivity.this, "Настройки сохранены!", Toast.LENGTH_SHORT).show();
            }
        });

        btnTestTg.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                sendTestTelegramMessage();
            }
        });

        btnNotifPermission.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        });

        btnWhitelist.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAppWhitelistDialog();
            }
        });

        View rootLayout = findViewById(R.id.scroll_view_main);
        if (rootLayout != null) {
            rootLayout.requestFocus();
        }
        View currentFocus = getCurrentFocus();
        if (currentFocus != null) {
            currentFocus.clearFocus();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateServiceAndQueueStatus();
        boolean isActive = ConfigManager.getInstance(this).isServiceActive();
        updateServiceStateUi(isActive);
        if (isActive) {
            TelegramPollingService.start(this);
        }
        View currentFocus = getCurrentFocus();
        if (currentFocus != null) {
            currentFocus.clearFocus();
        }
        Button btnUpdateSignature = findViewById(R.id.btn_update_signature);
        if (btnUpdateSignature != null) {
            String ver = UpdateManager.getCurrentVersionName(this);
            btnUpdateSignature.setText(String.format(getString(R.string.footer_signature), ver));
        }
    }

    private void updateServiceStateUi(boolean isActive) {
        if (btnToggleService != null) {
            if (isActive) {
                btnToggleService.setText("Остановить Telegram-бот");
                btnToggleService.setBackgroundColor(0xFFD32F2F);
            } else {
                btnToggleService.setText("Запустить Telegram-бот");
                btnToggleService.setBackgroundColor(0xFF2E7D32);
            }
        }
    }

    private void loadSettings() {
        ConfigManager config = ConfigManager.getInstance(this);
        updateMaskedTokenDisplay();
        if (tvChatId != null) tvChatId.setText(config.getChatId().isEmpty() ? "(не задан)" : config.getChatId());
        if (tvDeviceName != null) tvDeviceName.setText(config.getDeviceName().isEmpty() ? "DOOGEE X3" : config.getDeviceName());
        if (tvSim1Name != null) tvSim1Name.setText(config.getSim1Name().isEmpty() ? "(не задано)" : config.getSim1Name());
        if (tvSim1Number != null) tvSim1Number.setText(config.getSim1Number().isEmpty() ? "(не задан)" : config.getSim1Number());
        if (tvSim2Name != null) tvSim2Name.setText(config.getSim2Name().isEmpty() ? "(не задано)" : config.getSim2Name());
        if (tvSim2Number != null) tvSim2Number.setText(config.getSim2Number().isEmpty() ? "(не задан)" : config.getSim2Number());
        boolean isActive = config.isServiceActive();
        if (cbChargingStatus != null) cbChargingStatus.setChecked(config.isChargingAlertsEnabled());
        if (cbBatteryLow != null) cbBatteryLow.setChecked(config.isBatteryLowAlertsEnabled());
        if (cbMissedCalls != null) cbMissedCalls.setChecked(config.isMissedCallsAlertsEnabled());
        if (cbIncomingCalls != null) cbIncomingCalls.setChecked(config.isIncomingCallsAlertsEnabled());
        if (cbUssdMessages != null) cbUssdMessages.setChecked(config.isUssdAlertsEnabled());
        if (cbPairingAllowed != null) cbPairingAllowed.setChecked(config.isPairingAllowed());
        updateServiceStateUi(isActive);
    }

    private void saveSettings() {
        ConfigManager config = ConfigManager.getInstance(this);
        if (cbChargingStatus != null) config.setChargingAlertsEnabled(cbChargingStatus.isChecked());
        if (cbBatteryLow != null) config.setBatteryLowAlertsEnabled(cbBatteryLow.isChecked());
        if (cbMissedCalls != null) config.setMissedCallsAlertsEnabled(cbMissedCalls.isChecked());
        if (cbIncomingCalls != null) config.setIncomingCallsAlertsEnabled(cbIncomingCalls.isChecked());
        if (cbUssdMessages != null) config.setUssdAlertsEnabled(cbUssdMessages.isChecked());
        if (cbPairingAllowed != null) config.setPairingAllowed(cbPairingAllowed.isChecked());

        if (config.isServiceActive()) {
            HeartbeatManager.scheduleNext(this);
            TelegramPollingService.start(this);
        } else {
            TelegramPollingService.stop(this);
        }
    }

    private void updateMaskedTokenDisplay() {
        String token = ConfigManager.getInstance(this).getBotToken();
        tvMaskedToken.setText(maskToken(token));
    }

    private String maskToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            return "(ключ не задан)";
        }
        token = token.trim();
        if (token.length() <= 14) {
            return "••••••••••••";
        }
        int prefixLen = Math.min(10, token.length() / 3);
        int suffixLen = Math.min(6, token.length() / 4);
        String prefix = token.substring(0, prefixLen);
        String suffix = token.substring(token.length() - suffixLen);
        return prefix + "••••••••••••" + suffix;
    }

    private interface OnFieldSavedListener {
        void onSaved(String value);
    }

    private void showEditFieldDialog(final String title, final String currentValue, final int inputType, final String hint, final OnFieldSavedListener listener) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(title);

        final EditText input = new EditText(this);
        input.setInputType(inputType);
        input.setText(currentValue != null ? currentValue : "");
        if (input.getText().length() > 0) {
            input.setSelection(input.getText().length());
        }
        if (hint != null) {
            input.setHint(hint);
        }
        input.setTextSize(16);
        input.setPadding(36, 28, 36, 28);

        builder.setView(input);

        builder.setPositiveButton("Сохранить", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                String val = input.getText().toString().trim();
                if (listener != null) {
                    listener.onSaved(val);
                }
            }
        });

        builder.setNeutralButton("📋 Вставить", null);
        builder.setNegativeButton("Отмена", null);

        final AlertDialog dialog = builder.create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Button btnPaste = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
                if (btnPaste != null) {
                    btnPaste.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            try {
                                android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cb != null && cb.hasPrimaryClip() && cb.getPrimaryClip().getItemCount() > 0) {
                                    CharSequence clipText = cb.getPrimaryClip().getItemAt(0).getText();
                                    if (clipText != null && clipText.length() > 0) {
                                        input.setText(clipText.toString().trim());
                                        input.setSelection(input.getText().length());
                                        Toast.makeText(MainActivity.this, "Вставлено из буфера", Toast.LENGTH_SHORT).show();
                                    } else {
                                        Toast.makeText(MainActivity.this, "Буфер обмена пуст", Toast.LENGTH_SHORT).show();
                                    }
                                } else {
                                    Toast.makeText(MainActivity.this, "Буфер обмена пуст", Toast.LENGTH_SHORT).show();
                                }
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, "Ошибка буфера: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                }
            }
        });

        dialog.show();
    }

    private void editDeviceName() {
        final ConfigManager config = ConfigManager.getInstance(this);
        showEditFieldDialog("Имя устройства (префикс)", config.getDeviceName(),
                android.text.InputType.TYPE_CLASS_TEXT, "DOOGEE X3",
                new OnFieldSavedListener() {
                    @Override
                    public void onSaved(String value) {
                        if (value.isEmpty()) value = "DOOGEE X3";
                        config.setDeviceName(value);
                        if (tvDeviceName != null) tvDeviceName.setText(value);
                        Toast.makeText(MainActivity.this, "Имя устройства сохранено", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void editChatId() {
        final ConfigManager config = ConfigManager.getInstance(this);
        showEditFieldDialog("Telegram Chat ID", config.getChatId(),
                android.text.InputType.TYPE_CLASS_TEXT, "261784949",
                new OnFieldSavedListener() {
                    @Override
                    public void onSaved(String value) {
                        config.setChatId(value);
                        if (tvChatId != null) tvChatId.setText(value.isEmpty() ? "(не задан)" : value);
                        Toast.makeText(MainActivity.this, "Chat ID сохранен", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void editSim1Name() {
        final ConfigManager config = ConfigManager.getInstance(this);
        showEditFieldDialog("SIM 1 (Слот 1): Имя", config.getSim1Name(),
                android.text.InputType.TYPE_CLASS_TEXT, "Tele2",
                new OnFieldSavedListener() {
                    @Override
                    public void onSaved(String value) {
                        config.setSim1Name(value);
                        if (tvSim1Name != null) tvSim1Name.setText(value.isEmpty() ? "(не задано)" : value);
                        Toast.makeText(MainActivity.this, "SIM 1 имя сохранено", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void editSim1Number() {
        final ConfigManager config = ConfigManager.getInstance(this);
        showEditFieldDialog("SIM 1 (Слот 1): Номер", config.getSim1Number(),
                android.text.InputType.TYPE_CLASS_PHONE, "+79775257620",
                new OnFieldSavedListener() {
                    @Override
                    public void onSaved(String value) {
                        config.setSim1Number(value);
                        if (tvSim1Number != null) tvSim1Number.setText(value.isEmpty() ? "(не задан)" : value);
                        Toast.makeText(MainActivity.this, "SIM 1 номер сохранен", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void editSim2Name() {
        final ConfigManager config = ConfigManager.getInstance(this);
        showEditFieldDialog("SIM 2 (Слот 2): Имя", config.getSim2Name(),
                android.text.InputType.TYPE_CLASS_TEXT, "MTS",
                new OnFieldSavedListener() {
                    @Override
                    public void onSaved(String value) {
                        config.setSim2Name(value);
                        if (tvSim2Name != null) tvSim2Name.setText(value.isEmpty() ? "(не задано)" : value);
                        Toast.makeText(MainActivity.this, "SIM 2 имя сохранено", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void editSim2Number() {
        final ConfigManager config = ConfigManager.getInstance(this);
        showEditFieldDialog("SIM 2 (Слот 2): Номер", config.getSim2Number(),
                android.text.InputType.TYPE_CLASS_PHONE, "+79122855763",
                new OnFieldSavedListener() {
                    @Override
                    public void onSaved(String value) {
                        config.setSim2Number(value);
                        if (tvSim2Number != null) tvSim2Number.setText(value.isEmpty() ? "(не задан)" : value);
                        Toast.makeText(MainActivity.this, "SIM 2 номер сохранен", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void showEditTokenDialog() {
        final ConfigManager config = ConfigManager.getInstance(this);
        showEditFieldDialog("Telegram Bot Token", config.getBotToken(),
                android.text.InputType.TYPE_CLASS_TEXT, "123456789:ABCdefGhIJKlmNoPQRsTUVwxyZ",
                new OnFieldSavedListener() {
                    @Override
                    public void onSaved(String value) {
                        String previous = config.getBotToken();
                        config.setBotToken(value);
                        updateMaskedTokenDisplay();
                        if (!value.isEmpty() && !value.equals(previous)) {
                            validateTokenAndRestart();
                        } else if (value.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Токен очищен", Toast.LENGTH_SHORT).show();
                            TelegramPollingService.stop(MainActivity.this);
                        }
                    }
                });
    }

    private void validateTokenAndRestart() {
        final ConfigManager config = ConfigManager.getInstance(this);
        if (config.getBotToken().isEmpty()) {
            Toast.makeText(this, "Токен бота не задан", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "Проверяю токен бота...", Toast.LENGTH_SHORT).show();
        TelegramClient.getMeAsync(this, new TelegramClient.BotInfoCallback() {
            @Override
            public void onResult(final String username, final String error) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (username != null) {
                            Toast.makeText(MainActivity.this,
                                    "✅ Токен верный: @" + username, Toast.LENGTH_LONG).show();
                            // Restart polling so the new bot starts receiving commands
                            if (config.isServiceActive()) {
                                TelegramPollingService.stop(MainActivity.this);
                                TelegramPollingService.start(MainActivity.this);
                            }
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "⚠️ Токен не принят Telegram: " + error, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });
    }

    private void ensurePairingOnFreshInstall() {
        try {
            ConfigManager config = ConfigManager.getInstance(this);
            AccessManager access = AccessManager.getInstance(this);
            boolean freshInstall = config.getChatId().isEmpty() && access.getAuthorizedUsers().isEmpty();
            if (freshInstall && !config.isPairingAllowed()) {
                config.setPairingAllowed(true);
                if (cbPairingAllowed != null) cbPairingAllowed.setChecked(true);
                Toast.makeText(this,
                        "Первый запуск: сопряжение включено. Нажмите «Показать код сопряжения» и отправьте боту /pair КОД",
                        Toast.LENGTH_LONG).show();
            }
        } catch (Exception ignored) {}
    }

    private void showPairingCodeDialog() {
        final ConfigManager config = ConfigManager.getInstance(this);
        config.setPairingAllowed(true);
        if (cbPairingAllowed != null) cbPairingAllowed.setChecked(true);

        AccessManager access = AccessManager.getInstance(this);
        final String code = access.getActivePairingCode();

        StringBuilder message = new StringBuilder();
        message.append("Введите этот код в Telegram-боте:\n\n");
        message.append("/pair ").append(code).append("\n\n");
        message.append("Код действует 15 минут. Сопряжение новых пользователей включено.");

        new AlertDialog.Builder(this)
                .setTitle("🔑 Код сопряжения")
                .setMessage(message.toString())
                .setPositiveButton("📋 Скопировать", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            android.content.ClipboardManager cb =
                                    (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cb != null) {
                                cb.setPrimaryClip(android.content.ClipData.newPlainText("/pair " + code, "/pair " + code));
                                Toast.makeText(MainActivity.this,
                                        "Команда /pair скопирована — отправьте её боту", Toast.LENGTH_SHORT).show();
                            }
                        } catch (Exception ignored) {}
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void updateServiceAndQueueStatus() {
        int queueCount = OfflineQueue.getInstance(this).getCount();
        if (tvQueueStatus != null) {
            tvQueueStatus.setText("Очередь офлайн-сообщений: " + queueCount + " шт.");
        }
    }

    private boolean isNotificationServiceEnabled() {
        String pkgName = getPackageName();
        final String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (!TextUtils.isEmpty(flat)) {
            final String[] names = flat.split(":");
            for (String name : names) {
                final ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null && TextUtils.equals(pkgName, cn.getPackageName())) {
                    return true;
                }
            }
        }
        return false;
    }

    private void requestSmsPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            String[] perms = {
                    "android.permission.RECEIVE_SMS",
                    "android.permission.READ_SMS",
                    "android.permission.READ_PHONE_STATE",
                    "android.permission.READ_CALL_LOG"
            };
            List<String> needed = new ArrayList<>();
            for (String p : perms) {
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                    needed.add(p);
                }
            }
            if (!needed.isEmpty()) {
                requestPermissions(needed.toArray(new String[0]), 101);
            }
        }
    }

    private boolean hasAllCriticalPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        String[] perms = {
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.READ_PHONE_STATE",
                "android.permission.READ_CALL_LOG",
                "android.permission.READ_CONTACTS",
                "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO",
                "android.permission.ACCESS_FINE_LOCATION"
        };
        for (String p : perms) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void ensurePermissionsOnboarding() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        if (hasAllCriticalPermissions()) return;
        ConfigManager config = ConfigManager.getInstance(this);
        Intent intent = new Intent(this, PermissionsActivity.class);
        intent.putExtra("auto_request", !config.isPermissionPromptShown());
        config.setPermissionPromptShown(true);
        startActivity(intent);
    }

    private void sendTestTelegramMessage() {
        ConfigManager cfg = ConfigManager.getInstance(this);
        String deviceName = cfg.getDeviceName();
        String sim1 = cfg.getSim1Name();
        String sim1Num = cfg.getSim1Number();
        String sim2 = cfg.getSim2Name();
        String sim2Num = cfg.getSim2Number();

        StringBuilder sb = new StringBuilder();
        sb.append("🚀 <b>[").append(TelegramClient.escapeHtml(deviceName)).append(" • Тест связи]</b>\n");
        sb.append("Шлюз GIN-Telegram-Bot успешно настроен и готов к приёму входящих сообщений.\n\n");
        sb.append("<b>Конфигурация SIM:</b>\n");
        sb.append("• <b>SIM 1:</b> ").append(TelegramClient.escapeHtml(sim1));
        if (sim1Num != null && !sim1Num.trim().isEmpty()) {
            sb.append(" (<code>").append(TelegramClient.escapeHtml(sim1Num.trim())).append("</code>)");
        }
        sb.append("\n• <b>SIM 2:</b> ").append(TelegramClient.escapeHtml(sim2));
        if (sim2Num != null && !sim2Num.trim().isEmpty()) {
            sb.append(" (<code>").append(TelegramClient.escapeHtml(sim2Num.trim())).append("</code>)");
        }
        sb.append("\n\n<b>Статус:</b> Связь с Telegram Bot API подтверждена.");

        String html = sb.toString();

        Toast.makeText(this, "Отправка тестового сообщения...", Toast.LENGTH_SHORT).show();
        TelegramClient.sendAsync(this, html, false, new TelegramClient.SendCallback() {
            @Override
            public void onResult(final boolean success, final String error) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (success) {
                            Toast.makeText(MainActivity.this, "✅ Сообщение доставлено в Telegram!", Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(MainActivity.this, "❌ Ошибка отправки: " + (error != null ? error : "Неизвестно"), Toast.LENGTH_LONG).show();
                        }
                        updateServiceAndQueueStatus();
                    }
                });
            }
        });
    }



    // App Whitelist Dialog
    private static class AppItem {
        final String label;
        final String packageName;
        final Drawable icon;
        boolean selected;

        AppItem(String label, String packageName, Drawable icon, boolean selected) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.selected = selected;
        }
    }

    private void showAppWhitelistDialog() {
        final PackageManager pm = getPackageManager();
        List<ApplicationInfo> packages = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        final ConfigManager config = ConfigManager.getInstance(this);
        final Set<String> currentWhitelist = config.getWhitelistedPackages();

        final List<AppItem> appItems = new ArrayList<>();
        for (ApplicationInfo ai : packages) {
            // Ignore own app
            if (ai.packageName.equals(getPackageName())) continue;

            String label = pm.getApplicationLabel(ai).toString();
            Drawable icon = pm.getApplicationIcon(ai);
            boolean isChecked = currentWhitelist.contains(ai.packageName);
            appItems.add(new AppItem(label, ai.packageName, icon, isChecked));
        }

        // Sort: checked first, then alphabetically
        Collections.sort(appItems, new Comparator<AppItem>() {
            @Override
            public int compare(AppItem o1, AppItem o2) {
                if (o1.selected != o2.selected) {
                    return o1.selected ? -1 : 1;
                }
                return o1.label.compareToIgnoreCase(o2.label);
            }
        });

        final AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Выбор приложений для пересылки");

        ListView listView = new ListView(this);
        final BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return appItems.size();
            }

            @Override
            public Object getItem(int position) {
                return appItems.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                if (convertView == null) {
                    convertView = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_app_whitelist, parent, false);
                }
                final AppItem item = appItems.get(position);
                ImageView ivIcon = convertView.findViewById(R.id.iv_app_icon);
                TextView tvLabel = convertView.findViewById(R.id.tv_app_label);
                TextView tvPackage = convertView.findViewById(R.id.tv_app_package);
                CheckBox cbSelected = convertView.findViewById(R.id.cb_app_selected);

                ivIcon.setImageDrawable(item.icon);
                tvLabel.setText(item.label);
                tvPackage.setText(item.packageName);
                cbSelected.setChecked(item.selected);

                return convertView;
            }
        };

        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                AppItem item = appItems.get(position);
                item.selected = !item.selected;
                adapter.notifyDataSetChanged();
            }
        });

        builder.setView(listView);
        builder.setPositiveButton("Сохранить", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                Set<String> newWhitelist = new HashSet<>();
                for (AppItem item : appItems) {
                    if (item.selected) {
                        newWhitelist.add(item.packageName);
                    }
                }
                config.setWhitelistedPackages(newWhitelist);
                Toast.makeText(MainActivity.this, "Выбрано приложений: " + newWhitelist.size(), Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Отмена", null);
        builder.show();
    }
}
