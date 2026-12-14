package com.moyun.ink;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * 模型提供商列表：点击进入编辑，长按删除；当前使用的提供商带 ✓ 标记。
 * 视觉与配置页一致：深色底、磨砂卡片、大圆角、蓝色强调。
 */
public final class ProviderActivity extends Activity {

    private static final int BG = 0xFF0F1013;
    private static final int CARD = 0xFF1A1B1E;
    private static final int TITLE = 0xFFF2F4F7;
    private static final int LABEL = 0xFF9AA0A8;
    private static final int ACCENT = 0xFF6FA8FF;

    private LinearLayout list;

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
        root.setPadding(dp(18), dp(26), dp(18), dp(28));

        TextView back = new TextView(this);
        back.setText("‹  墨韵");
        back.setTextColor(LABEL);
        back.setTextSize(15f);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        root.addView(back);

        TextView title = new TextView(this);
        title.setText("模型提供商");
        title.setTextColor(TITLE);
        title.setTextSize(26f);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(0, dp(14), 0, dp(4));
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("管理接口与模型，点击卡片编辑，长按删除");
        sub.setTextColor(LABEL);
        sub.setTextSize(12f);
        sub.setPadding(0, 0, 0, dp(18));
        root.addView(sub);

        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(true);
        sc.setVerticalScrollBarEnabled(false);
        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sc.addView(list);

        TextView add = new TextView(this);
        add.setText("＋ 添加提供商");
        add.setTextColor(Color.WHITE);
        add.setTextSize(15f);
        add.setTypeface(null, Typeface.BOLD);
        add.setGravity(Gravity.CENTER);
        GradientDrawable ab = new GradientDrawable();
        ab.setColor(0xFF2C5FA8);
        ab.setCornerRadius(dp(20));
        add.setBackground(ab);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        alp.topMargin = dp(16);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openEditor(null);
            }
        });
        root.addView(add, alp);

        setContentView(root);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        list.removeAllViews();
        List<Providers.Item> items = Providers.load(this);
        String sel = Providers.selected(this);
        if (items.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有提供商。\n添加一个，或回到上一页用默认单配置。");
            empty.setTextColor(LABEL);
            empty.setTextSize(13f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(60), 0, 0);
            list.addView(empty);
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            final Providers.Item it = items.get(i);
            list.addView(card(it, sel.equals(it.id)), cardLp());
        }
    }

    private LinearLayout card(final Providers.Item it, boolean current) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(24));
        g.setStroke(dp(1), current ? 0x596FA8FF : 0x14FFFFFF);
        c.setBackground(g);
        c.setClickable(true);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = new TextView(this);
        name.setText(it.name.isEmpty() ? "未命名" : it.name);
        name.setTextColor(TITLE);
        name.setTextSize(16f);
        name.setTypeface(null, Typeface.BOLD);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (current) {
            TextView ok = new TextView(this);
            ok.setText("✓ 使用中");
            ok.setTextColor(ACCENT);
            ok.setTextSize(12f);
            row.addView(ok);
        }
        c.addView(row);

        TextView url = new TextView(this);
        url.setText(it.base);
        url.setTextColor(LABEL);
        url.setTextSize(12f);
        url.setPadding(0, dp(6), 0, 0);
        c.addView(url);

        int mc = it.models == null ? 0 : it.models.size();
        TextView meta = new TextView(this);
        meta.setText(mc + " 个模型" + (mc > 0 ? " · 当前 " + it.model() : " · 尚未添加模型"));
        meta.setTextColor(mc > 0 ? 0xFFB7BDC4 : 0xFF6B7178);
        meta.setTextSize(11f);
        meta.setPadding(0, dp(4), 0, 0);
        c.addView(meta);

        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openEditor(it.id);
            }
        });
        c.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmDelete(it);
                return true;
            }
        });
        return c;
    }

    private void confirmDelete(final Providers.Item it) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog)
                .setTitle("删除提供商")
                .setMessage("删除「" + (it.name.isEmpty() ? "未命名" : it.name) + "」？")
                .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        List<Providers.Item> items = Providers.load(ProviderActivity.this);
                        for (int i = 0; i < items.size(); i++) {
                            if (items.get(i).id.equals(it.id)) {
                                items.remove(i);
                                break;
                            }
                        }
                        String sel = Providers.selected(ProviderActivity.this);
                        if (it.id.equals(sel)) {
                            sel = items.isEmpty() ? "" : items.get(0).id;
                        }
                        Providers.save(ProviderActivity.this, items, sel);
                        render();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void openEditor(String id) {
        android.content.Intent it = new android.content.Intent(this, ProviderEditActivity.class);
        if (id != null) {
            it.putExtra("id", id);
        }
        startActivity(it);
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        return lp;
    }

    private int dp(float v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }
}
