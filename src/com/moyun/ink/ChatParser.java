package com.moyun.ink;

import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 会话界面解析：全部基于 View 树，不依赖宿主内部类名，跨版本相对稳定。
 *
 * 说明：全部使用原始类型（非泛型），避免生成 Signature 属性，
 * 便于在精简的 dex 工具链下构建。
 */
public final class ChatParser {

    private ChatParser() {
    }

    /** 一个匹配器。 */
    public interface Match {
        boolean test(View v);
    }

    // ------------------------------------------------------------ 入口

    /**
     * 朋友圈发布页 / 其他输入场景：有输入框但没有消息列表。
     * 用结构判断而不是类名，避免依赖混淆后的类名。
     */
    public static boolean isComposeScene(View decor) {
        if (decor == null) {
            return false;
        }
        if (findInput(decor) == null) {
            return false;
        }
        return findScroller(decor) == null;
    }

    /** 找到会话根：同时含滚动列表与输入框。 */
    public static ViewGroup findSessionRoot(View decor) {
        if (decor == null) {
            return null;
        }
        ViewGroup list = findScroller(decor);
        if (list == null) {
            return null;
        }
        if (findInput(decor) == null) {
            return null;
        }
        if (decor instanceof ViewGroup) {
            return (ViewGroup) decor;
        }
        return list.getParent() instanceof ViewGroup ? (ViewGroup) list.getParent() : null;
    }

    /**
     * 找到真正的消息列表。
     *
     * 微信 8.0.80 里 TestTimeForChatting 可能是空壳，不能靠父容器限定范围，
     * 因此遍历整棵树收集所有候选，再用"能否读出至少一条消息"做校验，
     * 避开菜单、表情面板、通讯录等干扰列表。
     */
    public static ViewGroup findScroller(View root) {
        List<ViewGroup> cands = new ArrayList<ViewGroup>();
        collectScrollerCandidates(root, cands, 0);
        for (int i = 0; i < cands.size(); i++) {
            ViewGroup g = cands.get(i);
            if (countReadable(g) > 0) {
                if (i != 0) {
                    Logx.i("findScroller: 候选#" + i + " " + g.getClass().getName()
                            + " 子项=" + g.getChildCount() + " 通过校验");
                }
                missSinceLastHit = false;
                return g;
            }
        }
        // 没有能读出消息的列表：记一次诊断，返回第一个候选（输入框判断交给上层）
        for (int i = 0; i < cands.size(); i++) {
            Logx.i("findScroller: 候选#" + i + " " + cands.get(i).getClass().getName()
                    + " 子项=" + cands.get(i).getChildCount() + " 无可读消息");
        }
        if (!missSinceLastHit) {
            Logx.i("findScroller: 无合格列表，候选数=" + cands.size());
            missSinceLastHit = true;
        }
        dumpThrottled(root, 15000L);
        return null;
    }

    /** 收集候选列表容器：可见且有子项，且是指定类型或可纵向滚动。 */
    private static void collectScrollerCandidates(View v, List<ViewGroup> out, int depth) {
        if (v == null || depth > 40 || out.size() >= 12) {
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            int cc = g.getChildCount();
            if (v.getVisibility() == View.VISIBLE && cc > 0) {
                String cn = v.getClass().getName();
                boolean typed = v instanceof AbsListView || cn.contains("RecyclerView")
                        || cn.contains("PullDownListView");
                boolean scrollable = false;
                try {
                    scrollable = v.canScrollVertically(-1) || v.canScrollVertically(1);
                } catch (Throwable ignore) {
                }
                if (typed || scrollable) {
                    out.add(g);
                }
            }
            for (int i = 0; i < cc; i++) {
                collectScrollerCandidates(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    /** 统计该容器里能解析出的消息条数。 */
    private static int countReadable(ViewGroup g) {
        int n = g.getChildCount();
        int ok = 0;
        for (int i = 0; i < n; i++) {
            View item = g.getChildAt(i);
            if (item == null || item.getHeight() <= 0 || item.getVisibility() != View.VISIBLE) {
                continue;
            }
            Msg m = readItem(item);
            if (m != null && !TextUtils.isEmpty(m.text)) {
                ok++;
                if (ok >= 2) {
                    return ok;
                }
            }
        }
        return ok;
    }

    private static volatile boolean missSinceLastHit;
    private static volatile long lastMissDump;

    /** 无匹配时节流输出视图树，定位当时的界面结构。 */
    public static void dumpThrottled(View root, long intervalMs) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastMissDump < intervalMs) {
            return;
        }
        lastMissDump = now;
        Logx.i("findScroller 无匹配，视图树诊断 =================");
        dumpTree(root, 0, 13);
        Logx.i("视图树诊断结束 =================");
    }

    /** 诊断：受限遍历输出视图树，定位消息列表真实类名。 */
    public static void dumpTree(View v, int depth, int maxDepth) {
        if (v == null || depth > maxDepth) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            sb.append("  ");
        }
        sb.append(v.getClass().getName());
        sb.append(" id=");
        int rid = v.getId();
        if (rid == View.NO_ID) {
            sb.append('-');
        } else {
            sb.append("0x").append(Integer.toHexString(rid));
            try {
                sb.append('(').append(v.getResources().getResourceEntryName(rid)).append(')');
            } catch (Throwable ignore) {
            }
        }
        if (v.canScrollVertically(-1) || v.canScrollVertically(1)) {
            sb.append(" scroll");
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            sb.append(" children=").append(g.getChildCount());
            Logx.i("tree: " + sb);
            int n = g.getChildCount();
            for (int i = 0; i < n && i < 12; i++) {
                View c = g.getChildAt(i);
                if (c != null && !c.isShown()) {
                    StringBuilder g2 = new StringBuilder();
                    for (int k = 0; k < depth + 1; k++) {
                        g2.append("  ");
                    }
                    g2.append(c.getClass().getName()).append(" [不可见不展开]");
                    Logx.i("tree: " + g2);
                    continue;
                }
                dumpTree(c, depth + 1, maxDepth);
            }
        } else {
            Logx.i("tree: " + sb);
        }
    }

    /** 输入框：可见可编辑且宽大于高。 */
    public static EditText findInput(View root) {
        View found = walk(root, new Match() {
            @Override
            public boolean test(View v) {
                if (!(v instanceof EditText)) {
                    return false;
                }
                if (!v.isShown() || !v.isEnabled()) {
                    return false;
                }
                return v.getWidth() > v.getHeight();
            }
        }, 0);
        return found instanceof EditText ? (EditText) found : null;
    }

    /** 当前可见消息，按纵向顺序。 */
    public static List<Msg> collect(View decor, int max) {
        List<Msg> out = new ArrayList<Msg>();
        if (decor == null) {
            return out;
        }
        ViewGroup scroller = findScroller(decor);
        if (scroller == null) {
            Logx.i("collect: 未找到滚动容器");
            return out;
        }
        int n = scroller.getChildCount();
        for (int i = 0; i < n; i++) {
            View item = scroller.getChildAt(i);
            if (item == null || item.getHeight() <= 0 || item.getVisibility() != View.VISIBLE) {
                continue;
            }
            Msg m = readItem(item);
            if (m == null || TextUtils.isEmpty(m.text)) {
                if (out.isEmpty()) {
                    Logx.i("collect: 第" + i + "项读不到文本 item=" + item.getClass().getName());
                }
                continue;
            }
            out.add(m);
        }
        if (out.isEmpty()) {
            Logx.i("collect: 空结果 列表=" + scroller.getClass().getName() + " 可见子项已全部尝试");
        }
        if (max > 0 && out.size() > max) {
            List<Msg> tail = new ArrayList<Msg>();
            for (int i = out.size() - max; i < out.size(); i++) {
                tail.add(out.get(i));
            }
            return tail;
        }
        return out;
    }

    // ------------------------------------------------------------ 解析

    private static Msg readItem(View item) {
        List<TextView> texts = new ArrayList<TextView>();
        gather(item, texts, 0);
        if (texts.isEmpty()) {
            return null;
        }
        TextView content = null;
        int best = -1;
        for (int i = 0; i < texts.size(); i++) {
            TextView tv = texts.get(i);
            CharSequence cs = tv.getText();
            if (cs == null) {
                continue;
            }
            String s = cs.toString().trim();
            if (s.length() == 0 || isChrome(s)) {
                continue;
            }
            if (s.length() > best) {
                best = s.length();
                content = tv;
            }
        }
        if (content == null) {
            return null;
        }
        String text = content.getText().toString().trim();
        if (text.length() == 0) {
            return null;
        }
        return new Msg(direction(item, content), text);
    }

    /** 左右留白对比判断方向：自己发的靠右。 */
    private static int direction(View item, View content) {
        int itemW = item.getWidth();
        if (itemW <= 0) {
            return Msg.UNKNOWN;
        }
        int[] itemLoc = new int[2];
        int[] cLoc = new int[2];
        item.getLocationOnScreen(itemLoc);
        content.getLocationOnScreen(cLoc);
        int leftInset = cLoc[0] - itemLoc[0];
        int rightInset = (itemLoc[0] + itemW) - (cLoc[0] + content.getWidth());
        if (leftInset > rightInset) {
            return Msg.ME;
        }
        if (rightInset > leftInset) {
            return Msg.OTHER;
        }
        return Msg.UNKNOWN;
    }

    private static boolean isChrome(String s) {
        if (s.matches("^\\d{1,2}:\\d{2}$")) {
            return true;
        }
        if (s.matches("^\\d{4}[-/年]\\d{1,2}[-/月]\\d{1,2}日?.*$")) {
            return true;
        }
        if (s.matches("^(昨天|前天|今天|星期[一二三四五六日天])\\s*\\d{0,2}:?\\d{0,2}$")) {
            return true;
        }
        if (s.matches("^(上午|下午|凌晨|中午|晚上)\\s*\\d{1,2}:\\d{2}$")) {
            return true;
        }
        return s.contains("以上是打招呼的内容")
                || s.contains("撤回了一条消息")
                || s.contains("消息已发出，但被对方拒收");
    }

    private static void gather(View v, List<TextView> out, int depth) {
        if (depth > 24) {
            return;
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            // 不用 isShown()：RecyclerView 复用的 item 可能瞬时不可见，但内容有效
            if (cs != null && cs.length() > 0 && v.getWidth() > 0 && v.getHeight() > 0
                    && v.getVisibility() == View.VISIBLE) {
                out.add((TextView) v);
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            int n = g.getChildCount();
            for (int i = 0; i < n; i++) {
                gather(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    // ------------------------------------------------------------ 操作

    public static boolean fillInput(View decor, String text) {
        EditText input = findInput(decor);
        if (input == null) {
            return false;
        }
        try {
            input.setText(text);
            input.setSelection(input.getText().length());
            input.requestFocus();
            return true;
        } catch (Throwable t) {
            Logx.w("写入输入框失败: " + t);
            return false;
        }
    }

    public static boolean tapSend(View decor) {
        View send = walk(decor, new Match() {
            @Override
            public boolean test(View v) {
                if (!v.isShown() || !v.isClickable() || !(v instanceof TextView)) {
                    return false;
                }
                CharSequence cs = ((TextView) v).getText();
                if (cs == null) {
                    return false;
                }
                String s = cs.toString().trim();
                return "发送".equals(s) || "Send".equalsIgnoreCase(s);
            }
        }, 0);
        if (send == null) {
            return false;
        }
        try {
            send.performClick();
            return true;
        } catch (Throwable t) {
            Logx.w("点击发送失败: " + t);
            return false;
        }
    }

    // ------------------------------------------------------------ 遍历

    private static View walk(View root, Match m, int depth) {
        if (root == null || depth > 40) {
            return null;
        }
        try {
            if (m.test(root)) {
                return root;
            }
        } catch (Throwable ignore) {
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            int n = g.getChildCount();
            for (int i = 0; i < n; i++) {
                View r = walk(g.getChildAt(i), m, depth + 1);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }
}
