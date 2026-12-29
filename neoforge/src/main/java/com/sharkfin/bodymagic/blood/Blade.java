package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

/** 血の刃の型。並び順が解放の順番。解放には当てた回数・倒した数・使った血の3つ全部が必要 */
public enum Blade {
    //       id             名前          作る血ゲージ 当て 倒し 血   ダメージ 振る速さ 耐久
    SWORD("blood_blade", "血の刃", 10, 0, 0, 0, 6, -2.4F, 40),
    DAGGER("blood_dagger", "短剣", 10, 0, 0, 0, 4, -1.6F, 30),
    KATANA("blood_katana", "刀", 10, 30, 5, 50, 6, -2.2F, 35),
    GREAT("blood_great", "大刀", 20, 100, 15, 150, 9, -3.0F, 60),
    SAW("blood_saw", "ノコギリ", 20, 250, 40, 350, 7, -2.6F, 45),
    CHAINSAW("blood_chainsaw", "チェーンソー", 30, 500, 80, 700, 7, -2.8F, 55),
    // 銃は銃型の人だけが作れる。耐久は撃てる数
    GUN("blood_gun", "血の拳銃", 20, 0, 0, 0, 1, -2.4F, 16),
    RIFLE("blood_rifle", "血のライフル", 30, 0, 0, 0, 1, -2.4F, 8),
    SHOTGUN("blood_shotgun", "血の散弾銃", 30, 0, 0, 0, 1, -2.4F, 8),
    DUAL("blood_dual", "血の二丁拳銃", 30, 0, 0, 0, 1, -2.4F, 16),
    SNIPER("blood_sniper", "血のスナイパー", 40, 0, 0, 0, 1, -2.4F, 5),
    MG("blood_mg", "血のマシンガン", 40, 0, 0, 0, 1, -2.4F, 60),
    ROCKET("blood_rocket", "血のロケットランチャー", 50, 0, 0, 0, 1, -2.4F, 4);

    public final String id;
    public final String label;
    public final int cost;
    public final int hits;
    public final int kills;
    public final int blood;
    public final int damage;
    public final float speed;
    /** 何回当てたら砕けるか。鋭いけど脆い */
    public final int uses;
    public DeferredItem<Item> item;

    Blade(String id, String label, int cost, int hits, int kills, int blood, int damage, float speed, int uses) {
        this.id = id;
        this.label = label;
        this.cost = cost;
        this.hits = hits;
        this.kills = kills;
        this.blood = blood;
        this.damage = damage;
        this.speed = speed;
        this.uses = uses;
    }

    /** 銃は後ろにまとめて並べている */
    public boolean isGun() {
        return ordinal() >= GUN.ordinal();
    }

    public static Blade of(ItemStack stack) {
        for (Blade b : values()) {
            if (stack.is(b.item.get())) return b;
        }
        return null;
    }
}
