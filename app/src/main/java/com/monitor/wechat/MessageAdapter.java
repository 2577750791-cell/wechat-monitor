package com.monitor.wechat;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * 消息列表适配器 - 显示捕获的有效信息
 */
public class MessageAdapter extends RecyclerView.Adapter<MessageAdapter.ViewHolder> {

    private List<CapturedMessage> data = new ArrayList<>();

    public void setData(List<CapturedMessage> newData) {
        data.clear();
        if (newData != null) {
            data.addAll(newData);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(android.R.layout.simple_list_item_2, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CapturedMessage msg = data.get(position);

        // 第一行：关键词 + 来源 + 时间
        StringBuilder line1 = new StringBuilder();
        
        // 来源标签颜色
        String sourceTag = "";
        int sourceColor;
        switch (msg.sourceType) {
            case "朋友圈":
                sourceTag = "🌈";
                sourceColor = Color.parseColor("#FF6B35");  // 橙色
                break;
            case "聊天/群聊":
                sourceTag = "💬";
                sourceColor = Color.parseColor("#07C160");  // 绿色
                break;
            default:
                sourceTag = "📱";
                sourceColor = Color.parseColor("#576B95");  // 蓝色
        }

        line1.append(sourceTag).append(" ");
        line1.append("[").append(msg.keyword).append("] ");
        line1.append(msg.timestamp);

        holder.text1.setText(line1.toString());
        holder.text1.setTextColor(Color.parseColor("#888888"));
        holder.text1.setTextSize(12f);

        // 第二行：手机号 + 消息内容
        StringBuilder line2 = new StringBuilder();
        if (msg.phone != null && !msg.phone.isEmpty()) {
            line2.append("📞").append(msg.phone).append("  |  ");
        }
        line2.append(msg.content);

        holder.text2.setText(line2.toString());
        holder.text2.setTextColor(Color.parseColor("#333333"));
        holder.text2.setTextSize(14f);
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView text1, text2;

        ViewHolder(View itemView) {
            super(itemView);
            text1 = itemView.findViewById(android.R.id.text1);
            text2 = itemView.findViewById(android.R.id.text2);
            
            // 增加卡片内边距让信息更清晰
            int px8 = dpToPx(itemView.getContext(), 8);
            text1.setPadding(0, px8, 0, 0);
        }

        private static int dpToPx(Context context, int dp) {
            float density = context.getResources().getDisplayMetrics().density;
            return Math.round(dp * density);
        }
    }
}
