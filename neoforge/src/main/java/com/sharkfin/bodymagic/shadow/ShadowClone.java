package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.blood.BloodSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

/** 影分身。宙返りや側転で敵のまわりを跳び回りながら、殴る蹴るで戦う */
final class ShadowClone {
    private static final int HITS = 5;
    private static final double RUN = 0.38;
    // ShadowCloneEntity.MOVES と同じ順番
    private static final int RISE = 0, READY = 1, DASH = 2, LEAP = 3, BACKFLIP = 4, CARTWHEEL = 5, OVER = 6, KICK = 7, STRIKE = 8;
    /** 敵がいる時の技の順番 */
    private static final int[] COMBO = {STRIKE, KICK, BACKFLIP, LEAP, STRIKE, OVER, CARTWHEEL, KICK};

    final Set<UUID> lured = new HashSet<>();
    final ServerLevel level;
    Vec3 pos;
    private final ShadowCloneEntity body;
    private float yaw;
    private int age;
    private final float power;
    private int hits;
    private int move = RISE;
    private int time;
    private int length = 12;
    private int combo;
    private Vec3 from;
    private Vec3 to;
    private double height;
    /** 回り込む道。今向かっている点が path の stepAt 番目 */
    private List<Vec3> path = List.of();
    private int stepAt;
    private int planned = -100;
    /** 壁の向こうにいるが、道がある敵 */
    private Mob hidden;

    /** 何体目か。出る場所が重ならないようにする */
    private final int slot;

    ShadowClone(ServerPlayer owner, float power, int slot) {
        this.slot = slot;
        this.power = power;
        level = owner.serverLevel();
        yaw = owner.getYRot();
        pos = place(owner);
        from = pos;
        to = pos;
        body = new ShadowCloneEntity(ShadowRegistry.CLONE.get(), level);
        body.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        body.play(RISE);
        level.addFreshEntity(body);
        ShadowShards.burst(level, pos.add(0, 0.2, 0), 14);
    }

    /** 自分と重ならないように、前、左右の順に空いている所を探す */
    private Vec3 place(ServerPlayer owner) {
        Vec3 front = Vec3.directionFromRotation(0, owner.getYRot());
        Vec3 side = Vec3.directionFromRotation(0, owner.getYRot() + 90);
        Vec3[] offsets = {front.scale(1.6), side.scale(1.4), side.scale(-1.4), front.scale(-1.4)};
        for (int i = 0; i < offsets.length; i++) {
            Vec3 offset = offsets[(i + slot) % offsets.length];
            if (level.noCollision(owner.getBoundingBox().move(offset))) return owner.position().add(offset);
        }
        return owner.position();
    }

    /** 消える時は true */
    boolean tick(ServerPlayer owner) {
        age++;
        if (hits >= HITS || owner.level() != level || body.isRemoved()) return true;
        Mob nearest = nearest(owner);
        // 時間切れがないので、置いていかれたら持ち主の所へ移る
        if (nearest == null && pos.distanceToSqr(owner.position()) > 12 * 12) {
            ShadowShards.burst(level, pos.add(0, 0.9, 0), 12);
            pos = from = to = place(owner);
            path = List.of();
            ShadowShards.burst(level, pos.add(0, 0.2, 0), 14);
        }
        act(nearest);
        attack(owner, nearest);
        body.setPos(pos.x, pos.y, pos.z);
        body.setYRot(yaw);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(12, 5, 12))) {
            if (!(mob instanceof Enemy) && mob.getTarget() != owner) continue;
            lured.add(mob.getUUID());
            mob.setTarget(null);
            mob.getLookControl().setLookAt(pos.x, pos.y + 1.5, pos.z);
            if (age % 10 == 1) mob.getNavigation().moveTo(pos.x, pos.y, pos.z, 1.0);
            if (age % 20 == 0 && mob.position().distanceToSqr(pos) < 3.2) {
                mob.swing(InteractionHand.MAIN_HAND);
                hits++;
                ShadowShards.burst(level, pos.add(0, 1.1, 0), 8);
                sound(BloodSounds.SHADOW_HIT.get(), 1.2F, 1.0F);
            }
        }
        return false;
    }

    /** 技の当たる瞬間に、近くの敵へダメージを入れる。倒した敵は持ち主の手柄になる */
    private void attack(ServerPlayer owner, Mob target) {
        if (target == null || flat(target) > target.getBbWidth() / 2 + 1.9 || Math.abs(target.getY() - pos.y) > 3.5) return;
        float damage = switch (move) {
            case STRIKE -> time == 3 || time == 7 ? 3 : time == 12 ? 4 : 0;
            case KICK -> time == 6 ? 6 : 0;
            case LEAP -> time == 11 ? 5 : 0;
            case OVER -> time == 8 ? 5 : 0;
            default -> 0;
        };
        if (damage == 0 || !sees(target)) return;
        // 続けて当たるように、直前の無敵時間を消す
        target.invulnerableTime = 0;
        if (!target.hurt(level.damageSources().mobProjectile(body, owner), damage * power)) return;
        ShadowShards.burst(level, target.position().add(0, target.getBbHeight() * 0.65, 0), 6);
        sound(damage >= 4 ? BloodSounds.SHADOW_SMASH.get() : BloodSounds.SHADOW_HIT.get(), 1.0F, 1.0F);
    }

    /** 見えている一番近い敵。いなければ、壁を回り込んで行ける敵 */
    private Mob nearest(ServerPlayer owner) {
        Mob nearest = null;
        List<Mob> unseen = new ArrayList<>();
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(12, 4, 12))) {
            if (!hostile(mob, owner)) continue;
            if (!sees(mob)) unseen.add(mob);
            else if (nearest == null || mob.position().distanceToSqr(pos) < nearest.position().distanceToSqr(pos)) nearest = mob;
        }
        if (nearest != null) {
            hidden = null;
            return nearest;
        }
        if (hidden != null && hidden.isAlive() && hidden.position().distanceToSqr(pos) < 400) return hidden;
        hidden = null;
        // 道探しは重いので、少し間をあけて近い順に3体まで
        if (age % 10 != 0) return null;
        unseen.sort(Comparator.comparingDouble(mob -> mob.position().distanceToSqr(pos)));
        for (Mob mob : unseen.subList(0, Math.min(3, unseen.size()))) {
            if (plan(mob)) return hidden = mob;
        }
        return null;
    }

    private boolean hostile(Mob mob, ServerPlayer owner) {
        return mob.isAlive() && (mob instanceof Enemy || mob.getTarget() == owner);
    }

    /** 見えていて、まっすぐ歩いて行ける */
    private boolean direct(Mob mob) {
        if (!sees(mob)) return false;
        Vec3 d = mob.position().subtract(pos);
        double far = d.horizontalDistance() - mob.getBbWidth() / 2 - 0.6;
        Vec3 dir = new Vec3(d.x, 0, d.z).normalize();
        Vec3 at = pos;
        for (double walked = 0.4; walked < far; walked += 0.4) {
            at = ground(new Vec3(pos.x + dir.x * walked, at.y, pos.z + dir.z * walked));
            if (at == null) return false;
        }
        return true;
    }

    private record Node(BlockPos cell, Vec3 at, Node parent, double cost, double total) {
    }

    /** ブロックのマスを調べて、敵の近くまでの道を作る(A*)。見つからなければ false */
    private boolean plan(Mob target) {
        planned = age;
        path = List.of();
        stepAt = 0;
        Vec3 goal = target.position();
        BlockPos first = BlockPos.containing(pos.x, pos.y + 0.3, pos.z);
        PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(Node::total));
        Map<BlockPos, Double> best = new HashMap<>();
        queue.add(new Node(first, pos, null, 0, pos.distanceTo(goal)));
        best.put(first, 0.0);
        for (int looked = 0; looked < 900 && !queue.isEmpty(); looked++) {
            Node node = queue.poll();
            if (node.cost > best.get(node.cell)) continue;
            Vec3 d = goal.subtract(node.at);
            if (d.horizontalDistance() < 1.8 && Math.abs(d.y) < 1.6) {
                List<Vec3> found = new ArrayList<>();
                for (Node n = node; n.parent != null; n = n.parent) found.add(n.at);
                Collections.reverse(found);
                path = found;
                return !found.isEmpty();
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    Vec3 next = cellGround(node, dx, dz);
                    if (next == null) continue;
                    // 斜めは、角に引っかからないように両隣も空いている時だけ
                    if (dx != 0 && dz != 0 && (cellGround(node, dx, 0) == null || cellGround(node, 0, dz) == null)) continue;
                    BlockPos cell = BlockPos.containing(next.x, next.y + 0.3, next.z);
                    double cost = node.cost + (dx != 0 && dz != 0 ? 1.414 : 1) + Math.abs(next.y - node.at.y);
                    if (Math.abs(cell.getX() - first.getX()) > 24 || Math.abs(cell.getZ() - first.getZ()) > 24) continue;
                    if (cost >= best.getOrDefault(cell, Double.MAX_VALUE)) continue;
                    best.put(cell, cost);
                    queue.add(new Node(cell, next, node, cost, cost + next.distanceTo(goal)));
                }
            }
        }
        return false;
    }

    private Vec3 cellGround(Node node, int dx, int dz) {
        return ground(new Vec3(node.cell.getX() + dx + 0.5, node.at.y, node.cell.getZ() + dz + 0.5));
    }

    /** 作った道を1歩進む。道がなければ false */
    private boolean follow(Mob target) {
        // 敵が動くので、ときどき作り直す
        if ((stepAt >= path.size() || age - planned >= 20) && (age - planned < 5 || !plan(target))) return false;
        double left = RUN;
        while (left > 0.001 && stepAt < path.size()) {
            Vec3 goal = path.get(stepAt);
            Vec3 d = new Vec3(goal.x - pos.x, 0, goal.z - pos.z);
            double far = d.length();
            if (far <= left) {
                pos = goal;
                stepAt++;
                left -= far;
                continue;
            }
            Vec3 at = ground(pos.add(d.scale(left / far)));
            pos = at != null ? at : goal;
            yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            left = 0;
        }
        return true;
    }

    private boolean sees(Mob mob) {
        Vec3 eye = pos.add(0, 1.2, 0);
        Vec3 at = mob.position().add(0, mob.getBbHeight() * 0.6, 0);
        return level.clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, body))
                .getType() == HitResult.Type.MISS;
    }

    private void act(Mob target) {
        time++;
        if (move == DASH) {
            boolean straight = target != null && direct(target);
            if (target == null || straight && flat(target) < 3.8) next(target);
            else if (straight) {
                face(target);
                // どこへも進めない時は、足踏みしないで構えて待つ
                if (!run()) start(READY, 20, pos, 0);
            } else if (!follow(target)) {
                start(READY, 10, pos, 0);
            }
            return;
        }
        if (move != RISE && move != READY) {
            double t = Math.min(1, time / (double) length);
            // 技の初めと終わりは地面で踏ん張るので、その間だけ移動する
            double m = Math.max(0, Math.min(1, (t - 0.12) / 0.72));
            Vec3 at = from.lerp(to, m).add(0, height * 4 * m * (1 - m), 0);
            if (open(at)) pos = at;
            else step(new Vec3(pos.x, at.y, pos.z));
            if (time == (int) (length * 0.85)) {
                ShadowShards.burst(level, pos.add(0, 0.15, 0), 6);
                sound(BloodSounds.SHADOW_STEP.get(), 1.2F, 1.0F);
            }
        } else if (target != null) {
            face(target);
        }
        if (time >= length) next(target);
    }

    /** 次の技を決める */
    private void next(Mob target) {
        if (target == null) {
            // 敵がいなければ、立ち上がって宙返りと側転を1回ずつ見せてから構える
            int show = combo++;
            if (show == 0) start(BACKFLIP, 14, pos.add(forward().scale(-1.6)), 1.3);
            else if (show == 1) start(CARTWHEEL, 14, pos.add(side().scale(1.8)), 0.15);
            else start(READY, 20, pos, 0);
            return;
        }
        face(target);
        double far = flat(target);
        // まっすぐ行けない時は、回り込んで走る
        if (!direct(target)) {
            start(DASH, 20, pos, 0);
            return;
        }
        Vec3 toward = forward();
        Vec3 there = target.position();
        if (far > 7) {
            start(DASH, 20, pos, 0);
        } else if (far > 3.8) {
            start(LEAP, 14, there.subtract(toward.scale(1.4)), 1.5);
        } else {
            switch (COMBO[combo++ % COMBO.length]) {
                case STRIKE -> start(STRIKE, 15, there.subtract(toward.scale(1.1)), 0);
                case KICK -> start(KICK, 12, there.subtract(toward.scale(1.2)), 0.6);
                case BACKFLIP -> start(BACKFLIP, 12, pos.subtract(toward.scale(2.0)), 1.4);
                case LEAP -> start(LEAP, 14, there.subtract(toward.scale(1.2)), 1.6);
                case CARTWHEEL -> start(CARTWHEEL, 12, pos.add(side().scale(combo % 2 == 0 ? 2.0 : -2.0)), 0.15);
                default -> start(OVER, 16, there.add(toward.scale(1.5)), target.getBbHeight() + 1.0);
            }
        }
    }

    private void start(int m, int ticks, Vec3 goal, double up) {
        move = m;
        time = 0;
        length = ticks;
        from = pos;
        height = up;
        // 壁や崖の先へは行かない
        to = pos;
        // 手前から順に調べて、壁に当たったらその手前で止まる
        for (int i = 1; i <= 8; i++) {
            Vec3 at = ground(pos.lerp(new Vec3(goal.x, pos.y, goal.z), i / 8.0));
            if (at == null) break;
            to = at;
        }
        body.play(m);
        if (m == LEAP || m == BACKFLIP || m == OVER || m == KICK) {
            ShadowShards.burst(level, pos.add(0, 0.15, 0), 6);
            sound(BloodSounds.SHADOW_SWING.get(), 0.9F, m == KICK ? 0.85F : 1.1F);
        }
    }

    /** その場所の足元の地面。立てなければ null */
    private Vec3 ground(Vec3 at) {
        Vec3 high = at.add(0, 1.05, 0);
        if (!open(high)) return null;
        for (int i = 0; i < 16; i++) {
            Vec3 low = high.add(0, -0.25, 0);
            if (!open(low)) return high;
            high = low;
        }
        return null;
    }

    /** 走る時の1歩。1段までは上り、壁は通らず、下へは落ちる */
    private void step(Vec3 next) {
        if (open(next)) pos = next;
        else if (open(next.add(0, 1, 0))) pos = next.add(0, 1, 0);
        if (move == DASH && open(pos.add(0, -0.25, 0))) pos = pos.add(0, -0.25, 0);
    }

    /** 正面へ走る。ふさがっていれば、斜めや横へよける */
    private boolean run() {
        for (int turn : new int[]{0, 45, -45, 90, -90}) {
            Vec3 before = pos;
            step(pos.add(Vec3.directionFromRotation(0, yaw + turn).scale(RUN)));
            if (pos.distanceToSqr(before) > 0.01) return true;
        }
        return false;
    }

    private double flat(Mob target) {
        return target.position().subtract(pos).horizontalDistance();
    }

    private void face(Mob target) {
        Vec3 d = target.position().subtract(pos);
        // 敵の真上や重なっている時は、向きを変えない(くるくる回らないように)
        if (d.horizontalDistanceSqr() > 0.2) yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    private Vec3 forward() {
        return Vec3.directionFromRotation(0, yaw);
    }

    private Vec3 side() {
        return Vec3.directionFromRotation(0, yaw + 90);
    }

    private boolean open(Vec3 at) {
        return level.noCollision(new AABB(at.x - 0.28, at.y, at.z - 0.28, at.x + 0.28, at.y + 1.8, at.z + 0.28));
    }

    private void sound(SoundEvent event, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, event, SoundSource.PLAYERS, volume, pitch);
    }

    int id() {
        return body.getId();
    }

    void remove() {
        body.discard();
    }

    void shatter() {
        remove();
        ShadowShards.burst(level, pos.add(0, 0.9, 0), 26);
        sound(BloodSounds.SHADOW_BREAK.get(), 1.4F, 1.0F);
    }
}
