package com.sharkfin.bodymagic.blood;

import com.mojang.math.Transformation;
import com.sharkfin.bodymagic.mixin.BlockDisplayInvoker;
import com.sharkfin.bodymagic.mixin.DisplayInvoker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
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
    private final List<Display.BlockDisplay> parts = new ArrayList<>();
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

    /** aからbまでの、太さwidthの箱 */
    void seg(ServerLevel level, Vec3 a, Vec3 b, double width, BlockState block) {
        Vec3 d = b.subtract(a);
        double length = d.length();
        if (length < 0.001 || width < 0.001) return;
        Display.BlockDisplay part;
        boolean fresh = used >= parts.size();
        if (fresh) {
            part = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
            part.addTag(TAG);
            parts.add(part);
        } else {
            part = parts.get(used);
        }
        used++;
        DisplayInvoker display = (DisplayInvoker) part;
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize());
        float w = (float) width;
        Vector3f offset = turn.transform(new Vector3f(-w / 2, -w / 2, 0));
        part.setPos(a.x, a.y, a.z);
        ((BlockDisplayInvoker) part).bodymagic$block(block);
        display.bodymagic$duration(fresh ? 0 : 2);
        display.bodymagic$moveDuration(fresh ? 0 : 2);
        display.bodymagic$delay(0);
        display.bodymagic$transform(new Transformation(offset, turn, new Vector3f(w, w, (float) length), new Quaternionf()));
        if (fresh) {
            LIVE.add(part.getUUID());
            level.addFreshEntity(part);
        }
    }

    /** このtickで使わなかった箱を消す */
    void end() {
        while (parts.size() > used) {
            Entity part = parts.removeLast();
            LIVE.remove(part.getUUID());
            part.discard();
        }
    }

    void clear() {
        used = 0;
        end();
    }
}
