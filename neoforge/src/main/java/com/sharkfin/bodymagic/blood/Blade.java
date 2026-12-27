package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

/** 血の刃の型。並び順が解放の順番。解放には当てた回数・倒した数・使った血の3つ全部が必要 */
public enum Blade {
    //       id             名前          作る血ゲージ 当て 倒し 血   ダメージ 振る速さ
    SWORD("blood_blade", "血の刃", 10, 0, 0, 0, 3, -2.4F),
    DAGGER("blood_dagger", "短剣", 10, 0, 0, 0, 1, -1.6F),
    KATANA("blood_katana", "刀", 10, 30, 5, 50, 3, -2.2F),
    GREAT("blood_great", "大刀", 20, 100, 15, 150, 6, -3.0F),
    SAW("blood_saw", "ノコギリ", 20, 250, 40, 350, 4, -2.6F),
    CHAINSAW("blood_chainsaw", "チェーンソー", 30, 500, 80, 700, 4, -2.8F);

    public final String id;
    public final String label;
    public final int cost;
    public final int hits;
    public final int kills;
    public final int blood;
    public final int damage;
    public final float speed;
    public DeferredItem<Item> item;

    Blade(String id, String label, int cost, int hits, int kills, int blood, int damage, float speed) {
        this.id = id;
        this.label = label;
        this.cost = cost;
        this.hits = hits;
        this.kills = kills;
        this.blood = blood;
        this.damage = damage;
        this.speed = speed;
    }

    public static Blade of(ItemStack stack) {
        for (Blade b : values()) {
            if (stack.is(b.item.get())) return b;
        }
        return null;
    }
}
