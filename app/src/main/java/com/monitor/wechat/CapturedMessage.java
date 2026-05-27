package com.monitor.wechat;

/**
 * 捕获的消息数据模型
 */
public class CapturedMessage {

    /** 匹配到的正向关键词 */
    public String keyword;

    /** 消息完整内容 */
    public String content;

    /** 提取出的手机号 */
    public String phone;

    /** 抓取时间 */
    public String timestamp;

    /** 来源：聊天/群聊/朋友圈 */
    public String sourceType = "聊天/群聊";

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("[").append(sourceType).append("]");
        sb.append("[").append(keyword).append("] ");
        if (phone != null && !phone.isEmpty()) {
            sb.append("📱").append(phone).append(" ");
        }
        sb.append(content);
        return sb.toString();
    }

    /**
     * 用于去重的唯一标识
     */
    public String getUniqueId() {
        return keyword + "|" + phone + "|" + content;
    }
}
