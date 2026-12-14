package com.moyun.ink;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 编辑一个模型提供商：名称/地址/密钥，可拉取模型列表（GET /models），
 * 点选当前使用的模型。新建保存后自动设为当前使用。
 */
public final class ProviderEditActivity extends Activity {

    private static final int BG = 0xFF0F1013;
    private static final int CARD = 0xFF1A1B1E;
    private static final int FIELD = 0xFF23252A;
    private static final int TITLE = 0xFFF2F4F7;
    private static final int LABEL = 0xFF9AA0A8;
    private static final int TEXT = 0xFFE6E9EE;
    private static final int ACCENT = 0xFF6FA8FF;

    private EditText name;
    private EditText base;
    private EditText key;
    private EditText addModel;
    private LinearLayout modelsBox;

    private Providers.Item item;
    private boolean isNew;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        if (w != null) {
            w.setStatusBarColor(BG);
            w.setNavigationBarColor(BG);
        }

        String id = getIntent() == null ? null : getIntent().getStringExtra("id");
        if (id != null) {
            item = Providers.find(Providers.load(this), id);
        }
        isNew = item == null;
        if (item == null) {
            item = new Providers.Item();
            item.id = Providers.newId();
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(26), dp(18), dp(28));
        sc.addView(col);

        TextView back = new TextView(this);
        back.setText("‹  提供商");
        back.setTextColor(LABEL);
        back.setTextSize(15f);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        col.addView(back);

        TextView title = new TextView(this);
        title.setText(isNew ? "添加提供商" : "编辑提供商");
        title.setTextColor(TITLE);
        title.setTextSize(26f);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(0, dp(14), 0, dp(4));
        col.addView(title);

        // 基本信息
        LinearLayout card1 = card();
        card1.addView(section("基本信息"));
        name = field(card1, "名称", "例如 阿里百炼 / 本地 Ollama");
        base = field(card1, "接口地址", "https://.../v1");
        key = field(card1, "密钥", "可留空（本地服务）", true);
        col.addView(card1, cardLp());

        // 模型列表
        LinearLayout card2 = card();
        card2.addView(section("模型"));
        LinearLayout fetch = actionRow(card2, "自动拉取模型列表", "GET 接口地址 /models");
        fetch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchModels();
            }
        });
        modelsBox = new LinearLayout(this);
        modelsBox.setOrientation(LinearLayout.VERTICAL);
        card2.addView(modelsBox);
        TextView cap = caption("添加模型");
        card2.addView(cap);
        addModel = input("输入模型 id，如 gpt-4o-mini", false, false);
        addModel.setOnEditorActionListener(new android.widget.TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(android.widget.TextView tv, int i, android.view.KeyEvent e) {
                commitAddModel();
                return true;
            }
        });
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        addRow.addView(addModel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView plus = new TextView(this);
        plus.setText("添加");
        plus.setTextColor(ACCENT);
        plus.setTextSize(14f);
        plus.setPadding(dp(14), dp(8), dp(6), dp(8));
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                commitAddModel();
            }
        });
        addRow.addView(plus);
        card2.addView(addRow, fieldLp());
        col.addView(card2, cardLp());

        // 保存
        TextView save = new TextView(this);
        save.setText(isNew ? "保存并启用" : "保存");
        save.setTextColor(Color.WHITE);
        save.setTextSize(16f);
        save.setTypeface(null, Typeface.BOLD);
        save.setGravity(Gravity.CENTER);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0xFF2C5FA8);
        sb.setCornerRadius(dp(20));
        save.setBackground(sb);
        LinearLayout.LayoutParams savelp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        savelp.topMargin = dp(14);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                persist();
            }
        });
        col.addView(save, savelp);

        if (!isNew) {
            TextView use = new TextView(this);
            final boolean[] cur = {Providers.selected(this).equals(item.id)};
            use.setText(cur[0] ? "✓ 当前使用中" : "设为当前使用");
            use.setTextColor(cur[0] ? ACCENT : LABEL);
            use.setTextSize(14f);
            use.setGravity(Gravity.CENTER);
            use.setPadding(0, dp(14), 0, 0);
            use.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cur[0] = true;
                    Providers.save(ProviderEditActivity.this, Providers.load(ProviderEditActivity.this), item.id);
                    Config.writeShared(ProviderEditActivity.this);
                    use.setText("✓ 当前使用中");
                    use.setTextColor(ACCENT);
                    Tip.show(ProviderEditActivity.this, "已设为当前使用");
                }
            });
            col.addView(use);
        }

        TextView note = new TextView(this);
        note.setText("提示：点击模型行设为当前使用，点 ✕ 移除该模型。");
        note.setTextColor(LABEL);
        note.setTextSize(12f);
        note.setPadding(0, dp(12), 0, 0);
        col.addView(note);

        setContentView(root);
        fill();
        renderModels();
    }

    // ------------------------------------------------------------ 数据

    private void fill() {
        name.setText(item.name);
        base.setText(item.base);
        key.setText(item.key);
    }

    private void renderModels() {
        modelsBox.removeAllViews();
        List<String> ms = item.models;
        if (ms == null || ms.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有模型：可自动拉取，或手动添加。");
            empty.setTextColor(0xFF6B7178);
            empty.setTextSize(12f);
            empty.setPadding(dp(2), dp(8), dp(2), dp(10));
            modelsBox.addView(empty);
            return;
        }
        for (int i = 0; i < ms.size(); i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable g = new GradientDrawable();
            g.setColor(FIELD);
            g.setCornerRadius(dp(12));
            row.setBackground(g);
            row.setPadding(dp(12), dp(8), dp(8), dp(8));

            TextView m = new TextView(this);
            boolean curSel = i == item.cur;
            m.setText((curSel ? "● " : "○ ") + ms.get(i));
            m.setTextColor(curSel ? ACCENT : TEXT);
            m.setTextSize(13f);
            m.setTypeface(curSel ? null : Typeface.MONOSPACE, curSel ? Typeface.BOLD : Typeface.NORMAL);
            m.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    item.cur = idx;
                    renderModels();
                }
            });
            row.addView(m, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView del = new TextView(this);
            del.setText("✕");
            del.setTextColor(0xFF6B7178);
            del.setTextSize(13f);
            del.setPadding(dp(10), dp(6), dp(6), dp(6));
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    item.models.remove(idx);
                    if (item.cur >= item.models.size()) {
                        item.cur = Math.max(0, item.models.size() - 1);
                    }
                    renderModels();
                }
            });
            row.addView(del);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            modelsBox.addView(row, rlp);
        }
    }

    private void commitAddModel() {
        if (addModel == null) {
            return;
        }
        String m = addModel.getText() == null ? "" : addModel.getText().toString().trim();
        if (m.isEmpty()) {
            return;
        }
        if (item.models == null) {
            item.models = new ArrayList<String>();
        }
        if (!item.models.contains(m)) {
            item.models.add(m);
            if (item.models.size() == 1) {
                item.cur = 0;
            }
        }
        addModel.setText("");
        renderModels();
    }

    private void persist() {
        String b = base.getText() == null ? "" : base.getText().toString().trim();
        if (b.isEmpty()) {
            Tip.show(this, "接口地址不能为空");
            return;
        }
        item.name = name.getText() == null ? "" : name.getText().toString().trim();
        item.base = b;
        item.key = key.getText() == null ? "" : key.getText().toString().trim();

        List<Providers.Item> items = Providers.load(this);
        String sel = Providers.selected(this);
        if (isNew) {
            items.add(item);
            sel = item.id; // 新建即启用
        } else {
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).id.equals(item.id)) {
                    items.set(i, item);
                    break;
                }
            }
            if (item.cur >= 0 && item.models.size() > 0
                    && item.cur >= item.models.size()) {
                item.cur = 0;
            }
        }
        if (item.cur < 0 || (item.models.size() > 0 && item.cur >= item.models.size())) {
            item.cur = 0;
        }
        Providers.save(this, items, sel);
        Config.invalidate();
        Config.writeShared(this);
        Tip.show(this, "已保存");
        finish();
    }

    // ------------------------------------------------------------ 拉取模型

    private void fetchModels() {
        final String b = trimSlash(base.getText() == null ? "" : base.getText().toString());
        if (b.isEmpty()) {
            Tip.show(this, "请先填接口地址");
            return;
        }
        final String k = key.getText() == null ? "" : key.getText().toString().trim();
        Tip.show(this, "正在拉取模型列表…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                Throwable err = null;
                String[] ids = null;
                try {
                    ids = fetchIds(b + "/models", k);
                } catch (Throwable t) {
                    err = t;
                }
                final String[] fIds = ids;
                final Throwable fErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (fIds == null) {
                            Tip.show(ProviderEditActivity.this,
                                    "拉取失败" + (fErr == null ? "" : "：" + fErr.getMessage())
                                            + "，可手动添加");
                            return;
                        }
                        if (fIds.length == 0) {
                            Tip.show(ProviderEditActivity.this, "接口没有返回模型，可手动添加");
                            return;
                        }
                        List<String> ms = new ArrayList<String>();
                        for (int i = 0; i < fIds.length; i++) {
                            ms.add(fIds[i]);
                        }
                        item.models = ms;
                        item.cur = Math.min(item.cur, Math.max(0, ms.size() - 1));
                        renderModels();
                        Tip.show(ProviderEditActivity.this, "已拉取 " + ms.size() + " 个模型");
                    }
                });
            }
        }, "moyun-models").start();
    }

    private static String[] fetchIds(String url, String k) throws Throwable {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            if (!k.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + k);
            }
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String text = read(is);
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code);
            }
            JSONObject root = new JSONObject(text);
            JSONArray data = root.optJSONArray("data");
            List<String> out = new ArrayList<String>();
            if (data != null) {
                for (int i = 0; i < data.length(); i++) {
                    JSONObject o = data.optJSONObject(i);
                    String idv = o == null ? "" : o.optString("id", "");
                    if (!idv.isEmpty() && !out.contains(idv)) {
                        out.add(idv);
                    }
                }
            }
            if (out.isEmpty()) {
                JSONArray ids = root.optJSONArray("models");
                if (ids != null) {
                    for (int i = 0; i < ids.length(); i++) {
                        String idv = ids.optString(i, "");
                        if (!idv.isEmpty()) {
                            out.add(idv);
                        }
                    }
                }
            }
            return out.toArray(new String[0]);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String read(InputStream is) {
        if (is == null) {
            return "";
        }
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = is.read(buf)) > 0) {
                bos.write(buf, 0, r);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        } finally {
            try {
                is.close();
            } catch (Throwable ignore) {
            }
        }
    }

    private static String trimSlash(String s) {
        s = s == null ? "" : s.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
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

    private EditText field(LinearLayout parent, String label, String hint) {
        parent.addView(caption(label));
        EditText e = input(hint, false, false);
        parent.addView(e, fieldLp());
        return e;
    }

    private EditText field(LinearLayout parent, String label, String hint, boolean secret) {
        parent.addView(caption(label));
        EditText e = input(hint, secret, false);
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

    private LinearLayout actionRow(LinearLayout parent, String title, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(FIELD);
        g.setCornerRadius(dp(12));
        row.setBackground(g);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT);
        t.setTextSize(14f);
        row.addView(t);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(LABEL);
        d.setTextSize(11f);
        d.setPadding(0, dp(2), 0, 0);
        row.addView(d);
        parent.addView(row, fieldLp());
        return row;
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
        if (secret) {
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        } else {
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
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

    private int dp(float v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }
}
