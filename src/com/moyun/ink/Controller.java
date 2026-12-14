package com.moyun.ink;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 会话界面的运行期控制器。
 *
 * 生命周期：
 *  - onResume：开始轮询（判断当前是否在会话页），并挂载悬浮按钮
 *  - onPause ：停止轮询
 *  - onDestroy：移除按钮
 */
public final class Controller {

    private static final long TICK = 900L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** 每个 Activity 一个运行状态。 */
    private static final Map<Activity, Runner> RUNNERS = new WeakHashMap<>();

    private Controller() {
    }

    static void onResume(Activity a) {
        Runner r = RUNNERS.get(a);
        if (r == null) {
            r = new Runner(a);
            RUNNERS.put(a, r);
        }
        r.start();
    }

    static void onPause(Activity a) {
        Runner r = RUNNERS.get(a);
        if (r != null) {
            r.stop();
        }
    }

    static void onDestroy(Activity a) {
        Runner r = RUNNERS.remove(a);
        if (r != null) {
            r.stop();
            r.detach();
        }
    }

    // ---------------------------------------------------------------- runner

    private static final class Runner implements Runnable {

        private final Activity activity;
        private boolean running;
        private BubbleView bubble;
        private View lastHost;

        Runner(Activity a) {
            this.activity = a;
        }

        void start() {
            if (running) {
                return;
            }
            running = true;
            MAIN.post(this);
        }

        void stop() {
            running = false;
            MAIN.removeCallbacks(this);
            if (bubble != null) {
                bubble.setVisibility(View.GONE);
            }
        }

        void detach() {
            if (bubble != null && bubble.getParent() instanceof ViewGroup) {
                ((ViewGroup) bubble.getParent()).removeView(bubble);
            }
            bubble = null;
            lastHost = null;
        }

        @Override
        public void run() {
            if (!running) {
                return;
            }
            try {
                tick();
            } catch (Throwable t) {
                Logx.w("tick 失败: " + t);
            } finally {
                if (running) {
                    MAIN.postDelayed(this, TICK);
                }
            }
        }

        private void tick() {
            if (activity.isFinishing()) {
                return;
            }
            View decor = activity.getWindow() == null ? null : activity.getWindow().peekDecorView();
            if (decor == null) {
                return;
            }
            ViewGroup host = ChatParser.findSessionRoot(decor);
            final boolean compose = host == null && ChatParser.isComposeScene(decor);
            if (host == null && !compose) {
                if (bubble != null) {
                    bubble.setVisibility(View.GONE);
                }
                return;
            }
            if (bubble == null || lastHost != host) {
                attach(host);
            }
            bubble.setVisibility(View.VISIBLE);
        }

        private void attach(ViewGroup host) {
            detach();
            bubble = new BubbleView(activity, new Runnable() {
                @Override
                public void run() {
                    trigger();
                }
            }, new BubbleView.OnPos() {
                @Override
                public void changed(float x, float y) {
                    Config.saveButtonPos(activity, x, y);
                }
            });
            lastHost = host;
            ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(dp(52), dp(52));
            host.addView(bubble, lp);
            bubble.bringToFront();
            bubble.post(new Runnable() {
                @Override
                public void run() {
                    placeBubble();
                }
            });
        }

        /** 定位悬浮球：优先恢复保存的位置，否则右侧中间。 */
        private void placeBubble() {
            if (bubble == null || !(bubble.getParent() instanceof View)) {
                return;
            }
            View p = (View) bubble.getParent();
            float maxX = Math.max(0, p.getWidth() - bubble.getWidth());
            float maxY = Math.max(0, p.getHeight() - bubble.getHeight());
            float bx = -1f;
            float by = -1f;
            String[] saved = Config.buttonPos(activity);
            if (saved != null) {
                try {
                    bx = Float.parseFloat(saved[0]);
                    by = Float.parseFloat(saved[1]);
                } catch (Throwable ignore) {
                }
            }
            if (bx < 0 || by < 0 || bx > maxX + 1f || by > maxY + 1f) {
                bx = maxX;  // 紧贴右侧
                by = (p.getHeight() - bubble.getHeight()) / 2f;
            }
            bubble.setX(Math.max(0, Math.min(bx, maxX)));
            bubble.setY(Math.max(0, Math.min(by, maxY)));
            Logx.i("bubble 定位: x=" + bubble.getX() + " y=" + bubble.getY());
        }

        private int dp(int v) {
            return (int) (activity.getResources().getDisplayMetrics().density * v + 0.5f);
        }

        /** 点击悬浮球：聊天页抓对话，其他输入页（朋友圈等）按文案场景处理。 */
        private void trigger() {
            View decor = activity.getWindow() == null ? null : activity.getWindow().peekDecorView();
            if (decor == null) {
                return;
            }
            // 每次点击都重新读一次配置，避免长驻进程用着过期配置
            Config.refresh(activity);
            String[] cfgNow = Config.load(activity);
            if (!Config.isConfigured(cfgNow)) {
                Tip.show(activity, "请先在 墨韵 里配置模型提供商");
                return;
            }
            if (ChatParser.isComposeScene(decor)) {
                momentRequest(decor);
                return;
            }
            List<Msg> msgs = ChatParser.collect(decor, Config.maxMessages(Config.load(activity)));
            if (msgs.isEmpty()) {
                Tip.show(activity, "没有读到对话内容");
                ChatParser.dumpThrottled(decor, 3000L);
                return;
            }
            if (bubble != null) {
                bubble.setBusy(true);
            }
            styleRequest(activity, msgs);
        }

        private void styleRequest(final Activity act, final List<Msg> msgs) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String[] cfg = Config.load(act);
                        final List<String> cands = StyleApi.generate(act, cfg, msgs);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (bubble != null) {
                                    bubble.setBusy(false);
                                }
                                if (cands.isEmpty()) {
                                    Tip.show(act, "生成失败，检查 API 配置");
                                    return;
                                }
                                showSheet(act, msgs, cands);
                            }
                        });
                    } catch (Throwable t) {
                        Logx.e("生成候选失败", t);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (bubble != null) {
                                    bubble.setBusy(false);
                                }
                                Tip.show(act, "生成失败：" + t.getMessage());
                            }
                        });
                    }
                }
            }, "moyun-gen").start();
        }

        /** 朋友圈/其他文案场景：先取输入框里已有的文字作要点，再生成候选。 */
        private void momentRequest(View decor) {
            android.widget.EditText input = ChatParser.findInput(decor);
            String topic = input != null && input.getText() != null
                    ? input.getText().toString().trim() : "";
            if (bubble != null) {
                bubble.setBusy(true);
            }
            momentCandidates(topic);
        }

        private void momentCandidates(final String topic) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String[] cfg = Config.load(activity);
                        final List<String> got = StyleApi.generateMoment(activity, cfg, topic);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (bubble != null) {
                                    bubble.setBusy(false);
                                }
                                if (got.isEmpty()) {
                                    Tip.show(activity, "生成失败，可重试");
                                    return;
                                }
                                showMomentSheet(topic, got);
                            }
                        });
                    } catch (Throwable t) {
                        Logx.e("朋友圈文案生成失败", t);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (bubble != null) {
                                    bubble.setBusy(false);
                                }
                                Tip.show(activity, "生成失败：" + t.getMessage());
                            }
                        });
                    }
                }
            }, "moyun-moment").start();
        }

        private void showMomentSheet(final String topic, final List<String> cands) {
            CandidateSheet.show(activity, cands, new CandidateSheet.OnPick() {
                @Override
                public void onPick(String text) {
                    View decor = activity.getWindow() == null
                            ? null : activity.getWindow().peekDecorView();
                    if (decor != null && !ChatParser.fillInput(decor, text)) {
                        Tip.show(activity, "找不到输入框");
                    }
                }
            }, new CandidateSheet.OnAction() {
                @Override
                public void onRegenerate(final CandidateSheet.Sink sink) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                String[] cfg = Config.load(activity);
                                final List<String> got = StyleApi.generateMoment(activity, cfg, topic);
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.setCandidates(got);
                                    }
                                });
                            } catch (Throwable t) {
                                Logx.e("朋友圈重新生成失败", t);
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.fail("生成失败");
                                    }
                                });
                            }
                        }
                    }, "moyun-moment-regen").start();
                }

                @Override
                public void onExpand(final String draft, final CandidateSheet.Sink sink) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                String[] cfg = Config.load(activity);
                                final List<String> got = StyleApi.expand(activity, cfg,
                                        new java.util.ArrayList<Msg>(), draft);
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.setCandidates(got);
                                    }
                                });
                            } catch (Throwable t) {
                                Logx.e("朋友圈扩写失败", t);
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.fail("扩写失败");
                                    }
                                });
                            }
                        }
                    }, "moyun-moment-expand").start();
                }
            });
        }

        /** 统一展示候选面板：重新生成与扩写都在面板内原地刷新。 */
        private void showSheet(final Activity act, final List<Msg> msgs, final List<String> cands) {
            CandidateSheet.show(act, cands, new CandidateSheet.OnPick() {
                @Override
                public void onPick(String text) {
                    deliver(act, text);
                }
            }, new CandidateSheet.OnAction() {
                @Override
                public void onRegenerate(final CandidateSheet.Sink sink) {
                    Logx.i("重新生成候选");
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                String[] cfg = Config.load(act);
                                final List<String> got = StyleApi.generate(act, cfg, msgs);
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.setCandidates(got);
                                    }
                                });
                            } catch (Throwable t) {
                                Logx.e("重新生成失败", t);
                                final String m = t.getMessage();
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.fail("生成失败");
                                    }
                                });
                            }
                        }
                    }, "moyun-regen").start();
                }

                @Override
                public void onExpand(final String draft, final CandidateSheet.Sink sink) {
                    Logx.i("扩写，长度=" + draft.length());
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                String[] cfg = Config.load(act);
                                final List<String> got = StyleApi.expand(act, cfg, msgs, draft);
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.setCandidates(got);
                                    }
                                });
                            } catch (Throwable t) {
                                Logx.e("扩写失败", t);
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        sink.fail("扩写失败");
                                    }
                                });
                            }
                        }
                    }, "moyun-expand").start();
                }
            });
        }

        /** 把选中的文本填进输入框；按配置决定是否自动发送。 */
        private void deliver(Activity act, String text) {
            View decor = act.getWindow() == null ? null : act.getWindow().peekDecorView();
            if (decor == null) {
                return;
            }
            boolean ok = ChatParser.fillInput(decor, text);
            if (!ok) {
                Tip.show(act, "找不到输入框");
                return;
            }
            if (Config.autoSend(Config.load(act))) {
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        View d = act.getWindow() == null ? null : act.getWindow().peekDecorView();
                        if (d != null) {
                            ChatParser.tapSend(d);
                        }
                    }
                }, 450L);
            }
        }
    }

    static List<Msg> emptyList() {
        return new ArrayList<>();
    }
}
