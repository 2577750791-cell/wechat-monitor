package com.monitor.wechat;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 微信智能监控无障碍服务
 *
 * 覆盖场景：
 * 1. 个人聊天消息
 * 2. 群聊消息
 * 3. 朋友圈动态
 */
public class WeChatMonitorService extends AccessibilityService {

    private static final String TAG = "WeChatMonitor";

    // 上一次文本内容（防重复）
    private String lastTextContent = "";
    
    // 上一次处理时间戳
    private long lastProcessTime = 0;
    
    private static final long MIN_PROCESS_INTERVAL = 2500;

    // 微信关键页面Activity名
    private static final String WECHAT_CHAT_UI = "com.tencent.mm.ui.LauncherUI";           // 聊天窗口
    private static final String WECHAT_MOMENTS = "com.tencent.mm.plugin.sns.ui.SnsTimeLineUI"; // 朋友圈
    private static final String WECHAT_MOMENTS_DETAIL = "com.tencent.mm.plugin.sns.ui.SnsDetailUI"; // 朋友圈详情
    private static final String WECHAT_MOMENTS_UPLOAD = "com.tencent.mm.plugin.sns.ui.SnsUploadUI"; // 发朋友圈页面（忽略）

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        Log.i(TAG, "✅ 微信智能监控服务已启动");
        
        AccessibilityServiceInfo info = getServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                | AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED;
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.notificationTimeout = 500;  // 稍微提高响应频率
        info.packageNames = new String[]{"com.tencent.mm"};
        info.canRetrieveWindowContent = true;
        setServiceInfo(info);
        
        Intent intent = new Intent("com.monitor.wechat.SERVICE_CONNECTED");
        sendBroadcast(intent);

        Log.i(TAG, "📋 监控范围: 聊天消息 + 群聊 + 朋友圈");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        try {
            long now = System.currentTimeMillis();
            
            if (now - lastProcessTime < MIN_PROCESS_INTERVAL) return;
            
            int eventType = event.getEventType();

            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                    eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {

                processWeChatScreen(event);
                lastProcessTime = now;
            }

        } catch (Exception e) {
            Log.e(TAG, "处理事件出错: " + e.getMessage());
        }
    }

    /**
     * 处理微信屏幕 —— 判断当前是聊天还是朋友圈，分别处理
     */
    private void processWeChatScreen(AccessibilityEvent event) {
        AccessibilityNodeInfo rootNode = getRootInActiveWindow();
        if (rootNode == null) return;

        try {
            CharSequence className = event.getClassName();
            String currentActivity = "";
            if (className != null) {
                currentActivity = className.toString();
            }

            // 收集所有文字
            List<String> allTextList = new ArrayList<>();
            collectAllText(rootNode, allTextList);

            if (allTextList.isEmpty()) return;

            StringBuilder sb = new StringBuilder();
            for (String text : allTextList) sb.append(text).append("\n");
            String currentContent = sb.toString();

            if (currentContent.equals(lastTextContent)) return;
            lastTextContent = currentContent;

            // 读取配置
            SharedPreferences sp = getSharedPreferences("wechat_monitor", MODE_PRIVATE);
            
            // ===== 过滤处理 =====
            List<CapturedMessage> filtered = MessageFilter.filter(
                    this,
                    allTextList,
                    currentActivity,
                    sp
            );

            if (!filtered.isEmpty()) {
                // 存储处理
                saveAndNotify(filtered, sp);

                Log.i(TAG, "🎯 本次捕获 " + filtered.size() + " 条有效信息");
                
                Intent updateIntent = new Intent("com.monitor.wechat.MESSAGE_UPDATED");
                sendBroadcast(updateIntent);
            }

        } finally {
            rootNode.recycle();
        }
    }

    /**
     * 存储并通知
     */
    private void saveAndNotify(List<CapturedMessage> messages, SharedPreferences sp) {
        boolean saveLocal = sp.getBoolean("save_local", true);
        boolean useClipboard = sp.getBoolean("use_clipboard", false);
        boolean useMemo = sp.getBoolean("use_memo", true);
        boolean sendToWeb = sp.getBoolean("send_to_web", false);
        String webUrl = sp.getString("web_url", "");

        if (saveLocal) {
            MessageStorage.saveMessages(this, messages);
        }

        // 剪贴板：只复制最新一条
        if (useClipboard && !messages.isEmpty()) {
            CapturedMessage latest = messages.get(messages.size() - 1);
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("微信监控", latest.toString());
            clipboard.setPrimaryClip(clip);
            Log.i(TAG, "📋 已复制到剪贴板: " + latest.content);
        }

        // 备忘录：保存所有
        if (useMemo && !messages.isEmpty()) {
            MemoStorage.saveToMemo(this, messages);
        }

        // 推送到网页
        if (sendToWeb && !webUrl.isEmpty()) {
            WebSender.sendMessages(webUrl, messages);
        }
    }

    /**
     * 递归收集节点树中的所有文字
     */
    private void collectAllText(AccessibilityNodeInfo node, List<String> textList) {
        if (node == null) return;

        // 文本内容
        CharSequence text = node.getText();
        if (text != null) {
            String textStr = text.toString().trim();
            if (textStr.length() >= 2 && !isIgnorable(textStr)) {
                textList.add(textStr);
            }
        }

        // contentDescription（图片/按钮描述）
        CharSequence desc = node.getContentDescription();
        if (desc != null) {
            String descStr = desc.toString().trim();
            if (descStr.length() >= 2 && !textList.contains(descStr)) {
                textList.add(descStr);
            }
        }

        // 递归子节点
        for (int i = 0; i < node.getChildCount(); i++) {
            collectAllText(node.getChild(i), textList);
        }
    }

    /**
     * 忽略的无意义文字
     */
    private boolean isIgnorable(String text) {
        String[] ignores = {
            "返回", "发送", "语音", "表情", "+", "更多",
            "微信", "通讯录", "发现", "我",
            "搜索", "朋友圈", "拍照分享",
            "相册", "小视频", "看一看",
            "更多功能", "红包", "转账",
            "语音通话", "视频通话",
            "发表情", "发送文件", "位置"
        };
        for (String ignore : ignores) {
            if (ignore.equals(text)) return true;
        }
        
        // 纯数字且太短的也忽略
        if (text.matches("\\d{1,2}") || text.matches("\\d:\\d\\d")) return true;
        
        // 纯符号
        if (text.matches("[+\\-×÷=]+") || text.matches("[：:；;，。！？、]+")) return true;

        return false;
    }

    @Override
    public void onInterrupt() {
        Log.i(TAG, "⚠️ 服务被中断");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "🔴 服务已销毁");
        lastTextContent = "";
    }
}
