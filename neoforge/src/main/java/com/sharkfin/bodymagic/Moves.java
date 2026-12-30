package com.sharkfin.bodymagic;

/** 髪・音などの魔法の、型と技の一覧。画面の表示と手引きと選ぶ画面はここを見る */
public final class Moves {
    /** 技の並びは V、しゃがみ+V、Z、X。cost は使う量(0 は使わない)。hand は手がしびれると使えない技 */
    public record Move(String name, String text, int cost, boolean hand) {
    }

    public record Type(String name, String note, Move[] moves) {
    }

    private static Move move(String name, String text, int cost) {
        return new Move(name, text, cost, false);
    }

    private static Move hand(String name, String text) {
        return new Move(name, text, 0, true);
    }

    private static final Type[] HAIR = {
            new Type("操り髪型", "髪で捕まえて、動き回る。髪は使うと減り、時間で伸びる。火に弱い", new Move[]{
                    move("縛る", "相手を髪で縛る。もう一度で解くと髪は戻る", 20),
                    move("髪の鞭", "前を右から左へ払う", 8),
                    move("髪渡り", "壁や木に髪を掛けて、そこへ飛ぶ", 8),
                    move("髪の罠", "地面に張る。踏んだ敵を捕まえる(3つまで)", 15)}),
            new Type("硬め髪型", "髪を固めて、斬って守る。髪は使うと減り、時間で伸びる。火に弱い", new Move[]{
                    move("髪の刃", "手に髪の刀を作る。もう一度で解く(手を空ける)", 20),
                    move("大拳", "束ねた髪の拳を前に叩きつける", 18),
                    move("髪の針", "針を5本飛ばす", 6),
                    move("髪の盾", "正面の攻撃を弱める。防ぐたびに髪が減る", 10)})};

    private static final Type[] VOICE = {
            new Type("手鳴らし型", "手や足の音を使う。続けて出すと体がしびれる", new Move[]{
                    hand("手拍子", "前に衝撃の波を飛ばして押し返す(両手を空ける)"),
                    hand("足踏み", "地面を伝う衝撃で、まわりの敵を浮かせる"),
                    hand("指鳴らし", "離れた相手を一瞬止める(利き手を空ける)"),
                    hand("柏手", "飛んでくる矢や弾を打ち消す(両手を空ける)")}),
            new Type("声使い型", "声を使う。喉は時間か水の瓶で戻り、使い切ると声がかれる", new Move[]{
                    move("大声", "まわりを吹き飛ばして鈍らせる", 35),
                    move("子守歌", "まわりの敵を眠たくして、遅く弱くする", 25),
                    move("声飛ばし", "見た所で声を鳴らして、敵をそこへ呼び寄せる", 10),
                    move("舌打ち", "響きでまわりの生き物を光らせて探す", 10)})};

    /** 型を持つのは髪から後の魔法 */
    public static Type[] of(int magic) {
        return magic == Magic.HAIR ? HAIR : magic == Magic.VOICE ? VOICE : null;
    }

    private Moves() {
    }
}
