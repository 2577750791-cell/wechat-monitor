package com.monitor.wechat;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Toast;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 备忘录存储管理器
 *
 * 将捕获的消息写入手机系统存储，可以通过：
 * - 文件管理App查看
 * - 微信/QQ发送给自己
 * - 电脑连接后导出
 */
public class MemoStorage {

    private static final String TAG = "MemoStorage";
    
    // 存储文件名
    private static final String FILE_NAME_PREFIX = "WeChatMonitor_";
    private static final String FILE_EXTENSION = ".txt";

    /**
     * 将消息追加保存到备忘文件中
     *
     * 按日期分文件，每天一个文件
     * 文件位置：Android/data/com.monitor.wechat/files/
     * 或 Download/WeChatMonitor/ 目录下
     */
    public static void saveToMemo(Context context, List<CapturedMessage> messages) {
        if (messages == null || messages.isEmpty()) return;

        try {
            // 获取今天的日期作为文件名
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
            String today = sdf.format(new Date());
            
            String fileName = FILE_NAME_PREFIX + today + FILE_EXTENSION;

            StringBuilder sb = new StringBuilder();

            // 如果文件已存在则追加模式（读取现有内容）
            String existingContent = readExistingFile(context, fileName);
            if (existingContent != null) {
                sb.append(existingContent);
            } else {
                sb.append("=" .repeat(50)).append("\n");
                sb.append("  微信智能监控 - 捕获记录\n");
                sb.append("  ").append(today).append("\n");
                sb.append("=".repeat(50)).append("\n\n");
            }

            // 追加新消息
            for (CapturedMessage msg : messages) {
                sb.append("----------------------------------------\n");
                sb.append("⏰ ").append(msg.timestamp).append("\n");
                sb.append("📍 ").append(msg.sourceType).append("\n");
                sb.append("🏷️ ").append(msg.keyword).append("\n");
                if (msg.phone != null && !msg.phone.isEmpty()) {
                    sb.append("📱 ").append(msg.phone).append("\n");
                }
                sb.append("📝 ").append(msg.content).append("\n");
                sb.append("\n");
            }

            // 保存到内部存储（App私有目录）
            writeToFile(context, fileName, sb.toString());

            Log.i(TAG, "💾 已保存 " + messages.size() + " 条到备忘文件: " + fileName);

        } catch (Exception e) {
            Log.e(TAG, "保存失败: " + e.getMessage());
        }
    }

    /**
     * 读取已存在的文件内容
     */
    private static String readExistingFile(Context context, String fileName) {
        try {
            java.io.InputStream is = context.openFileInput(fileName);
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            return new String(buffer, "UTF-8");
        } catch (Exception e) {
            return null;  // 文件不存在，返回null表示新文件
        }
    }

    /**
     * 写入文件
     */
    private static void writeToFile(Context context, String fileName, String content) {
        try {
            java.io.FileOutputStream fos = context.openFileOutput(fileName, Context.MODE_PRIVATE);
            fos.write(content.getBytes("UTF-8"));
            fos.flush();
            fos.close();
        } catch (Exception e) {
            Log.e(TAG, "写入失败: " + e.getMessage());
        }
    }

    /**
     * 获取所有备忘文件的列表信息
     */
    public static String[] getMemoFiles(Context context) {
        String[] files = context.fileList();
        java.util.List<String> memoFiles = new java.util.ArrayList<>();
        
        for (String file : files) {
            if (file.startsWith(FILE_NAME_PREFIX)) {
                memoFiles.add(file);
            }
        }
        
        return memoFiles.toArray(new String[0]);
    }

    /**
     * 读取指定日期的备忘录内容
     */
    public static String readMemoContent(Context context, String dateStr) {
        String fileName = FILE_NAME_PREFIX + dateStr + FILE_EXTENSION;
        return readExistingFile(context, fileName);
    }

    /**
     * 清空所有备忘文件
     */
    public static void clearAllMemos(Context context) {
        String[] files = getMemoFiles(context);
        for (String file : files) {
            context.deleteFile(file);
        }
        Log.i(TAG, "🗑️ 已清空所有备忘文件 (" + files.length + "个)");
    }
}
