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

    private static final Type[] EYE = {
            new Type("睨み型", "見ることで相手を抑える。使いすぎると目がかすむ", new Move[]{
                    move("金縛り", "見ている相手を3秒動けなくする", 25),
                    move("恐怖の眼", "前にいる敵を怯えて逃げさせる", 30),
                    move("重圧の眼", "見ている相手を上から押しつぶす", 15),
                    move("威圧", "まわりの敵に自分を見失わせて押し返す", 12)}),
            new Type("見抜き型", "よく見える目。使いすぎると目がかすむ", new Move[]{
                    move("透視", "壁の向こうの生き物が光って見える。もう一度でやめる(1秒で4)", 1),
                    move("弱点看破", "見た相手への自分の攻撃を10秒間1.5倍にする", 20),
                    move("見切り", "5秒の間、攻撃を3回までかわす", 30),
                    move("遠見", "遠くを大きく見る。もう一度で戻る", 0)})};

    private static final Type[] WATER = {
            new Type("汗型", "体の汗を使う。水分は水の瓶や雨で戻り、減りすぎると体が重い", new Move[]{
                    move("滑る汗", "地面に広げて、踏んだ敵を滑らせる", 15),
                    move("水の膜", "10秒間、火を防いで受ける傷を減らす", 25),
                    move("汗の霧", "まわりを霧で包んで、敵の目をくらます", 20),
                    move("滑走", "足元を濡らして前へ滑る", 8)}),
            new Type("涙型", "涙を使う。水分は水の瓶や雨で戻り、減りすぎると体が重い", new Move[]{
                    move("涙の弾", "水の弾を飛ばす。火も消える", 8),
                    move("涙の癒し", "自分と近くの人の体力を戻す", 35),
                    move("涙の槍", "敵を貫く細く速い水", 20),
                    move("涙の泡", "見ている相手を泡に閉じ込めて浮かせる", 25)})};

    /** 型を持つのは髪から後の魔法 */
    public static Type[] of(int magic) {
        return magic == Magic.HAIR ? HAIR : magic == Magic.VOICE ? VOICE : magic == Magic.EYE ? EYE : magic == Magic.WATER ? WATER : null;
    }

    private Moves() {
    }
}
