package com.sharkfin.bodymagic.blood;

import com.mojang.math.Transformation;
import com.sharkfin.bodymagic.mixin.DisplayInvoker;
import com.sharkfin.bodymagic.mixin.ItemDisplayInvoker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 血の立体。細長い箱(表示エンティティ)をつないで、液体の筋や刃を作る。毎tick begin → seg → end */
final class BloodShapes {
    private static final String TAG = "bodymagic_fx";
    private static final Set<UUID> LIVE = new HashSet<>();
    private final List<Display.ItemDisplay> parts = new ArrayList<>();
    private int used;

    /** ゲームが落ちた時などに残った立体は、読み込まれたら消す */
    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(TAG) && !LIVE.contains(entity.getUUID())) {
                level.getServer().execute(entity::discard);
            }
        });
    }

    void begin() {
        used = 0;
    }

    private final List<Item> items = new ArrayList<>();

    /** aからbまでの、太さwidthの血 */
    void seg(ServerLevel level, Vec3 a, Vec3 b, double width, Item blood) {
        Vec3 d = b.subtract(a);
        double length = d.length();
        if (length < 0.001 || width < 0.001) return;
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize());
        float w = (float) width;
        Vector3f offset = turn.transform(new Vector3f(0, 0, (float) length / 2));
        place(level, a, blood, new Transformation(offset, turn, new Vector3f(w, w, (float) length), new Quaternionf()));
    }

    /** 地面に平らに広がる血の跡 */
    void splat(ServerLevel level, Vec3 pos, double size, double turn) {
        size = Math.max(size, 0.001);
        place(level, pos, BloodItems.SPLAT, new Transformation(new Vector3f(), new Quaternionf().rotationY((float) turn),
                new Vector3f((float) size, 1, (float) size), new Quaternionf()));
    }

    /** 暗い所でも光って見える平らな1枚(斬撃の軌跡) */
    void sheet(ServerLevel level, Vec3 pos, Item item, Quaternionf turn, double scale) {
        int index = used;
        place(level, pos, item, new Transformation(new Vector3f(), turn,
                new Vector3f((float) scale, 1, (float) scale), new Quaternionf()));
        ((DisplayInvoker) parts.get(index)).bodymagic$brightness(Brightness.FULL_BRIGHT);
    }

    private void place(ServerLevel level, Vec3 pos, Item item, Transformation transformation) {
        boolean fresh = used >= parts.size();
        if (fresh) {
            Display.ItemDisplay created = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level);
            created.addTag(TAG);
            parts.add(created);
            items.add(null);
        }
        Display.ItemDisplay part = parts.get(used);
        // 同じ絵を毎回送り直さないように、変わった時だけ設定する
        if (items.get(used) != item) {
            items.set(used, item);
            ((ItemDisplayInvoker) part).bodymagic$item(new ItemStack(item));
        }
        used++;
        DisplayInvoker display = (DisplayInvoker) part;
        part.setPos(pos.x, pos.y, pos.z);
        display.bodymagic$duration(fresh ? 0 : 2);
        display.bodymagic$moveDuration(fresh ? 0 : 2);
        display.bodymagic$delay(0);
        display.bodymagic$transform(transformation);
        if (fresh) {
            LIVE.add(part.getUUID());
            level.addFreshEntity(part);
        }
    }

    /** このtickで使わなかった箱を消す */
    void end() {
        while (parts.size() > used) {
            Entity part = parts.removeLast();
            items.removeLast();
            LIVE.remove(part.getUUID());
            part.discard();
        }
    }

    void clear() {
        used = 0;
        end();
    }
}
