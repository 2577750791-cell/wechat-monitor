package com.monitor.wechat;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 消息过滤引擎
 *
 * 处理流程：
 * 1. 正向关键词匹配 → 必须命中至少一个
 * 2. 负面关键词过滤 → 命中任何一个就丢弃
 * 3. 手机号检测 → 必须包含有效手机号
 * 4. 去重 → 已记录过的消息不重复保存
 */
public class MessageFilter {

    private static final String TAG = "MessageFilter";

    // 中国手机号正则（Java 8 / Android 兼容）
    // 匹配 1开头，第二位3-9，后面9位数字
    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "(?:^|[^0-9])" +       // 前面是非数字或开头
            "(1[3-9]\\d{9})" +     // 捕获组：手机号
            "(?:[^0-9]|$)"         // 后面是非数字或结尾
    );

    /**
     * 对收集到的所有文本进行完整过滤
     *
     * @param context      上下文
     * @param textList     从屏幕采集的所有文字行
     * @param activityName 当前微信页面Activity名
     * @param sp           配置
     * @return 过滤后的有效消息列表
     */
    public static List<CapturedMessage> filter(
            Context context,
            List<String> textList,
            String activityName,
            SharedPreferences sp) {

        // ===== 读取配置 =====
        String keywordsStr = sp.getString("keywords", "订单,发货,收货,付款,报价,咨询,地址");
        String negativeKeywordsStr = sp.getString("negative_keywords", "广告,推广,刷单,诈骗,中奖,兼职,贷款,代理,拉群");
        boolean requirePhone = sp.getBoolean("require_phone", true);

        // 解析关键词
        String[] keywords = keywordsStr.split("[,，]");
        String[] negativeKeywords = negativeKeywordsStr.split("[,，]");

        // 判断来源类型
        String sourceType = detectSourceType(activityName);

        // ===== 逐条处理 =====
        List<CapturedMessage> result = new ArrayList<>();

        for (String rawText : textList) {
            if (rawText == null || rawText.trim().isEmpty()) continue;
            
            String text = rawText.trim();

            // 跳过太短的内容（手机号本身是11位，内容应该更长）
            if (text.length() < 5) continue;

            // === 第1步：正向关键词匹配 ===
            String matchedKeyword = null;
            for (String keyword : keywords) {
                keyword = keyword.trim();
                if (!keyword.isEmpty() && text.contains(keyword)) {
                    matchedKeyword = keyword;
                    break;  // 命中一个就够了
                }
            }

            if (matchedKeyword == null) {
                continue;  // 没命中任何关键词，跳过
            }

            // === 第2步：负面关键词过滤 ===
            boolean isNegative = false;
            for (String negWord : negativeKeywords) {
                negWord = negWord.trim();
                if (!negWord.isEmpty() && text.contains(negWord)) {
                    Log.d(TAG, "🚫 屏蔽(负面词「" + negWord + "」): " + text);
                    isNegative = true;
                    break;
                }
            }
            if (isNegative) continue;

            // === 第3步：手机号检测 ===
            if (requirePhone) {
                String phone = extractPhone(text);
                if (phone.isEmpty()) {
                    continue;  // 没有手机号，丢弃
                }
                
                // ✅ 通过全部过滤！构建消息对象
                CapturedMessage msg = new CapturedMessage();
                msg.keyword = matchedKeyword;
                msg.content = text;
                msg.phone = phone;
                msg.timestamp = getCurrentTimestamp();
                msg.sourceType = sourceType;

                // === 第4步：去重检查 ===
                if (!MessageStorage.isDuplicate(context, msg)) {
                    result.add(msg);
                    Log.i(TAG, "✅ [" + sourceType + "] 抓到: 「" + matchedKeyword + "」" 
                            + " | 📱 " + phone + " | " + text.substring(
                                    0, Math.min(50, text.length())) + "...");
                }
            } else {
                // 不要求手机号的情况
                CapturedMessage msg = new CapturedMessage();
                msg.keyword = matchedKeyword;
                msg.content = text;
                msg.phone = "";
                msg.timestamp = getCurrentTimestamp();
                msg.sourceType = sourceType;

                if (!MessageStorage.isDuplicate(context, msg)) {
                    result.add(msg);
                    Log.i(TAG, "✅ [" + sourceType + "] 抓到(无手机号要求): 「"
                            + matchedKeyword + "】" + text);
                }
            }
        }

        return result;
    }

    /**
     * 从文字中提取手机号
     */
    public static String extractPhone(String text) {
        if (text == null || text.isEmpty()) return "";

        Matcher matcher = PHONE_PATTERN.matcher(text);
        if (matcher.find()) {
            return matcher.group(1);  // 返回匹配到的11位号码
        }
        return "";
    }

    /**
     * 判断消息来源类型（聊天 / 群聊 / 朋友圈）
     */
    private static String detectSourceType(String activityName) {
        if (activityName == null) return "未知";

        if (activityName.contains("SnsTimeLine") || activityName.contains("SnsDetail")) {
            return "朋友圈";
        } else if (activityName.contains("LauncherUI") || activityName.contains("ChatUI")) {
            // 进一步判断是否是群聊需要看界面上的标题，这里简化为聊天
            return "聊天/群聊";
        } else {
            return "微信";
        }
    }

    /**
     * 当前时间戳
     */
    private static String getCurrentTimestamp() {
        java.text.SimpleDateFormat sdf =
                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
        return sdf.format(new java.util.Date());
    }
}
