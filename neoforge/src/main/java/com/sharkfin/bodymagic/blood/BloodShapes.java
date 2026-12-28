package com.sharkfin.bodymagic.blood;

import com.mojang.math.Transformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 血や影の立体。細長い箱(表示エンティティ)をつないで、液体の筋や刃を作る。毎tick begin → seg → end */
public final class BloodShapes {
    private static final String TAG = "bodymagic_fx";
    private static final Set<UUID> LIVE = new HashSet<>();
    private final List<Display.ItemDisplay> parts = new ArrayList<>();
    private int used;

    /** ゲームが落ちた時などに残った立体かどうか */
    static boolean leftover(Entity entity) {
        return entity.getTags().contains(TAG) && !LIVE.contains(entity.getUUID());
    }

    /** 指定すると、その人にしか見えない */
    private UUID only;

    public void only(UUID viewer) {
        only = viewer;
    }

    private static Display.ItemDisplay create(ServerLevel level, UUID viewer) {
        if (viewer == null) return new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level);
        return new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level) {
            @Override
            public boolean broadcastToPlayer(ServerPlayer player) {
                return player.getUUID().equals(viewer);
            }
        };
    }

    public void begin() {
        used = 0;
    }

    private final List<Item> items = new ArrayList<>();
    private final List<Transformation> last = new ArrayList<>();

    /** aからbまでの、太さwidthの血 */
    public void seg(ServerLevel level, Vec3 a, Vec3 b, double width, Item blood) {
        Vec3 d = b.subtract(a);
        double length = d.length();
        if (length < 0.001 || width < 0.001) return;
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize());
        float w = (float) width;
        // 液体の筋は両端を少し重ねて、ぶつ切りに見えないようにする
        if (blood != BloodRegistry.SPIKE.get() && blood != BloodRegistry.ICE.get()) {
            a = a.subtract(d.scale(0.18));
            length *= 1.36;
        }
        Vector3f offset = turn.transform(new Vector3f(0, 0, (float) length / 2));
        // 表示エンティティは絵を前後逆(180度)に描くので、打ち消して先端をbの側にする
        place(level, a, blood, new Transformation(offset, turn, new Vector3f(w, w, (float) length),
                new Quaternionf().rotationY((float) Math.PI)));
    }

    /** 地面に貼りつく、aからbまでの平たい筋 */
    public void flat(ServerLevel level, Vec3 a, Vec3 b, double width, Item item) {
        Vec3 d = b.subtract(a);
        double length = d.length();
        if (length < 0.001 || width < 0.001) return;
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize());
        a = a.subtract(d.scale(0.18));
        length *= 1.36;
        Vector3f offset = turn.transform(new Vector3f(0, 0, (float) length / 2));
        place(level, a, item, new Transformation(offset, turn, new Vector3f((float) width, 0.012F, (float) length),
                new Quaternionf().rotationY((float) Math.PI)));
    }

    /** 面の向きnormalに貼りつく、aからbまでの平たい筋。壁や天井にも使う */
    public void stick(ServerLevel level, Vec3 a, Vec3 b, Vec3 normal, double width, Item item) {
        Vec3 d = b.subtract(a);
        double length = d.length();
        if (length < 0.001 || width < 0.001) return;
        Vector3f z = new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize();
        Vector3f y = new Vector3f((float) normal.x, (float) normal.y, (float) normal.z);
        y.sub(new Vector3f(z).mul(y.dot(z)));
        if (y.lengthSquared() < 1.0E-4F) y.set(z.y, z.z, z.x);
        y.normalize();
        Vector3f x = new Vector3f(y).cross(z);
        Quaternionf turn = new Quaternionf().setFromNormalized(new Matrix3f(x, y, z));
        a = a.subtract(d.scale(0.18));
        length *= 1.36;
        Vector3f offset = turn.transform(new Vector3f(0, 0, (float) length / 2));
        place(level, a, item, new Transformation(offset, turn, new Vector3f((float) width, 0.012F, (float) length),
                new Quaternionf().rotationY((float) Math.PI)));
    }

    /**
     * 人の形の部品。fromからtoまでの、幅width・奥行きdepthの箱を、体の向きyawにそろえて置く。
     * 表示エンティティはanchorから動かさず、変形だけで動かすので、歩いても揺れない
     */
    public void limb(ServerLevel level, Vec3 anchor, Vec3 from, Vec3 to, double width, double depth, float yaw, Item item) {
        Vec3 d = to.subtract(from);
        double length = d.length();
        if (length < 0.001) return;
        Quaternionf facing = new Quaternionf().rotationY(-yaw);
        Vector3f local = new Quaternionf(facing).conjugate()
                .transform(new Vector3f((float) d.x, (float) d.y, (float) d.z)).normalize();
        Quaternionf turn = new Quaternionf(facing).mul(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), local));
        Vector3f offset = turn.transform(new Vector3f(0, 0, (float) length / 2))
                .add((float) (from.x - anchor.x), (float) (from.y - anchor.y), (float) (from.z - anchor.z));
        place(level, anchor, item, new Transformation(offset, turn, new Vector3f((float) width, (float) depth, (float) length),
                new Quaternionf().rotationY((float) Math.PI)));
    }

    /** anchorから動かさずに、posの地面に平らな丸い形を置く */
    public void mark(ServerLevel level, Vec3 anchor, Vec3 pos, double size, Item item) {
        place(level, anchor, item, new Transformation(
                new Vector3f((float) (pos.x - anchor.x), (float) (pos.y - anchor.y), (float) (pos.z - anchor.z)),
                new Quaternionf(), new Vector3f((float) size, 1, (float) size), new Quaternionf()));
    }

    /** 地面に平らに置く丸い形 */
    public void flatMark(ServerLevel level, Vec3 pos, double size, double turn, Item item) {
        place(level, pos, item, new Transformation(new Vector3f(), new Quaternionf().rotationY((float) turn),
                new Vector3f((float) size, 1, (float) size), new Quaternionf()));
    }

    /** 決まった形を、向きと大きさを指定して置く */
    void shape(ServerLevel level, Vec3 pos, Quaternionf turn, float size, Item item) {
        place(level, pos, item, new Transformation(new Vector3f(), turn, new Vector3f(size, size, size), new Quaternionf()));
    }

    /** 地面に平らに広がる血の跡 */
    void splat(ServerLevel level, Vec3 pos, double size, double turn) {
        size = Math.max(size, 0.001);
        place(level, pos, BloodRegistry.SPLAT.get(), new Transformation(new Vector3f(), new Quaternionf().rotationY((float) turn),
                new Vector3f((float) size, 1, (float) size), new Quaternionf()));
    }

    private void place(ServerLevel level, Vec3 pos, Item item, Transformation transformation) {
        boolean fresh = used >= parts.size();
        if (fresh) {
            Display.ItemDisplay created = create(level, only);
            created.addTag(TAG);
            parts.add(created);
            items.add(null);
        }
        Display.ItemDisplay part = parts.get(used);
        // 同じ絵を毎回送り直さないように、変わった時だけ設定する
        if (items.get(used) != item) {
            items.set(used, item);
            part.setItemStack(new ItemStack(item));
        }
        // 形も場所も前と同じなら何も送らない。送り直すと動いて見えることがある
        if (!fresh && pos.equals(part.position()) && transformation.equals(last.get(used))) {
            used++;
            return;
        }
        if (fresh) last.add(transformation);
        else last.set(used, transformation);
        used++;
        part.setPos(pos.x, pos.y, pos.z);
        part.setTransformationInterpolationDuration(fresh ? 0 : 2);
        part.setPosRotInterpolationDuration(fresh ? 0 : 2);
        part.setTransformationInterpolationDelay(0);
        part.setTransformation(transformation);
        if (fresh) {
            LIVE.add(part.getUUID());
            level.addFreshEntity(part);
        }
    }

    /** このtickで使わなかった箱を消す */
    public void end() {
        while (parts.size() > used) {
            Entity part = parts.removeLast();
            items.removeLast();
            last.removeLast();
            LIVE.remove(part.getUUID());
            part.discard();
        }
    }

    public void clear() {
        used = 0;
        end();
    }
}
