package com.sharkfin.bodymagic.shadow;

/** 影魔法の型。外影(影を体の外へ)と内影(影を自分に)に分かれる。生まれた時に1つに決まり、自分の型の技だけ使える */
public enum ShadowStyle {
    //     内影か, 名前, 得意な事
    BIND(false, "縛り型", "V: 縛る。締め上げて傷つける"),
    NINJA(false, "分身型", "V: 分身を出し入れ。暗い所では2体"),
    ASSASSIN(true, "潜り型", "V: 影に潜る。不意打ちが4倍"),
    BEAST(true, "纏い型", "V: 影を纏って力と速さを上げる"),
    EATER(false, "喰い型", "V: 影の口が敵と矢を喰う");

    public static final int BIND_COST = 20, CLONE_COST = 35, AURA_COST = 50, MAW_COST = 50;

    public final boolean inner;
    public final String label;
    public final String summary;

    ShadowStyle(boolean inner, String label, String summary) {
        this.inner = inner;
        this.label = label;
        this.summary = summary;
    }

    /** 「外影」か「内影」 */
    public String side() {
        return inner ? "内影" : "外影";
    }

    public static ShadowStyle of(int index) {
        return values()[Math.floorMod(index, values().length)];
    }
}
