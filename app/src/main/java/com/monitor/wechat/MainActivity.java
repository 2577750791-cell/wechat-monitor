package com.monitor.wechat;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Collections;
import java.util.List;

/**
 * 主界面 - 微信智能监控配置中心
 */
public class MainActivity extends AppCompatActivity {

    // ===== 控件 =====
    private TextView tvStatus;
    private EditText etKeywords;          // 正向关键词
    private EditText etNegativeKeywords;  // 负面关键词
    private Switch switchRequirePhone;    // 必须含手机号
    private Switch switchClipboard;       // 存剪贴板
    private Switch switchMemo;            // 存备忘录
    private Switch switchWeb;             // 发送到网页
    private EditText etWebUrl;            // 网页地址
    private Button btnSaveConfig;
    private Button btnViewMemos;          // 查看备忘录文件
    private Button btnClearMessages;
    private TextView tvMessageCount;
    private RecyclerView rvMessages;

    private MessageAdapter messageAdapter;
    private ServiceStatusReceiver statusReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        loadConfig();
        registerReceivers();
    }

    /**
     * 初始化所有控件
     */
    private void initViews() {
        tvStatus = findViewById(R.id.tv_status);
        
        // 关键词配置区
        etKeywords = findViewById(R.id.et_keywords);
        etNegativeKeywords = findViewById(R.id.et_negative_keywords);
        switchRequirePhone = findViewById(R.id.switch_require_phone);

        // 存储方式区
        switchClipboard = findViewById(R.id.switch_clipboard);
        switchMemo = findViewById(R.id.switch_memo);
        switchWeb = findViewById(R.id.switch_web);
        etWebUrl = findViewById(R.id.et_web_url);

        // 按钮
        btnSaveConfig = findViewById(R.id.btn_save_config);
        btnViewMemos = findViewById(R.id.btn_view_memos);
        btnClearMessages = findViewById(R.id.btn_clear_messages);
        tvMessageCount = findViewById(R.id.tv_message_count);
        rvMessages = findViewById(R.id.rv_messages);

        // 消息列表（倒序显示，最新的在前面）
        rvMessages.setLayoutManager(new LinearLayoutManager(this));
        messageAdapter = new MessageAdapter();
        rvMessages.setAdapter(messageAdapter);

        // 保存按钮
        btnSaveConfig.setOnClickListener(v -> saveConfig());

        // 清空按钮
        btnClearMessages.setOnClickListener(v -> {
            MessageStorage.clearAll(this);
            refreshMessageList();
            Toast.makeText(this, "✅ 已清空本地记录", Toast.LENGTH_SHORT).show();
        });

        // 查看备忘录
        btnViewMemos.setOnClickListener(v -> {
            String[] memoFiles = MemoStorage.getMemoFiles(this);
            if (memoFiles.length == 0) {
                Toast.makeText(this, "暂无备忘记录", Toast.LENGTH_SHORT).show();
                return;
            }
            
            // 显示最近的备忘内容
            String content = MemoStorage.readMemoContent(
                    this,
                    memoFiles[memoFiles.length - 1].replace("WeChatMonitor_", "").replace(".txt", "")
            );
            
            if (content != null) {
                showMemoDialog(content);
            }
        });

        // 跳转无障碍设置
        findViewById(R.id.btn_go_settings).setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            startActivity(intent);
        });

        // 网页开关控制URL输入框
        switchWeb.setOnCheckedChangeListener((btn, checked) -> {
            etWebUrl.setEnabled(checked);
            etWebUrl.setAlpha(checked ? 1f : 0.5f);
        });
    }

    /**
     * 加载已保存的配置
     */
    private void loadConfig() {
        SharedPreferences sp = getSharedPreferences("wechat_monitor", MODE_PRIVATE);

        // 正向关键词
        etKeywords.setText(sp.getString("keywords",
                "订单,发货,收货,付款,报价,咨询,地址,采购,询价"));

        // 负面关键词
        etNegativeKeywords.setText(sp.getString("negative_keywords",
                "广告,推广,刷单,诈骗,中奖,兼职,贷款,代理,拉群,加微信"));

        // 必须含手机号
        switchRequirePhone.setChecked(sp.getBoolean("require_phone", true));

        // 存储方式
        switchClipboard.setChecked(sp.getBoolean("use_clipboard", false));
        switchMemo.setChecked(sp.getBoolean("use_memo", true));
        switchWeb.setChecked(sp.getBoolean("send_to_web", false));

        // 网址
        etWebUrl.setText(sp.getString("web_url", ""));
        etWebUrl.setEnabled(switchWeb.isChecked());
        etWebUrl.setAlpha(switchWeb.isChecked() ? 1f : 0.5f);

        refreshMessageList();
        updateServiceStatus();
    }

    /**
     * 保存配置
     */
    private void saveConfig() {
        String keywords = etKeywords.getText().toString().trim();
        String negKeywords = etNegativeKeywords.getText().toString().trim();

        if (keywords.isEmpty()) {
            Toast.makeText(this, "请输入至少一个监控关键词", Toast.LENGTH_SHORT).show();
            return;
        }

        SharedPreferences sp = getSharedPreferences("wechat_monitor", MODE_PRIVATE);
        sp.edit()
                .putString("keywords", keywords)
                .putString("negative_keywords", negKeywords.isEmpty() ? "" : negKeywords)
                .putBoolean("require_phone", switchRequirePhone.isChecked())
                .putBoolean("use_clipboard", switchClipboard.isChecked())
                .putBoolean("use_memo", switchMemo.isChecked())
                .putBoolean("send_to_web", switchWeb.isChecked())
                .putString("web_url", etWebUrl.getText().toString().trim())
                .apply();

        Toast.makeText(this, "✅ 配置已保存，正在生效...", Toast.LENGTH_SHORT).show();
    }

    /**
     * 刷新消息列表
     */
    private void refreshMessageList() {
        List<CapturedMessage> messages = MessageStorage.getAllMessages(this);
        // 倒序显示
        Collections.reverse(messages);
        messageAdapter.setData(messages);
        int count = messages.size();
        tvMessageCount.setText("已捕获有效信息 (" + count + " 条)");
    }

    /**
     * 更新服务状态
     */
    private void updateServiceStatus() {
        boolean enabled = isServiceEnabled();
        if (enabled) {
            tvStatus.setText("● 服务运行中 — 正在监控微信");
            tvStatus.setTextColor(0xFF07C160);  // 微信绿
        } else {
            tvStatus.setText("○ 服务未开启 — 请点击下方按钮去设置");
            tvStatus.setTextColor(0xFFE64340);  // 微信红
        }
    }

    private boolean isServiceEnabled() {
        try {
            AccessibilityServiceInfo[] services =
                    ((android.view.accessibility.AccessibilityManager)
                            getSystemService(Context.ACCESSIBILITY_SERVICE))
                            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC);

            String myService = getPackageName() + "/" + WeChatMonitorService.class.getName();
            for (AccessibilityServiceInfo info : services) {
                if (info.getId().equals(myService)) return true;
            }
        } catch (Exception e) { /* ignore */ }
        return false;
    }

    /**
     * 显示备忘录内容的简单弹窗
     */
    private void showMemoDialog(String content) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("备忘录内容")
                .setMessage(content.length() > 3000 
                        ? content.substring(0, 3000) + "\n...(内容过长，仅显示前3000字)"
                        : content)
                .setPositiveButton("确定", null)
                .show();
    }

    /**
     * 广播接收器
     */
    private void registerReceivers() {
        statusReceiver = new ServiceStatusReceiver();
        IntentFilter filter = new IntentFilter();
        filter.addAction("com.monitor.wechat.SERVICE_CONNECTED");
        filter.addAction("com.monitor.wechat.MESSAGE_UPDATED");
        registerReceiver(statusReceiver, filter);
    }

    private class ServiceStatusReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if ("com.monitor.wechat.SERVICE_CONNECTED".equals(action)) {
                updateServiceStatus();
            } else if ("com.monitor.wechat.MESSAGE_UPDATED".equals(action)) {
                refreshMessageList();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateServiceStatus();
        refreshMessageList();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (statusReceiver != null) unregisterReceiver(statusReceiver);
    }
}
