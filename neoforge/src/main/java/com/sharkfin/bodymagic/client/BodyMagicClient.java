package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.shadow.ShadowArt;
import com.sharkfin.bodymagic.shadow.ShadowRegistry;
import com.sharkfin.bodymagic.shadow.ShadowStyle;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.Gauge;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import java.util.HashMap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

public final class BodyMagicClient {
    /** Rはエピックファイトの戦闘モード切り替えなので、Vにする */
    static final KeyMapping WEAPON = new KeyMapping("key.bodymagic.weapon", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V, "key.category.bodymagic.blood");
    static final KeyMapping TRAP = new KeyMapping("key.bodymagic.trap", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Z, "key.category.bodymagic.blood");
    static final KeyMapping DETONATE = new KeyMapping("key.bodymagic.detonate", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_X, "key.category.bodymagic.blood");
    static final KeyMapping GUIDE = new KeyMapping("key.bodymagic.guide", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, "key.category.bodymagic.blood");
    static final KeyMapping STORE = new KeyMapping("key.bodymagic.store", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_C, "key.category.bodymagic.blood");
    static final KeyMapping SPEAR = new KeyMapping("key.bodymagic.spear", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_N, "key.category.bodymagic.blood");

    public static void openMenu() {
        Minecraft.getInstance().setScreen(new MenuScreen());
    }

    /** 影を纏っている人と、その終わりの時刻 */
    static final Map<Integer, Long> AURAS = new HashMap<>();

    public static void aura(int entityId, int ticks) {
        if (ticks <= 0) AURAS.remove(entityId);
        else AURAS.put(entityId, System.currentTimeMillis() + ticks * 50L);
    }

    /** 血の系統と温度 */
    static boolean changing;
    /** 0: 刃、1: 温度、2: 銃、3: 爆 */
    static int kind;
    static boolean cold;

    public static void kind(int lineage, int temperature) {
        kind = lineage;
        changing = lineage % 2 == 1;
        cold = temperature == 1;
    }

    static ShadowStyle style = ShadowStyle.BIND;

    public static void style(int value) {
        style = ShadowStyle.of(value);
    }

    /** 影にしまっている物 */
    static List<ItemStack> stored = List.of();

    public static void stored(List<ItemStack> items) {
        stored = items;
    }

    /** 今使っている魔法(サーバーから届く) */
    static int magic = Magic.BLOOD;
    /** ログインした時の切り替えでは、大きな文字を出さない */
    private static boolean known;

    /** 髪や音の型 */
    static int form;

    public static void magic(int value, int type) {
        form = type;
        if (known && value != magic) MagicHud.switched(value);
        known = true;
        magic = value;
    }

    /** サーバーから届いた影の状態 */
    static Net.ShadowGauge shadow = new Net.ShadowGauge(100, 0, 15, 0, 0, 0);

    public static void shadow(Net.ShadowGauge value) {
        shadow = value;
    }

    /** 選んでいる刃と解放の進み具合 */
    static Net.Arsenal arsenal = new Net.Arsenal(0, 1, 0, 0, 0);

    public static void arsenal(Net.Arsenal value) {
        arsenal = value;
    }

    /** 影に潜っていて描かない人と、その終わりの時刻 */
    private static final Map<Integer, Long> HIDDEN = new HashMap<>();

    public static void dive(int entityId, int ticks) {
        if (ticks <= 0) HIDDEN.remove(entityId);
        else HIDDEN.put(entityId, System.currentTimeMillis() + ticks * 50L + 200);
    }

    static boolean hidden(int entityId) {
        Long until = HIDDEN.get(entityId);
        return until != null && until > System.currentTimeMillis();
    }

    /** 髪の量と、出している物(1: 縛り、2: 盾) */
    static int hair = 100;
    static int hairOut;

    public static void hair(int value, int flags) {
        hair = value;
        hairOut = flags;
    }

    /** 髪魔法の時のゲージ。髪の束が下から伸びる形 */
    private static void hairGauge(GuiGraphics g, Minecraft mc) {
        if (mc.player.isSpectator()) return;
        int x = g.guiWidth() / 2 - 91 - 44;
        int bottom = g.guiHeight() - 3;
        int top = bottom - 42;
        g.fill(x - 1, top - 1, x + 9, bottom + 1, 0xFF000000);
        g.fill(x, top, x + 8, bottom, 0xFF2C241C);
        int fill = Math.round((bottom - top) * hair / 100F);
        if (fill > 0) {
            g.fill(x, bottom - fill, x + 8, bottom, 0xFF5A3420);
            for (int i = 1; i < 8; i += 3) g.fill(x + i, bottom - fill, x + i + 1, bottom, 0xFFA87444);
            g.fill(x, bottom - fill, x + 8, bottom - fill + 1, 0xFFF0C890);
        }
        g.drawCenteredString(mc.font, String.valueOf(hair), x + 4, top - 11, 0xD8A860);
    }

    /** 目や水の残りと状態。目は 1: かすみ、2: 透視中、4: 遠見。水は 1: 脱水、2: 水の膜 */
    static int meter = 100;
    static int meterState;

    public static void meter(int value, int flags) {
        meter = value;
        meterState = flags;
    }

    /** 目魔法と水魔法のゲージ */
    private static void meterGauge(GuiGraphics g, Minecraft mc) {
        if (mc.player.isSpectator()) return;
        int x = g.guiWidth() / 2 - 91 - 44;
        int bottom = g.guiHeight() - 3;
        int top = bottom - 42;
        boolean eye = magic == Magic.EYE;
        boolean bad = (meterState & 1) != 0;
        g.fill(x - 1, top - 1, x + 9, bottom + 1, 0xFF000000);
        g.fill(x, top, x + 8, bottom, eye ? 0xFF2C2410 : 0xFF101E30);
        int fill = Math.round((bottom - top) * meter / 100F);
        for (int y = bottom - 1; y >= bottom - fill; y--) {
            if ((bottom - y) % 3 != 0) g.fill(x, y, x + 8, y + 1, bad ? 0xFF807C74 : eye ? 0xFFE8C040 : 0xFF60A8FF);
        }
        g.drawCenteredString(mc.font, String.valueOf(meter), x + 4, top - 11, eye ? 0xE8C040 : 0x60A8FF);
        if (bad) g.drawCenteredString(mc.font, eye ? "かすみ" : "脱水", x + 4, top - 22, 0xFF9060);
    }

    /** 喉の残りと状態(1: 声がかれた、2: 手がしびれた) */
    static int throat = 100;
    static int voiceState;

    public static void voice(int value, int flags) {
        throat = value;
        voiceState = flags;
    }

    /** 音魔法の時のゲージ。青緑の目盛りが喉の残り */
    private static void throatGauge(GuiGraphics g, Minecraft mc) {
        if (mc.player.isSpectator()) return;
        int x = g.guiWidth() / 2 - 91 - 44;
        int bottom = g.guiHeight() - 3;
        int top = bottom - 42;
        boolean hoarse = (voiceState & 1) != 0;
        g.fill(x - 1, top - 1, x + 9, bottom + 1, 0xFF000000);
        g.fill(x, top, x + 8, bottom, 0xFF14282C);
        int fill = Math.round((bottom - top) * throat / 100F);
        for (int y = bottom - 1; y >= bottom - fill; y--) {
            if ((bottom - y) % 3 != 0) g.fill(x, y, x + 8, y + 1, hoarse ? 0xFF7A8A8C : 0xFF46C8BC);
        }
        g.drawCenteredString(mc.font, String.valueOf(throat), x + 4, top - 11, hoarse ? 0x8A9A9C : 0x60E0D0);
        if (hoarse) g.drawCenteredString(mc.font, "かれた声", x + 4, top - 22, 0xFF9060);
    }

    /** 影魔法の時のゲージ。紫が使える分、薄い灰色が貸している分、赤い線がちぎれた分、黄色が明るくて使えない分 */
    private static void shadowGauge(GuiGraphics g, Minecraft mc) {
        if (mc.player.isSpectator()) return;
        int x = g.guiWidth() / 2 - 91 - 44;
        int bottom = g.guiHeight() - 3;
        int top = bottom - 42;
        g.fill(x - 1, top - 1, x + 9, bottom + 1, 0xFF000000);
        g.fill(x, top, x + 8, bottom, 0xFF4A4652);
        int fill = Math.round((bottom - top) * shadow.free() / 100F);
        if (fill > 0) {
            g.fill(x, bottom - fill, x + 8, bottom, 0xFF2A1450);
            g.fill(x + 1, bottom - fill, x + 3, bottom, 0xFF5C3496);
            g.fill(x, bottom - fill, x + 8, bottom - fill + 1, 0xFF9A70E0);
        }
        // 明るくて使えない分は、上を黄色にする
        int shut = Math.round((bottom - top) * (100 - ShadowArt.cap(shadow.light())) / 100F);
        if (shut > 0) {
            g.fill(x, top, x + 8, top + shut, 0xFF6A5418);
            g.fill(x, top + shut, x + 8, top + shut + 1, 0xFFFFC840);
        }
        int torn = Math.round((bottom - top) * shadow.torn() / 100F);
        for (int y = top + shut; y < Math.min(bottom, top + shut + torn); y += 3) g.fill(x, y, x + 8, y + 1, 0xFFB03040);
        g.drawCenteredString(mc.font, "影", x + 4, top - 11, 0x9A70E0);
        // 血が足りないと影魔法の時も体が重いので、文字だけ出す
        if (!mc.player.isCreative() && blood < Gauge.ANEMIA) g.drawCenteredString(mc.font, "貧血", x + 4, top - 22, 0xFF3040);
    }

    /** 作る間だけ通常モードにしたので、終わったら戻す */
    private static boolean restore;
    /** サーバーから届いた血ゲージ */
    static int blood = Gauge.MAX;

    public static void blood(int value) {
        blood = value;
    }

    /** ホットバーの左に、縦の血ゲージを出す */
    private static void gauge(GuiGraphics g, Minecraft mc) {
        if (mc.player.isSpectator()) return;
        int x = g.guiWidth() / 2 - 91 - 44;
        int bottom = g.guiHeight() - 3;
        int top = bottom - 42;
        g.fill(x - 1, top - 1, x + 9, bottom + 1, 0xFF000000);
        g.fill(x, top, x + 8, bottom, 0xFF2A1014);
        int fill = Math.round((bottom - top) * blood / (float) Gauge.MAX);
        if (fill > 0) {
            g.fill(x, bottom - fill, x + 8, bottom, 0xFFA00016);
            g.fill(x + 1, bottom - fill, x + 3, bottom, 0xFFD8283C);
            g.fill(x, bottom - fill, x + 8, bottom - fill + 1, 0xFFFF6070);
        }
        g.drawCenteredString(mc.font, String.valueOf(blood), x + 4, top - 11, 0xFF6070);
        if (!mc.player.isCreative() && blood < Gauge.ANEMIA) {
            // 貧血: 枠が点滅して、上に文字を出す
            if (mc.player.tickCount / 8 % 2 == 0) g.renderOutline(x - 2, top - 2, 12, bottom - top + 4, 0xFFFF3040);
            g.drawCenteredString(mc.font, "貧血", x + 4, top - 22, 0xFF3040);
        }
    }

    public static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(ShadowRegistry.CLONE.get(), ShadowCloneRenderer::new));
        bus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(WEAPON);
            event.register(TRAP);
            event.register(DETONATE);
            event.register(GUIDE);
            event.register(STORE);
            event.register(SPEAR);
        });
        bus.addListener((RegisterParticleProvidersEvent event) -> event.registerSpriteSet(BloodRegistry.DROP.get(),
                sprites -> (type, level, x, y, z, xd, yd, zd) -> DropParticle.create(level, x, y, z, sprites)));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        // 見抜き型の遠見
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ComputeFovModifierEvent event) -> {
            if (magic == Magic.EYE && (meterState & 4) != 0) event.setNewFovModifier(0.25F);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> quake(event));
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> hud(event.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderLivingEvent.Pre<?, ?> event) -> {
            if (hidden(event.getEntity().getId())) event.setCanceled(true);
            else faceForward(event.getEntity());
        });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && hidden(mc.player.getId())) event.setCanceled(true);
        });
        ShadowClimb.register();
        GunClient.register(bus);
        ShadowAura.register();
        Updater.register();
    }

    /** 作っている間は体を顔と同じ向きにする(上から見た時に腕と血がずれないように) */
    private static void faceForward(LivingEntity entity) {
        if (!(entity instanceof Player) || ForgeAnim.time(entity.getId()) < 0) return;
        entity.yBodyRot = entity.yHeadRot;
        entity.yBodyRotO = entity.yHeadRotO;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (shake > 0) shake--;
        if (mc.player == null) {
            restore = false;
            known = false;
            HIDDEN.clear();
            AURAS.clear();
            stored = List.of();
            return;
        }
        while (GUIDE.consumeClick()) mc.setScreen(new GuideScreen());
        while (STORE.consumeClick()) PacketDistributor.sendToServer(new Net.Power(0, 0));
        while (SPEAR.consumeClick()) PacketDistributor.sendToServer(new Net.Power(1, 0));
        while (WEAPON.consumeClick()) PacketDistributor.sendToServer(new Net.Weapon(0));
        while (TRAP.consumeClick()) PacketDistributor.sendToServer(new Net.Art(0));
        while (DETONATE.consumeClick()) PacketDistributor.sendToServer(new Net.Art(1));
        // 戦闘モードの体の動きには噛む動きがないので、作る間だけ通常モードで見せる
        LocalPlayerPatch patch = EpicFightCapabilities.getEntityPatch(mc.player, LocalPlayerPatch.class);
        if (patch == null) return;
        // 銃を持つ間も、撃てて構えが見えるように通常モードにする
        boolean forging = ForgeAnim.time(mc.player.getId()) >= 0 || GunClient.holding(mc.player)
                || GunFx.breaking(mc.player.getId());
        if (forging && patch.isEpicFightMode()) {
            restore = true;
            patch.toVanillaMode(true);
        } else if (!forging && restore) {
            restore = false;
            patch.toEpicFightMode(true);
        }
    }

    /** 当てた時の揺れの残り */
    private static int shake;

    public static void shake(int power) {
        shake = power;
    }

    /** 武器が固まった瞬間と、斬撃が当たった時に画面が揺れる */
    private static void quake(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (shake > 0) {
            float hit = (shake - (float) event.getPartialTick()) * 0.22F;
            event.setRoll(event.getRoll() + (float) Math.sin(shake * 2.6) * hit);
            event.setPitch(event.getPitch() + (float) Math.cos(shake * 3.3) * hit * 0.5F);
        }
        float t = ForgeAnim.time(mc.player.getId());
        if (t < 38 || t > 46) return;
        float power = (46 - t) / 8F;
        event.setRoll(event.getRoll() + (float) Math.sin(t * 4.1) * 3.2F * power);
        event.setPitch(event.getPitch() + (float) Math.sin(t * 5.3) * 1.6F * power);
    }

    /** 血を固めている間は画面の上下が赤くにじみ、固まった瞬間に光る */
    private static void hud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        int w = g.guiWidth();
        int h = g.guiHeight();
        if (magic == Magic.SHADOW && shadow.held() >= 100) MagicHud.depth(g);
        if (magic == Magic.SHADOW) shadowGauge(g, mc);
        else if (magic == Magic.HAIR) hairGauge(g, mc);
        else if (magic == Magic.VOICE) throatGauge(g, mc);
        else if (magic >= Magic.EYE) meterGauge(g, mc);
        else gauge(g, mc);
        MagicHud.draw(g, mc);
        MagicHud.banner(g, mc);
        float t = ForgeAnim.time(mc.player.getId());
        if (t > 16 && t < 38) {
            int a = (int) (Math.min(1F, (t - 16) / 20F) * 70);
            g.fillGradient(0, 0, w, h / 4, a << 24 | 0x8A0010, 0x008A0010);
            g.fillGradient(0, h - h / 4, w, h, 0x008A0010, a << 24 | 0x8A0010);
        } else if (t >= 38 && t < 43) {
            g.fill(0, 0, w, h, (int) ((43 - t) / 5F * 100) << 24 | 0xB00018);
        }
    }
}
