package com.moyun.ink;

/** 一条对话消息。 */
public class Msg {

    public static final int ME = 1;
    public static final int OTHER = 0;
    public static final int UNKNOWN = -1;

    public final int who;
    public final String text;

    public Msg(int who, String text) {
        this.who = who;
        this.text = text == null ? "" : text;
    }

    @Override
    public String toString() {
        return (who == ME ? "[我] " : who == OTHER ? "[对方] " : "[-] ") + text;
    }
}
