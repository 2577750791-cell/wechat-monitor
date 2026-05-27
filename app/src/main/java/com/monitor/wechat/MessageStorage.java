package com.monitor.wechat;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 本地消息存储（用于App内展示和去重判断）
 */
public class MessageStorage {

    private static final String TAG = "MessageStorage";
    private static final String PREF_NAME = "captured_messages";
    private static final String KEY_MESSAGES = "message_list";
    
    private static Set<String> recentHashes = new HashSet<>();

    public static void saveMessages(Context context, List<CapturedMessage> messages) {
        if (messages == null || messages.isEmpty()) return;

        try {
            SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);

            List<CapturedMessage> existing = getAllMessages(context);
            existing.addAll(messages);

            // 最多保留1000条
            if (existing.size() > 1000) {
                existing = existing.subList(existing.size() - 1000, existing.size());
            }

            Gson gson = new Gson();
            String json = gson.toJson(existing);
            sp.edit().putString(KEY_MESSAGES, json).apply();

            for (CapturedMessage msg : messages) {
                recentHashes.add(md5(msg.getUniqueId()));
            }

            Log.i(TAG, "💾 本地已存 " + messages.size() + " 条，总计 " + existing.size() + " 条");

        } catch (Exception e) {
            Log.e(TAG, "保存失败: " + e.getMessage());
        }
    }

    public static List<CapturedMessage> getAllMessages(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String json = sp.getString(KEY_MESSAGES, "[]");

        Gson gson = new Gson();
        Type type = new TypeToken<List<CapturedMessage>>() {}.getType();

        List<CapturedMessage> list = gson.fromJson(json, type);
        return list != null ? list : new ArrayList<>();
    }

    public static void clearAll(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit().remove(KEY_MESSAGES).apply();
        recentHashes.clear();
        Log.i(TAG, "🗑️ 已清空本地记录");
    }

    public static boolean isDuplicate(Context context, CapturedMessage msg) {
        String hash = md5(msg.getUniqueId());

        if (recentHashes.contains(hash)) return true;

        List<CapturedMessage> all = getAllMessages(context);
        for (CapturedMessage m : all) {
            if (m.getUniqueId().equals(msg.getUniqueId())) {
                recentHashes.add(hash);
                return true;
            }
        }

        return false;
    }

    private static String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] bytes = md.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return input.hashCode() + "";
        }
    }
}
