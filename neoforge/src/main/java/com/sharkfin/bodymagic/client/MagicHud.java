package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Moves;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.shadow.ShadowStyle;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 技の一覧、狙っている相手の目印、切り替えた時の大きな文字 */
final class MagicHud {
    private static final int BLOOD_COLOR = 0xFF6070;
    private static final int SHADOW_COLOR = 0xB490F0;
    private static final int HAIR_COLOR = 0xD8A860;
    private static final int VOICE_COLOR = 0x60E0D0;
    /** 魔法の番号の順 */
    private static final int[] COLORS = {0xFF6070, 0xB490F0, 0xD8A860, 0x60E0D0, 0xE8C040, 0x60A8FF};
    private static final int OFF_COLOR = 0x6A6672;

    /** 切り替えた時の文字を出し終わる時間(ミリ秒) */
    private static long bannerUntil;
    private static int bannerMagic;

    static void switched(int magic) {
        bannerMagic = magic;
        bannerUntil = System.currentTimeMillis() + 1400;
    }

    private static String key(KeyMapping mapping) {
        return mapping.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
    }

    /** ゲージの左に、今の魔法の技とキーを並べる。使えない技は灰色 */
    private static void line(GuiGraphics g, Minecraft mc, int row, KeyMapping mapping, String text, boolean usable, int color) {
        String full = text + " " + key(mapping);
        int right = g.guiWidth() / 2 - 91 - 48;
        int y = g.guiHeight() - 40 + row * 10;
        int x = Math.max(2, right - mc.font.width(full));
        g.fill(x - 2, y - 1, x + mc.font.width(full) + 2, y + 9, 0x90000000);
        g.drawString(mc.font, full, x, y, usable ? color : OFF_COLOR);
    }

    /** 型のある魔法の技の一覧 */
    private static void typed(GuiGraphics g, Minecraft mc, boolean creative) {
        int magic = BodyMagicClient.magic;
        Moves.Type type = Moves.of(magic)[Math.floorMod(BodyMagicClient.form, 2)];
        boolean hair = magic == Magic.HAIR;
        boolean voice = magic == Magic.VOICE;
        int color = COLORS[magic];
        int have = hair ? BodyMagicClient.hair : voice ? BodyMagicClient.throat : BodyMagicClient.meter;
        // 声がかれた・目がかすんだ
        boolean hoarse = voice ? (BodyMagicClient.voiceState & 1) != 0 : magic == Magic.EYE && (BodyMagicClient.meterState & 1) != 0;
        boolean numb = voice && (BodyMagicClient.voiceState & 2) != 0;
        int out = hair ? BodyMagicClient.hairOut : 0;
        KeyMapping[] keys = {BodyMagicClient.WEAPON, BodyMagicClient.WEAPON, BodyMagicClient.TRAP, BodyMagicClient.DETONATE};
        for (int slot = 0; slot < 4; slot++) {
            Moves.Move move = type.moves()[slot];
            String name = move.name();
            boolean back = false;
            // 出している物は「解く」「戻す」に変える
            if (hair && BodyMagicClient.form == 0 && slot == 0 && (out & 1) != 0) {
                name = "解く";
                back = true;
            }
            if (hair && BodyMagicClient.form == 1 && slot == 0 && (out & 4) != 0) {
                name = "刃を解く";
                back = true;
            }
            if (hair && BodyMagicClient.form == 1 && slot == 3 && (out & 2) != 0) {
                name = "盾を戻す";
                back = true;
            }
            if (magic == Magic.EYE && BodyMagicClient.form == 1) {
                if (slot == 0 && (BodyMagicClient.meterState & 2) != 0) {
                    name = "透視をやめる";
                    back = true;
                }
                if (slot == 3 && (BodyMagicClient.meterState & 4) != 0) {
                    name = "遠見を戻す";
                    back = true;
                }
            }
            boolean usable = back || (move.hand() ? !numb : creative || !hoarse && have >= move.cost());
            if (slot == 1) status(g, mc, -10, name + " しゃがみ+" + key(keys[1]) + "  ", usable ? color : OFF_COLOR);
            else line(g, mc, slot == 0 ? 1 : slot, keys[slot], name, usable, color);
        }
        status(g, mc, 0, numb ? "体がしびれた  " : type.name() + "  ", numb ? 0xFF9060 : color);
    }

    static void draw(GuiGraphics g, Minecraft mc) {
        if (mc.player.isSpectator()) return;
        boolean creative = mc.player.isCreative();
        if (BodyMagicClient.magic == Magic.SHADOW) {
            var s = BodyMagicClient.shadow;
            boolean diving = s.held() >= 100;
            int binds = s.held() / 10;
            int clones = s.held() % 10;
            boolean dark = s.light() <= 7;
            light(g, mc, s.light());
            var style = BodyMagicClient.style;
            Long until = BodyMagicClient.AURAS.get(mc.player.getId());
            boolean wearing = until != null && until > System.currentTimeMillis();
            // 右のゲージの「影」の字に重ならないように、末尾に余白を入れる
            status(g, mc, 0, style.side() + "・" + style.label + "  ", SHADOW_COLOR);
            // 自分の型の技(V)。オンの間は「解除」
            switch (style) {
                case BIND -> line(g, mc, 1, BodyMagicClient.WEAPON, "縛る",
                        binds > 0 || s.free() >= ShadowStyle.BIND_COST, SHADOW_COLOR);
                case NINJA -> line(g, mc, 1, BodyMagicClient.WEAPON, clones > 0 ? "分身解除" : "分身",
                        clones > 0 || s.free() >= ShadowStyle.CLONE_COST, SHADOW_COLOR);
                case ASSASSIN -> line(g, mc, 1, BodyMagicClient.WEAPON, diving ? "潜り解除" : "潜る",
                        diving || dark && s.free() >= 100, SHADOW_COLOR);
                case BEAST -> line(g, mc, 1, BodyMagicClient.WEAPON, wearing ? "纏い解除" : "纏う",
                        wearing || s.free() >= ShadowStyle.AURA_COST, SHADOW_COLOR);
                case EATER -> line(g, mc, 1, BodyMagicClient.WEAPON, s.cooldown() > 0 ? "口を閉じる" : "影の口",
                        s.cooldown() > 0 || s.free() >= ShadowStyle.MAW_COST, SHADOW_COLOR);
            }
            // 系統の共通技
            if (style.inner) line(g, mc, 2, BodyMagicClient.STORE, "しまう", true, SHADOW_COLOR);
            else line(g, mc, 2, BodyMagicClient.SPEAR, "槍", s.free() >= 30, SHADOW_COLOR);
            stored(g, mc);
            if (wearing) g.drawCenteredString(mc.font, "影纏い中", g.guiWidth() / 2, g.guiHeight() - 59, SHADOW_COLOR);
            if (style == ShadowStyle.BIND) target(g, mc, dark, binds, s.free());
        } else if (Moves.of(BodyMagicClient.magic) != null) {
            typed(g, mc, creative);
        } else {
            var a = BodyMagicClient.arsenal;
            Blade blade = Blade.values()[Math.floorMod(a.selected(), Blade.values().length)];
            int blood = BodyMagicClient.blood;
            int kind = BodyMagicClient.kind;
            // 選び直せるのは刃と温度だけ
            if (kind < 3) status(g, mc, -20, "選ぶ しゃがみ+" + key(BodyMagicClient.WEAPON) + "  ", BLOOD_COLOR);
            status(g, mc, -10, (BodyMagicClient.changing ? "変血" : "硬血") + "   ", BLOOD_COLOR);
            if (kind == 3) {
                status(g, mc, 0, "爆", 0xFFA050);
                line(g, mc, 1, BodyMagicClient.WEAPON, "爆血を飛ばす", creative || blood >= 8, BLOOD_COLOR);
                line(g, mc, 2, BodyMagicClient.TRAP, "爆血だまり", creative || blood >= 15, BLOOD_COLOR);
                line(g, mc, 3, BodyMagicClient.DETONATE, "起爆", creative || blood >= 5, BLOOD_COLOR);
                return;
            }
            if (kind == 1) {
                boolean cold = BodyMagicClient.cold;
                status(g, mc, 0, "温度: " + (cold ? "冷" : "熱"), cold ? 0xA8C8FF : 0xFFA050);
                line(g, mc, 1, BodyMagicClient.WEAPON, cold ? "冷血を飛ばす" : "熱血を飛ばす", creative || blood >= 8, BLOOD_COLOR);
                line(g, mc, 2, BodyMagicClient.TRAP, cold ? "冷たい血だまり" : "熱い血だまり", creative || blood >= 15, BLOOD_COLOR);
                line(g, mc, 3, BodyMagicClient.DETONATE, cold ? "一気に冷やす" : "一気に熱する", creative || blood >= 10, BLOOD_COLOR);
                return;
            }
            // 長い名前はゲージに重なるので縮める
            String name = kind == 2 ? blade.label.substring(2) : blade.label;
            status(g, mc, 0, "次: " + (blade == Blade.ROCKET ? "ロケラン" : name), BLOOD_COLOR);
            line(g, mc, 1, BodyMagicClient.WEAPON, kind == 2 ? "銃" : "刃", creative || blood >= blade.cost, BLOOD_COLOR);
            line(g, mc, 2, BodyMagicClient.DETONATE, "起爆", creative || blood >= 10, BLOOD_COLOR);
        }
    }

    /** ホットバーの右に、影にしまっている物を並べる。左の物から出てくる */
    private static void stored(GuiGraphics g, Minecraft mc) {
        var items = BodyMagicClient.stored;
        int x = g.guiWidth() / 2 + 91 + 36;
        int y = g.guiHeight() - 20;
        for (int i = 0; i < items.size(); i++) {
            g.fill(x + i * 19 - 1, y - 1, x + i * 19 + 17, y + 17, 0xB0140C22);
            g.renderOutline(x + i * 19 - 1, y - 1, 18, 18, i == 0 ? 0xFF9A70E0 : 0xFF3C2C5A);
            g.renderItem(items.get(i), x + i * 19, y);
            g.renderItemDecorations(mc.font, items.get(i), x + i * 19, y);
        }
    }

    /** 明るさのゲージ。キーの一覧とは離して出す。線より左なら暗い */
    private static void light(GuiGraphics g, Minecraft mc, int level) {
        boolean dark = level <= 7;
        int right = g.guiWidth() / 2 - 91 - 48;
        int x = Math.max(2, right - 62);
        int y = g.guiHeight() - 104;
        g.fill(x - 3, y - 3, x + 65, y + 19, 0x90000000);
        g.drawString(mc.font, "明るさ", x, y, 0xD8CCB0);
        String state = dark ? "暗い" : "明るい";
        g.drawString(mc.font, state, x + 62 - mc.font.width(state), y, dark ? SHADOW_COLOR : 0xFFD060);
        g.fill(x, y + 11, x + 62, y + 16, 0xFF1C1626);
        g.fill(x + 1, y + 12, x + 1 + level * 4, y + 15, dark ? 0xFF8A60D8 : 0xFFFFC840);
        // 暗いと明るいの境目
        g.fill(x + 32, y + 9, x + 33, y + 18, 0xFFD8CCB0);
    }

    private static void status(GuiGraphics g, Minecraft mc, int lift, String text, int color) {
        int right = g.guiWidth() / 2 - 91 - 48;
        int y = g.guiHeight() - 40 + lift;
        int x = Math.max(2, right - mc.font.width(text));
        g.fill(x - 2, y - 1, x + mc.font.width(text) + 2, y + 9, 0x90000000);
        g.drawString(mc.font, text, x, y, color);
    }

    /** 影で縛れる相手を狙っている時は、照準の周りに目印を出す */
    private static void target(GuiGraphics g, Minecraft mc, boolean dark, int binds, int free) {
        if (!mc.options.getCameraType().isFirstPerson() && mc.options.getCameraType().isMirrored()) return;
        Vec3 eye = mc.player.getEyePosition();
        double range = dark ? 16 : 8;
        Vec3 end = eye.add(mc.player.getLookAngle().scale(range));
        BlockHitResult wall = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        boolean found = false;
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(range))) {
            if (e == mc.player || !e.isAlive() || e instanceof ArmorStand || e.isSpectator()) continue;
            if (e instanceof Player other && other.isCreative()) continue;
            if (e.getBoundingBox().inflate(0.5).clip(eye, end).isPresent()) {
                found = true;
                break;
            }
        }
        if (!found) return;
        boolean can = free >= ShadowStyle.BIND_COST && (dark || binds == 0);
        int color = can ? 0xFFB490F0 : 0xFF6A6672;
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                g.fill(cx + sx * 9, cy + sy * 9, cx + sx * 4, cy + sy * 9 - sy, color);
                g.fill(cx + sx * 9, cy + sy * 9, cx + sx * 9 - sx, cy + sy * 4, color);
            }
        }
        if (can) g.drawCenteredString(mc.font, "縛れる", cx, cy + 12, SHADOW_COLOR);
    }

    static void banner(GuiGraphics g, Minecraft mc) {
        long left = bannerUntil - System.currentTimeMillis();
        if (left <= 0) return;
        int which = bannerMagic;
        int alpha = (int) Math.min(255, left / 2);
        if (alpha < 8) return;
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() / 4;
        int line = new int[]{0xD8283C, 0x9A70E0, 0xA87444, 0x38B0A4, 0xB89020, 0x3878C0}[which];
        int width = (int) Math.min(70, (1400 - left) / 3);
        g.fill(cx - width, y + 20, cx + width, y + 21, alpha << 24 | line);
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(2, 2, 1);
        g.drawCenteredString(mc.font, new String[]{"血魔法", "影魔法", "髪魔法", "音魔法", "目魔法", "水魔法"}[which], 0, 0,
                alpha << 24 | COLORS[which]);
        g.pose().popPose();
    }

    /** 影に潜っている間、画面の端を暗くする */
    static void depth(GuiGraphics g) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        g.fill(0, 0, w, h, 0x50100820);
        g.fillGradient(0, 0, w, h / 3, 0xE0080410, 0x00080410);
        g.fillGradient(0, h - h / 3, w, h, 0x00080410, 0xE0080410);
    }
}
