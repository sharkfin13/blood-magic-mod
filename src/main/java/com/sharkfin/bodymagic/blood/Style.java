package com.sharkfin.bodymagic.blood;

/** 血の型。ready が false のものは準備中 */
public enum Style {
    NONE("未選択", false), BLADE("刃", true), GUN("銃", false), STRING("紐", true),
    BOMB("爆", false), ARMOR("鎧", false), FLOW("流", false);

    public final String label;
    public final boolean ready;

    Style(String label, boolean ready) {
        this.label = label;
        this.ready = ready;
    }

    public static Style of(int i) {
        return i >= 0 && i < values().length ? values()[i] : NONE;
    }
}
