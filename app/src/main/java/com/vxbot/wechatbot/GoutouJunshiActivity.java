package com.vxbot.wechatbot;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

/** Read-only review of actual strategist results. */
public final class GoutouJunshiActivity extends Activity {
    private LinearLayout body;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFF6F8FB);
        root.setPadding(dp(16), dp(16), dp(16), 0);
        root.addView(text("狗头军师分析", 22, 0xFF182033, true));
        root.addView(text("自动复用聊天配置与会话上下文", 13, 0xFF5E6B82, false));
        TextView refresh = text("刷新分析", 14, 0xFF1677FF, true);
        refresh.setPadding(0, dp(12), 0, dp(12));
        refresh.setOnClickListener(view -> render());
        root.addView(refresh);
        ScrollView scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        body.removeAllViews();
        List<JSONObject> analyses = GoutouJunshiStore.recentAnalyses(this);
        if (analyses.isEmpty()) {
            body.addView(text("还没有分析记录。启用军师后，聊天消息会自动进入分析流程。", 14, 0xFF5E6B82, false));
            return;
        }
        for (JSONObject analysis : analyses) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(12), dp(16), dp(12));
            GradientDrawable background = new GradientDrawable();
            background.setColor(Color.WHITE);
            background.setCornerRadius(dp(12));
            card.setBackground(background);
            card.addView(text(analysis.optString("session") + " · " + analysis.optString("sender"),
                    16, 0xFF182033, true));
            if (analysis.optLong("createdAt") > 0) card.addView(text(
                    DateFormat.getDateTimeInstance().format(new Date(analysis.optLong("createdAt"))),
                    12, 0xFF5E6B82, false));
            TextView report = text(GoutouJunshiStore.report(analysis), 14, 0xFF182033, false);
            report.setPadding(0, dp(8), 0, 0);
            report.setTextIsSelectable(true);
            card.addView(report);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.setMargins(0, 0, 0, dp(12));
            body.addView(card, params);
        }
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
