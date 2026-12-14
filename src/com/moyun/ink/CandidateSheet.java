package com.moyun.ink;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * 候选面板。底部弹出，深色磨砂卡片、连续曲率大圆角、蓝色高亮。
 *
 * 交互：
 *  - 点击候选项：填入输入框
 *  - 长按候选项：以它为草稿扩写
 *  - 重新生成：面板内原地刷新，不关闭
 *  - 自定义扩写：底部输入框写下想说的要点，交给模型扩写补充
 */
public final class CandidateSheet {

    private static final int CARD = 0xF01A1B1E;
    private static final int ITEM = 0xFF23252A;
    private static final int FIELD = 0xFF23252A;
    private static final int TITLE = 0xFFF2F4F7;
    private static final int BODY = 0xFFD6DAE0;
    private static final int MUTED = 0xFF8A9099;
    private static final int ACCENT = 0xFF6FA8FF;

    public interface OnPick {
        void onPick(String text);
    }

    /** 面板操作。重新生成与扩写都在面板内完成，结果回填面板。 */
    public interface OnAction {
        /** 请求一批新候选；回调 setCandidates 刷新面板。 */
        void onRegenerate(Sink sink);
        /** 以草稿扩写；draft 可空表示用户要点式补充。 */
        void onExpand(String draft, Sink sink);
    }

    /** 异步结果回填口。 */
    public interface Sink {
        void setCandidates(List<String> list);

        void fail(String msg);
    }

    private CandidateSheet() {
    }

    public static void show(final Activity act, final List<String> list, final OnPick pick) {
        show(act, list, pick, null);
    }

    public static void show(final Activity act, final List<String> list,
                            final OnPick pick, final OnAction action) {
        if (act == null || act.isFinishing() || list == null || list.isEmpty()) {
            return;
        }
        final Dialog d = new Dialog(act, android.R.style.Theme_Translucent_NoTitleBar);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final Context ctx = act;
        final LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(ctx, 18);
        root.setPadding(pad, pad, pad, dp(ctx, 12));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(ctx, 28));
        bg.setStroke(dp(ctx, 1), 0x22FFFFFF);
        root.setBackground(bg);

        View handle = new View(ctx);
        GradientDrawable hb = new GradientDrawable();
        hb.setColor(0x40FFFFFF);
        hb.setCornerRadius(dp(ctx, 3));
        handle.setBackground(hb);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(ctx, 14);
        root.addView(handle, hlp);

        final LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        final TextView title = new TextView(ctx);
        title.setText("墨韵 · 可选回复");
        title.setTextColor(TITLE);
        title.setTextSize(17f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 结果列表容器（原地刷新用）
        final ScrollView sc = new ScrollView(ctx);
        sc.setVerticalScrollBarEnabled(false);
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        sc.addView(box);

        final TextView hint = new TextView(ctx);

        final Sink sink = new Sink() {
            @Override
            public void setCandidates(List<String> items) {
                if (items == null || items.isEmpty()) {
                    fail("没有可用的候选");
                    return;
                }
                renderCandidates(ctx, box, items, d, pick, this);
                title.setText("墨韵 · 可选回复");
            }

            @Override
            public void fail(String msg) {
                title.setText("墨韵 · " + msg);
            }
        };

        if (action != null) {
            final TextView regen = new TextView(ctx);
            regen.setText("重新生成");
            regen.setTextColor(ACCENT);
            regen.setTextSize(13f);
            regen.setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6));
            regen.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    title.setText("墨韵 · 生成中…");
                    box.removeAllViews();
                    action.onRegenerate(sink);
                }
            });
            head.addView(regen);
        }

        TextView close = new TextView(ctx);
        close.setText("关闭");
        close.setTextColor(MUTED);
        close.setTextSize(13f);
        close.setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 4), dp(ctx, 6));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        head.addView(close);
        root.addView(head);

        hint.setText("点选填入输入框" + (Config.autoSend(Config.load(act)) ? "并发送" : "")
                + (action != null ? " · 长按扩写" : ""));
        hint.setTextColor(MUTED);
        hint.setTextSize(12f);
        LinearLayout.LayoutParams hlp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp2.topMargin = dp(ctx, 6);
        hlp2.bottomMargin = dp(ctx, 12);
        root.addView(hint, hlp2);

        renderCandidates(ctx, box, list, d, pick, action == null ? null : sink);

        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 自定义扩写区
        if (action != null) {
            root.addView(expandBar(ctx, d, action, sink));
        }

        d.setContentView(root);

        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.BOTTOM;
            lp.dimAmount = 0.45f;
            w.setAttributes(lp);
        }
        d.show();
    }

    /** 渲染候选列表，长按触发扩写。 */
    private static void renderCandidates(Context ctx, LinearLayout box, List<String> items,
                                         final Dialog d, final OnPick pick, final Sink sink) {
        box.removeAllViews();
        for (int i = 0; i < items.size(); i++) {
            final String text = items.get(i);
            View row = item(ctx, i + 1, text, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    if (pick != null) {
                        pick.onPick(text);
                    }
                }
            });
            box.addView(row);
        }
    }

    /** 自定义扩写输入条。 */
    private static View expandBar(final Context ctx, final Dialog d,
                                  final OnAction action, final Sink sink) {
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(ctx, 10);
        wrap.setLayoutParams(wlp);

        final EditText input = new EditText(ctx);
        input.setHint("想说什么？写几个要点，帮你扩写");
        input.setHintTextColor(0xFF6B7178);
        input.setTextColor(BODY);
        input.setTextSize(14f);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(3);
        input.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(FIELD);
        g.setCornerRadius(dp(ctx, 14));
        input.setBackground(g);
        wrap.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView go = new TextView(ctx);
        go.setText("扩写");
        go.setTextColor(Color.WHITE);
        go.setTextSize(14f);
        go.setTypeface(null, android.graphics.Typeface.BOLD);
        go.setGravity(Gravity.CENTER);
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(0xFF2C5FA8);
        gb.setCornerRadius(dp(ctx, 14));
        go.setBackground(gb);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(ctx, 64), dp(ctx, 40));
        glp.leftMargin = dp(ctx, 8);
        go.setLayoutParams(glp);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = input.getText() == null ? "" : input.getText().toString().trim();
                if (t.isEmpty()) {
                    input.setHint("先写点内容");
                    return;
                }
                input.setText("");
                action.onExpand(t, sink);
            }
        });
        wrap.addView(go);
        return wrap;
    }

    private static View item(Context ctx, int index, String text, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setLongClickable(true);
        row.setPadding(dp(ctx, 14), dp(ctx, 13), dp(ctx, 14), dp(ctx, 13));

        GradientDrawable g = new GradientDrawable();
        g.setColor(ITEM);
        g.setCornerRadius(dp(ctx, 18));
        row.setBackground(g);
        row.setOnClickListener(l);

        TextView num = new TextView(ctx);
        num.setText(String.valueOf(index));
        num.setTextColor(ACCENT);
        num.setTextSize(13f);
        num.setTypeface(null, android.graphics.Typeface.BOLD);
        num.setGravity(Gravity.CENTER);
        GradientDrawable nb = new GradientDrawable();
        nb.setColor(0x1A6FA8FF);
        nb.setCornerRadius(dp(ctx, 9));
        num.setBackground(nb);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24));
        nlp.rightMargin = dp(ctx, 11);
        nlp.topMargin = dp(ctx, 1);
        row.addView(num, nlp);

        TextView body = new TextView(ctx);
        body.setText(text);
        body.setTextColor(BODY);
        body.setTextSize(15f);
        body.setLineSpacing(dp(ctx, 2), 1f);
        row.addView(body, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(ctx, 9);
        row.setLayoutParams(rlp);
        return row;
    }

    private static int dp(Context ctx, float v) {
        return (int) (ctx.getResources().getDisplayMetrics().density * v + 0.5f);
    }

    @SuppressWarnings("unused")
    private static int pressed(int c) {
        return 0xFF2E3138;
    }
}
