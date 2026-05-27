package com.monitor.wechat;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 网页推送管理器
 * 
 * 功能：
 * 1. 通过HTTP POST将捕获的消息推送到指定网页/接口
 * 2. 支持重试机制
 */
public class WebSender {

    private static final String TAG = "WebSender";
    
    private static final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build();

    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * 发送消息到网页（异步执行，不阻塞主线程）
     */
    public static void sendMessages(final String webUrl, final List<CapturedMessage> messages) {
        if (webUrl == null || webUrl.isEmpty() || messages.isEmpty()) return;
        
        new Thread(() -> {
            try {
                // 构建JSON数据
                JSONArray jsonArray = new JSONArray();
                for (CapturedMessage msg : messages) {
                    JSONObject json = new JSONObject();
                    json.put("keyword", msg.keyword);
                    json.put("content", msg.content);
                    json.put("timestamp", msg.timestamp);
                    jsonArray.put(json);
                }
                
                RequestBody body = RequestBody.create(jsonArray.toString(), JSON_TYPE);
                
                Request request = new Request.Builder()
                        .url(webUrl)
                        .post(body)
                        .addHeader("User-Agent", "WeChatMonitor/1.0")
                        .addHeader("X-Source", "android-monitor")
                        .build();
                
                Log.d(TAG, "📤 正在发送到: " + webUrl);
                
                Response response = client.newCall(request).execute();
                
                if (response.isSuccessful()) {
                    Log.i(TAG, "✅ 成功发送 " + messages.size() + " 条消息到网页");
                } else {
                    Log.w(TAG, "⚠️ 发送失败: HTTP " + response.code());
                }
                
                response.close();
                
            } catch (IOException e) {
                Log.e(TAG, "❌ 发送异常: " + e.getMessage());
                Log.d(TAG, "提示：请确认网址正确且服务器可访问");
            } catch (Exception e) {
                Log.e(TAG, "❌ 构建请求失败: " + e.getMessage());
            }
        }).start();
    }

    /**
     * 测试网络连通性
     */
    public static void testConnection(final String webUrl, final ConnectionCallback callback) {
        new Thread(() -> {
            try {
                Request request = new Request.Builder()
                        .url(webUrl)
                        .get()
                        .build();
                
                Response response = client.newCall(request).execute();
                boolean success = response.isSuccessful();
                response.close();
                
                mainHandler.post(() -> callback.onResult(success, success ? "连接成功" : "HTTP错误"));
                
            } catch (IOException e) {
                mainHandler.post(() -> callback.onResult(false, "无法连接: " + e.getMessage()));
            }
        }).start();
    }

    public interface ConnectionCallback {
        void onResult(boolean success, String message);
    }
}
