package com.sharkfin.bodymagic.shadow;

/** 影魔法の戦い方の型。Bキーで切り替える。どの型でも技は全部使えて、得意な技が強くなる */
public enum ShadowStyle {
    //        名前, 得意な事, 縛る消費, 縛る時間, 締め上げ, 分身消費, 分身の時間, 分身の威力, 潜る時間, 潜る待ち, 不意打ち, 纏う時間, 纏う強さ
    BIND("縛り手", "縛りが安くて長く、締め上げて傷つける", 20, 320, 1.5F, 50, 160, 1F, 120, 200, 2.5F, 400, 1),
    NINJA("忍", "分身が安くて長く、強い。暗い所で2体出しやすい", 30, 200, 0F, 35, 260, 1.4F, 120, 200, 2.5F, 400, 1),
    ASSASSIN("刺客", "長く潜れて早くまた潜れる。不意打ちが4倍", 30, 200, 0F, 50, 160, 1F, 200, 100, 4F, 400, 1),
    BEAST("纏い", "分身を纏うと35秒、力と速さがさらに上がる", 30, 200, 0F, 50, 160, 1F, 120, 200, 2.5F, 700, 2);

    public final String label;
    public final String summary;
    public final int bindCost;
    final int bindTicks;
    final float bindHurt;
    public final int cloneCost;
    final int cloneLife;
    final float cloneDamage;
    final int diveTicks;
    final int diveWait;
    final float ambush;
    final int auraTicks;
    final int auraPower;

    ShadowStyle(String label, String summary, int bindCost, int bindTicks, float bindHurt, int cloneCost, int cloneLife,
                float cloneDamage, int diveTicks, int diveWait, float ambush, int auraTicks, int auraPower) {
        this.label = label;
        this.summary = summary;
        this.bindCost = bindCost;
        this.bindTicks = bindTicks;
        this.bindHurt = bindHurt;
        this.cloneCost = cloneCost;
        this.cloneLife = cloneLife;
        this.cloneDamage = cloneDamage;
        this.diveTicks = diveTicks;
        this.diveWait = diveWait;
        this.ambush = ambush;
        this.auraTicks = auraTicks;
        this.auraPower = auraPower;
    }

    public static ShadowStyle of(int index) {
        return values()[Math.floorMod(index, values().length)];
    }
}
