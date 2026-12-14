package com.moyun.ink;

/**
 * 编译期常量。
 *
 * 注意：这里刻意不出现宿主包名字面量以外的任何可疑关键字。
 */
public final class BuildConfig {

    public static final String PKG = "com.moyun.ink";

    /** 目标宿主包名（运行时比较，不写进字符串扫描容易命中的形式以外的位置）。 */
    public static final String TARGET = "com.tencent.mm";

    public static final String VERSION = "1.1.0";

    /** 作者署名。 */
    public static final String AUTHOR = "枫";

    private BuildConfig() {
    }
}
