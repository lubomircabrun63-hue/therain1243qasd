package com.example.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Properties;

/** Saturn Visuals */
public class VisualsClient implements ClientModInitializer {
    static final String[] NAMES = {"Watermark", "Coords", "Keystrokes", "Armor HUD", "Potion HUD",
            "Target HUD", "Target Ring", "Jump Circles", "Trail", "Hit Particles", "China Hat",
            "Crosshair", "Night Vision", "Module List"};
    static final String[] THEMES = {"Rainbow", "Saturn", "Purple", "Cyan", "Red"};
    static final int[] COLORS = {0, 0xFFF2B84B, 0xFFA66CFF, 0xFF45E0FF, 0xFFFF5566};
    static final boolean[] on = {true, true, true, true, true, true, true, true, true, true,
            false, false, false, true};
    static int theme = 1;
    static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("saturnvisuals.properties");

    private boolean wasOnGround, wasLeft, wasRight, addedVision;
    private final ArrayDeque<Long> left = new ArrayDeque<>();
    private final ArrayDeque<Long> right = new ArrayDeque<>();
    private LivingEntity target;
    private long targetTime;
    private int lastHurt, ticks;

    @Override
    public void onInitializeClient() {
        load();
        KeyMapping menu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.visuals.toggle", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) mc.setScreen(new Menu());
            tick(mc);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visuals", "hud"), (g, d) -> draw(g));
    }

    static void load() {
        Properties p = new Properties();
        try (var in = Files.newInputStream(FILE)) {
            p.load(in);
            for (int i = 0; i < on.length; i++)
                on[i] = Boolean.parseBoolean(p.getProperty(NAMES[i], "" + on[i]));
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "1")), THEMES.length);
        } catch (Exception ignored) { }
    }

    static void save() {
        Properties p = new Properties();
        for (int i = 0; i < on.length; i++) p.setProperty(NAMES[i], "" + on[i]);
        p.setProperty("theme", "" + theme);
        try (var out = Files.newOutputStream(FILE)) {
            p.store(out, "Saturn Visuals");
        } catch (Exception ignored) { }
    }

    static int color() {
        if (theme != 0) return COLORS[theme];
        return java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 6000) / 6000f, 0.6f, 1f);
    }

    private void ring(Minecraft mc, ParticleOptions type, double x, double y, double z,
                      double radius, int count, double speed) {
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count, cos = Math.cos(a), sin = Math.sin(a);
            mc.level.addParticle(type, x + cos * radius, y, z + sin * radius, cos * speed, 0, sin * speed);
        }
    }

    private void tick(Minecraft mc) {
        var p = mc.player;
        if (p == null || mc.level == null) {
            target = null;
            addedVision = false;
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        var dust = new DustParticleOptions(color() & 0xFFFFFF, 0.7f);

        if (mc.crosshairPickEntity instanceof LivingEntity e) {
            if (e != target) lastHurt = e.hurtTime;
            target = e;
            targetTime = System.currentTimeMillis();
        }
        if (target != null && (!target.isAlive() || System.currentTimeMillis() - targetTime > 3000)) target = null;

        if (target != null) {
            if (on[9] && target.hurtTime > lastHurt) {
                for (int i = 0; i < 12; i++) {
                    mc.level.addParticle(ParticleTypes.END_ROD, target.getX(), target.getY() + 1, target.getZ(),
                            (Math.random() - 0.5) * 0.3, Math.random() * 0.2, (Math.random() - 0.5) * 0.3);
                }
            }
            lastHurt = target.hurtTime;
            if (on[6] && ticks % 2 == 0) {
                double h = (Math.sin(ticks * 0.15) + 1) / 2 * target.getBbHeight();
                ring(mc, dust, target.getX(), target.getY() + h, target.getZ(), target.getBbWidth() * 0.9, 16, 0);
            }
        }

        if (on[7] && wasOnGround && !p.onGround() && p.getDeltaMovement().y > 0)
            ring(mc, dust, p.getX(), p.getY() + 0.1, p.getZ(), 0.8, 36, 0);
        wasOnGround = p.onGround();

        if (on[8] && p.isSprinting())
            mc.level.addParticle(dust, p.getX(), p.getY() + 0.2, p.getZ(), 0, 0, 0);

        // шляпа видна только от третьего лица (F5), чтобы не закрывать обзор
        if (on[10] && !mc.options.getCameraType().isFirstPerson() && ticks % 3 == 0) {
            for (int i = 0; i < 4; i++)
                ring(mc, dust, p.getX(), p.getY() + p.getBbHeight() + 0.1 + i * 0.1, p.getZ(),
                        0.6 - i * 0.17, 20 - i * 4, 0);
        }

        if (on[12]) {
            if (addedVision || !p.hasEffect(MobEffects.NIGHT_VISION)) {
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false));
                addedVision = true;
            }
        } else if (addedVision) {
            p.removeEffect(MobEffects.NIGHT_VISION);
            addedVision = false;
        }
    }

    private void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xB0101018);
        g.fill(x, y, x + 2, y + h, color());
    }

    private void text(GuiGraphics g, String s, int x, int y, int c) {
        g.drawString(Minecraft.getInstance().font, s, x, y, c, true);
    }

    private void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.options.hideGui) return;
        int w = g.guiWidth(), h = g.guiHeight(), c = color(), y = 5;

        long now = System.currentTimeMillis();
        boolean l = mc.options.keyAttack.isDown(), r = mc.options.keyUse.isDown();
        if (l && !wasLeft) left.add(now);
        if (r && !wasRight) right.add(now);
        wasLeft = l;
        wasRight = r;
        while (!left.isEmpty() && now - left.peek() > 1000) left.poll();
        while (!right.isEmpty() && now - right.peek() > 1000) right.poll();

        if (on[0]) {
            var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(p.getUUID());
            String s = "Saturn Visuals | " + mc.getFps() + " FPS | " + (info == null ? 0 : info.getLatency()) + " ms";
            panel(g, 5, y, mc.font.width(s) + 12, 16);
            text(g, s, 12, y + 4, c);
            y += 20;
        }
        if (on[1]) {
            String s = String.format("XYZ %.0f %.0f %.0f | %s", p.getX(), p.getY(), p.getZ(), p.getDirection().getName());
            panel(g, 5, y, mc.font.width(s) + 12, 16);
            text(g, s, 12, y + 4, 0xFFFFFFFF);
            y += 20;
        }
        if (on[2]) {
            key(g, 27, y, 20, "W", mc.options.keyUp.isDown());
            key(g, 5, y + 22, 20, "A", mc.options.keyLeft.isDown());
            key(g, 27, y + 22, 20, "S", mc.options.keyDown.isDown());
            key(g, 49, y + 22, 20, "D", mc.options.keyRight.isDown());
            key(g, 5, y + 44, 31, "L " + left.size(), l);
            key(g, 38, y + 44, 31, "R " + right.size(), r);
            y += 68;
        }
        if (on[4]) {
            for (var e : p.getActiveEffects()) {
                int sec = Math.max(0, e.getDuration() / 20);
                String s = e.getEffect().value().getDisplayName().getString() + " " + (e.getAmplifier() + 1)
                        + (e.isInfiniteDuration() ? "" : String.format("  %d:%02d", sec / 60, sec % 60));
                panel(g, 5, y, mc.font.width(s) + 12, 14);
                text(g, s, 12, y + 3, 0xFFFFFFFF);
                y += 16;
            }
        }
        if (on[3]) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                    EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
            int ay = h - 100;
            for (EquipmentSlot slot : slots) {
                ItemStack item = p.getItemBySlot(slot);
                if (item.isEmpty()) continue;
                g.renderItem(item, w - 22, ay);
                g.renderItemDecorations(mc.font, item, w - 22, ay);
                if (item.isDamageableItem()) {
                    String s = "" + (item.getMaxDamage() - item.getDamageValue());
                    text(g, s, w - 26 - mc.font.width(s), ay + 4, c);
                }
                ay += 18;
            }
        }
        if (on[5] && target != null) {
            int x = w / 2 + 20, ty = h / 2 + 10;
            float part = Math.max(0, Math.min(1, target.getHealth() / target.getMaxHealth()));
            panel(g, x, ty, 130, 36);
            text(g, target.getName().getString(), x + 8, ty + 5, 0xFFFFFFFF);
            text(g, String.format("%.1f HP | %.1f m", target.getHealth(), p.distanceTo(target)), x + 8, ty + 16, 0xFFBBBBBB);
            g.fill(x + 8, ty + 28, x + 122, ty + 32, 0xFF333340);
            g.fill(x + 8, ty + 28, x + 8 + (int) (114 * part), ty + 32, c);
        }
        if (on[11]) {
            int x = w / 2, cy = h / 2;
            g.fill(x - 7, cy, x - 3, cy + 1, c);
            g.fill(x + 4, cy, x + 8, cy + 1, c);
            g.fill(x, cy - 7, x + 1, cy - 3, c);
            g.fill(x, cy + 4, x + 1, cy + 8, c);
        }
        if (on[13]) {
            int my = 5;
            for (int i = 0; i < 13; i++) {
                if (!on[i]) continue;
                int tw = mc.font.width(NAMES[i]);
                g.fill(w - tw - 10, my, w, my + 11, 0xB0101018);
                g.fill(w - 2, my, w, my + 11, c);
                text(g, NAMES[i], w - tw - 6, my + 2, c);
                my += 11;
            }
        }
    }

    private void key(GuiGraphics g, int x, int y, int w, String s, boolean down) {
        Minecraft mc = Minecraft.getInstance();
        g.fill(x, y, x + w, y + 20, down ? color() : 0xB0101018);
        g.drawCenteredString(mc.font, s, x + w / 2, y + 6, down ? 0xFF000000 : 0xFFFFFFFF);
    }

    static class Menu extends Screen {
        Menu() {
            super(Component.literal("Saturn Visuals"));
        }

        private static Component label(int i) {
            return Component.literal((on[i] ? "§a● " : "§7○ ") + NAMES[i]);
        }

        @Override
        protected void init() {
            int x = width / 2 - 125, y = height / 2 - 90;
            for (int i = 0; i < NAMES.length; i++) {
                int n = i;
                addRenderableWidget(Button.builder(label(n), b -> {
                    on[n] = !on[n];
                    b.setMessage(label(n));
                }).bounds(x + (i % 2) * 127, y + (i / 2) * 22, 123, 20).build());
            }
            addRenderableWidget(Button.builder(Component.literal("Theme: " + THEMES[theme]), b -> {
                theme = (theme + 1) % THEMES.length;
                b.setMessage(Component.literal("Theme: " + THEMES[theme]));
            }).bounds(x, y + 158, 250, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            g.fill(width / 2 - 135, height / 2 - 115, width / 2 + 135, height / 2 + 95, 0xE0101018);
            g.fill(width / 2 - 135, height / 2 - 115, width / 2 + 135, height / 2 - 113, color());
            g.drawCenteredString(font, "SATURN VISUALS", width / 2, height / 2 - 105, color());
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public void onClose() {
            save();
            super.onClose();
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
