package com.moyun.ink;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 墨韵 配置界面。
 *
 * 视觉：深色底、磨砂卡片、连续曲率大圆角、蓝色强调。
 * 全部代码构建，不依赖 res 布局与 drawable，便于精简打包。
 */
public final class ConfigActivity extends Activity {

    private static final int BG = 0xFF0F1013;
    private static final int CARD = 0xFF1A1B1E;
    private static final int FIELD = 0xFF23252A;
    private static final int TITLE = 0xFFF2F4F7;
    private static final int LABEL = 0xFF9AA0A8;
    private static final int TEXT = 0xFFE6E9EE;
    private static final int ACCENT = 0xFF6FA8FF;

    private EditText temperature;
    private EditText styleHint;
    private EditText maxMessages;
    private EditText remoteUrl;
    private Switch autoSend;
    private Switch guard;
    private LinearLayout providerRow;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        if (w != null) {
            w.setStatusBarColor(BG);
            w.setNavigationBarColor(BG);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(26), dp(18), dp(28));
        sc.addView(col);

        // 头部
        TextView logo = new TextView(this);
        logo.setText("墨韵");
        logo.setTextColor(TITLE);
        logo.setTextSize(30f);
        logo.setTypeface(null, android.graphics.Typeface.BOLD);
        logo.setLetterSpacing(0.04f);
        col.addView(logo);

        TextView sub = new TextView(this);
        sub.setText("按你的说话习惯起草回复 · v" + BuildConfig.VERSION + " · by " + BuildConfig.AUTHOR);
        sub.setTextColor(LABEL);
        sub.setTextSize(13f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(7);
        slp.bottomMargin = dp(22);
        col.addView(sub, slp);

        // --- 模型提供商卡片 ---
        LinearLayout apiCard = card();
        apiCard.addView(section("模型提供商"));
        providerRow = summaryRow(apiCard, "接口与模型", "未配置，点击添加");
        providerRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(ConfigActivity.this, ProviderActivity.class));
            }
        });
        temperature = field(apiCard, "温度 0~2", "0.8", false);
        col.addView(apiCard, cardLp());

        // --- 远端配置卡片 ---
        LinearLayout remoteCard = card();
        remoteCard.addView(section("远端配置"));
        remoteUrl = multiline(remoteCard, "配置同步地址",
                "填一个 JSON 地址，模块启动时自动拉取接口/密钥/模型；留空则用下方手动配置", false);
        col.addView(remoteCard, cardLp());

        // --- 生成卡片 ---
        LinearLayout genCard = card();
        genCard.addView(section("生成"));
        styleHint = multiline(genCard, "风格补充说明",
                "可填：我习惯用短句、少用标点、会加哈哈", true);
        maxMessages = field(genCard, "参考消息条数", "12", false);
        autoSend = toggle(genCard, "选中后自动发送", "关闭时只填入输入框，由你确认发送");
        col.addView(genCard, cardLp());

        // --- 运行卡片 ---
        LinearLayout runCard = card();
        runCard.addView(section("运行"));
        guard = toggle(runCard, "环境防护层", "在 Java 层减少可探测特征；建议保持开启");
        col.addView(runCard, cardLp());

        // 保存
        TextView save = new TextView(this);
        save.setText("保存");
        save.setTextColor(Color.WHITE);
        save.setTextSize(16f);
        save.setTypeface(null, android.graphics.Typeface.BOLD);
        save.setGravity(Gravity.CENTER);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0xFF2C5FA8);
        sb.setCornerRadius(dp(20));
        save.setBackground(sb);
        LinearLayout.LayoutParams savelp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        savelp.topMargin = dp(20);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                persist();
            }
        });
        col.addView(save, savelp);

        TextView note = new TextView(this);
        note.setText("修改接口或模型后，重新进入会话即可生效。\n墨韵 · 作者 " + BuildConfig.AUTHOR);
        note.setTextColor(LABEL);
        note.setTextSize(12f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(14);
        nlp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(note, nlp);

        setContentView(root);
        load();
    }

    // ------------------------------------------------------------ widgets

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(24));
        g.setStroke(dp(1), 0x14FFFFFF);
        l.setBackground(g);
        return l;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        return lp;
    }

    private TextView section(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(ACCENT);
        v.setTextSize(12f);
        v.setLetterSpacing(0.08f);
        v.setPadding(0, dp(14), 0, dp(4));
        return v;
    }

    private EditText field(LinearLayout parent, String label, String hint, boolean secret) {
        parent.addView(caption(label));
        EditText e = input(hint, secret, false);
        parent.addView(e, fieldLp());
        return e;
    }

    private EditText multiline(LinearLayout parent, String label, String hint, boolean secret) {
        parent.addView(caption(label));
        EditText e = input(hint, secret, true);
        parent.addView(e, fieldLp());
        return e;
    }

    private TextView caption(String s) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextColor(LABEL);
        v.setTextSize(12f);
        v.setPadding(dp(2), dp(8), dp(2), dp(6));
        return v;
    }

    private EditText input(String hint, boolean secret, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF6B7178);
        e.setTextColor(TEXT);
        e.setTextSize(15f);
        e.setBackgroundColor(Color.TRANSPARENT);
        e.setPadding(dp(12), dp(11), dp(12), dp(11));
        e.setSingleLine(!multiline);
        if (multiline) {
            e.setMinLines(2);
            e.setGravity(Gravity.TOP | Gravity.START);
        }
        if (secret) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT);
        }
        GradientDrawable g = new GradientDrawable();
        g.setColor(FIELD);
        g.setCornerRadius(dp(14));
        e.setBackground(g);
        return e;
    }

    private LinearLayout.LayoutParams fieldLp() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private Switch toggle(LinearLayout parent, String title, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT);
        t.setTextSize(15f);
        texts.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(LABEL);
        d.setTextSize(11f);
        d.setPadding(0, dp(3), 0, 0);
        texts.addView(d);

        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    // ------------------------------------------------------------ data

    private void load() {
        Providers.migrateIfNeeded(this);
        String[] c = Config.defaults();
        SharedPreferences p = Config.prefs(this);
        temperature.setText(p.getString(Config.KEY_TEMPERATURE, c[3]));
        autoSend.setChecked(p.getBoolean(Config.KEY_AUTO_SEND, false));
        guard.setChecked(p.getBoolean(Config.KEY_GUARD, true));
        styleHint.setText(p.getString(Config.KEY_STYLE_HINT, c[7]));
        maxMessages.setText(p.getString(Config.KEY_MAX_MSG, c[9]));
        remoteUrl.setText(p.getString(Config.KEY_REMOTE_URL, ""));
        refreshProviderSummary();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (providerRow != null) {
            refreshProviderSummary();
        }
        Config.writeShared(this);
    }

    private void refreshProviderSummary() {
        if (providerRow == null) {
            return;
        }
        Providers.Item it = Providers.active(this);
        if (it == null) {
            setSummary(providerRow, "接口与模型", "未选择提供商，点击管理");
        } else {
            int mc = it.models == null ? 0 : it.models.size();
            setSummary(providerRow,
                    (it.name.isEmpty() ? "未命名" : it.name),
                    it.base + (mc > 0 ? " · " + it.model() : ""));
        }
    }

    /** 可点击的摘要行：主标题 + 副文本，返回容器。 */
    private LinearLayout summaryRow(LinearLayout parent, String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(FIELD);
        g.setCornerRadius(dp(14));
        row.setBackground(g);
        row.setClickable(true);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT);
        t.setTextSize(15f);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(t);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(LABEL);
        s.setTextSize(12f);
        s.setPadding(0, dp(3), 0, 0);
        row.addView(s);

        parent.addView(row, fieldLp());
        row.setTag(new TextView[]{t, s});
        return row;
    }

    private void setSummary(LinearLayout row, String title, String sub) {
        Object tag = row.getTag();
        if (tag instanceof TextView[]) {
            ((TextView[]) tag)[0].setText(title);
            ((TextView[]) tag)[1].setText(sub);
        }
    }

    private void persist() {
        SharedPreferences.Editor e = Config.prefs(this).edit();
        e.putString(Config.KEY_TEMPERATURE, text(temperature));
        e.putString(Config.KEY_STYLE_HINT, text(styleHint));
        e.putString(Config.KEY_MAX_MSG, text(maxMessages));
        e.putBoolean(Config.KEY_AUTO_SEND, autoSend.isChecked());
        e.putBoolean(Config.KEY_GUARD, guard.isChecked());
        e.putString(Config.KEY_REMOTE_URL, text(remoteUrl));
        e.apply();
        Config.invalidate();
        Config.writeShared(this);
        Tip.show(this, "已保存");
        finish();
    }

    private String text(EditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }

    private int dp(float v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }
}
