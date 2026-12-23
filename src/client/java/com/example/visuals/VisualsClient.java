package com.example.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/** Saturn Visuals 2.0 */
public class VisualsClient implements ClientModInitializer {
    static final String[] NAMES = {"Watermark", "Info", "Keystrokes", "Armor", "Effects", "Target HUD",
            "Module List", "Crosshair", "China Hat", "Jump Circles", "Trail", "Hit Marker",
            "Low HP Glow", "Totem Count", "Event Arrow",
            "Nimbus", "Target Ring", "Hit Particles", "Hit Sound", "World Particles", "Night Vision", "Clock"};
    static final String[] CATS = {"Мир", "ПВП", "Визуалы", "Экран"};
    static final int[] CAT = {3,3,3,3,3,1,3,3,2,2,2,1,3,1,0,2,1,1,1,0,0,3};
    static final int[] SIZES = {50, 75, 100, 125, 150, 200};
    static final int[] size = new int[NAMES.length];
    static final boolean[] HAS_SIZE = new boolean[NAMES.length];
    static {
        for (int i : new int[]{7,8,9,10,11,14,15,16,17,18,19}) HAS_SIZE[i] = true;
    }
    static float k(int i) { return SIZES[size[i]] / 100f; }
    private boolean addedVision;
    static final String[] THEMES = {"Saturn", "Rainbow", "Purple", "Ocean", "Sakura"};
    static final boolean[] on = new boolean[NAMES.length];
    static final float[] anim = new float[NAMES.length];
    static int theme;
    static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("saturnvisuals.properties");

    static final Pattern COORDS = Pattern.compile(
            "(-?\\d{1,6})(?:[\\s,;/]+[yY]?[:=]?\\s*)(-?\\d{1,6})(?:[\\s,;/]+[zZ]?[:=]?\\s*)(-?\\d{1,6})");
    static final Pattern EVENT = Pattern.compile(
            "(?iu)ивент|координат|метеор|аирдроп|сундук|маяк|вулкан|мистич|event");
    static Vec3 goal;

    record Circle(Vec3 pos, long start) { }
    private final List<Circle> circles = new ArrayList<>();
    private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
    private final ArrayDeque<Long> left = new ArrayDeque<>(), right = new ArrayDeque<>();
    private boolean wasGround, wasLeft, wasRight;
    private LivingEntity target, shown;
    private long targetTime, hitTime;
    private float targetAnim, hpAnim;
    private int lastHurt;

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
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) readEvent(msg.getString());
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visuals", "hud"), this::draw);
        // заменяем ванильный прицел, а не рисуем поверх
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (g, d) -> {
            if (on[7]) crosshair(g);
            else vanilla.render(g, d);
        });
    }

    static void readEvent(String raw) {
        String s = raw.replaceAll("§.", "");
        if (!EVENT.matcher(s).find()) return;
        var m = COORDS.matcher(s);
        if (m.find()) goal = new Vec3(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
    }

    static void load() {
        Arrays.fill(on, true);
        on[19] = on[20] = false;
        Arrays.fill(size, 2);
        Properties p = new Properties();
        try (var in = Files.newInputStream(FILE)) {
            p.load(in);
            for (int i = 0; i < on.length; i++)
                on[i] = Boolean.parseBoolean(p.getProperty(NAMES[i], "" + on[i]));
            for (int i = 0; i < size.length; i++)
                size[i] = Math.floorMod(Integer.parseInt(p.getProperty(NAMES[i] + ".size", "2")), SIZES.length);
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), THEMES.length);
        } catch (Exception ignored) { }
    }

    static void save() {
        Properties p = new Properties();
        for (int i = 0; i < on.length; i++) p.setProperty(NAMES[i], "" + on[i]);
        for (int i = 0; i < size.length; i++) p.setProperty(NAMES[i] + ".size", "" + size[i]);
        p.setProperty("theme", "" + theme);
        try (var out = Files.newOutputStream(FILE)) {
            p.store(out, "Saturn Visuals");
        } catch (Exception ignored) { }
    }

    /** Переливающийся цвет темы, shift сдвигает фазу. */
    static int color(int shift) {
        float t = (System.currentTimeMillis() % 3000) / 3000f + shift / 100f;
        float w = (float) (Math.sin(t * Math.PI * 2) + 1) / 2;
        return switch (theme) {
            case 1 -> java.awt.Color.HSBtoRGB(t % 1, 0.55f, 1f);
            case 2 -> mix(0xFF8B5CFF, 0xFFE0A8FF, w);
            case 3 -> mix(0xFF2F80FF, 0xFF45F0E0, w);
            case 4 -> mix(0xFFFF6FA5, 0xFFFFD1E0, w);
            default -> mix(0xFFFF9E3D, 0xFFFFE08A, w);
        };
    }

    static int mix(int a, int b, float t) {
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8)
            out |= (int) (((a >> s) & 255) * (1 - t) + ((b >> s) & 255) * t) << s;
        return out;
    }

    static int alpha(int c, float a) {
        return (c & 0xFFFFFF) | (Math.max(4, (int) (a * 255)) << 24);
    }

    static void box(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xC00E0E16);
        g.fill(x, y + 1, x + 1, y + h - 1, 0xC00E0E16);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, 0xC00E0E16);
        for (int i = 1; i < w - 1; i++) g.fill(x + i, y, x + i + 1, y + 1, color(i / 3));
    }

    static void text(GuiGraphics g, String s, int x, int y, int c) {
        g.drawString(Minecraft.getInstance().font, s, x, y, c, true);
    }

    static void line(GuiGraphics g, float x1, float y1, float x2, float y2, int c, int width) {
        float dx = x2 - x1, dy = y2 - y1;
        int len = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy));
        if (len > 1500) return;
        g.pose().pushMatrix();
        g.pose().translate(x1, y1);
        g.pose().rotate((float) Math.atan2(dy, dx));
        g.fill(0, 0, len, width, c);
        g.pose().popMatrix();
    }

    /** Точка мира -> точка экрана, null если позади камеры. */
    static float[] project(GuiGraphics g, double x, double y, double z) {
        Vec3 v = Minecraft.getInstance().gameRenderer.projectPointToScreen(new Vec3(x, y, z));
        if (v.z > 1) return null;
        return new float[]{(float) (v.x + 1) / 2 * g.guiWidth(), (float) (1 - v.y) / 2 * g.guiHeight()};
    }

    static void circle(GuiGraphics g, Vec3 c, double radius, float a, int width) {
        float[] prev = null;
        for (int i = 0; i <= 48; i++) {
            double an = Math.PI * 2 * i / 48;
            float[] p = project(g, c.x + Math.cos(an) * radius, c.y, c.z + Math.sin(an) * radius);
            if (p != null && prev != null) line(g, prev[0], prev[1], p[0], p[1], alpha(color(i * 2), a), width);
            prev = p;
        }
    }

    private void tick(Minecraft mc) {
        var p = mc.player;
        if (p == null || mc.level == null) {
            target = null;
            goal = null;
            circles.clear();
            trail.clear();
            addedVision = false;
            return;
        }
        if (mc.isPaused()) return;
        if (wasGround && !p.onGround() && p.getDeltaMovement().y > 0)
            circles.add(new Circle(p.position().add(0, 0.05, 0), System.currentTimeMillis()));
        wasGround = p.onGround();
        if (p.isSprinting()) trail.add(p.position().add(0, 0.1, 0));
        while (trail.size() > (int) (20 * k(10)) || (!p.isSprinting() && !trail.isEmpty())) trail.poll();

        if (mc.crosshairPickEntity instanceof LivingEntity e) {
            if (e != target) lastHurt = e.hurtTime;
            target = shown = e;
            targetTime = System.currentTimeMillis();
        }
        if (target != null) {
            if (target.hurtTime > lastHurt) {
                hitTime = System.currentTimeMillis();
                if (on[18]) p.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5f, k(18));
                if (on[17]) for (int i = 0; i < (int) (12 * k(17)); i++)
                    mc.level.addParticle(ParticleTypes.END_ROD, target.getX(), target.getY() + 1, target.getZ(),
                            (Math.random() - 0.5) * 0.3, Math.random() * 0.2, (Math.random() - 0.5) * 0.3);
            }
            lastHurt = target.hurtTime;
            if (!target.isAlive() || System.currentTimeMillis() - targetTime > 2500) target = null;
        }
        if (on[19]) for (int i = 0; i < (int) (2 * k(19)); i++)
            mc.level.addParticle(ParticleTypes.END_ROD, p.getX() + (Math.random() - 0.5) * 24,
                    p.getY() + Math.random() * 8, p.getZ() + (Math.random() - 0.5) * 24, 0, -0.02, 0);
        if (on[20]) {
            if (addedVision || !p.hasEffect(MobEffects.NIGHT_VISION)) {
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false));
                addedVision = true;
            }
        } else if (addedVision) {
            p.removeEffect(MobEffects.NIGHT_VISION);
            addedVision = false;
        }
        if (goal != null && Math.hypot(goal.x - p.getX(), goal.z - p.getZ()) < 8) goal = null;
    }

    private void crosshair(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.getCameraType().isFirstPerson()) return;
        float scale = (float) mc.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().scale(1 / scale, 1 / scale); // рисуем в пикселях экрана
        int x = mc.getWindow().getWidth() / 2, y = mc.getWindow().getHeight() / 2;
        int gap = mc.player != null && mc.player.isSprinting() ? 7 : 4, len = gap + (int) (7 * k(7));
        g.fill(x - len, y - 1, x - gap, y + 1, color(0));
        g.fill(x + gap, y - 1, x + len, y + 1, color(25));
        g.fill(x - 1, y - len, x + 1, y - gap, color(50));
        g.fill(x - 1, y + gap, x + 1, y + len, color(75));
        g.fill(x - 1, y - 1, x + 1, y + 1, 0xFFFFFFFF);
        g.pose().popMatrix();
    }

    private void world(GuiGraphics g, Minecraft mc, float partial) {
        var p = mc.player;
        long now = System.currentTimeMillis();
        circles.removeIf(c -> now - c.start() > 900);
        if (on[9]) for (Circle c : circles) {
            float t = (now - c.start()) / 900f, ease = 1 - (1 - t) * (1 - t) * (1 - t);
            circle(g, c.pos(), (0.3 + ease * 1.4) * k(9), 1 - t, 2);
            circle(g, c.pos(), (0.2 + ease * 1.1) * k(9), (1 - t) / 2, 1);
        }
        if (on[10]) {
            float[] prev = null;
            int i = 0;
            for (Vec3 v : trail) {
                float[] s = project(g, v.x, v.y, v.z);
                if (s != null && prev != null)
                    line(g, prev[0], prev[1], s[0], s[1], alpha(color(i * 4), i / (float) trail.size()), 3);
                prev = s;
                i++;
            }
        }
        if (on[16] && target != null) {
            double up = (Math.sin(now / 300.0) + 1) / 2 * target.getBbHeight();
            circle(g, target.getPosition(partial).add(0, up, 0), target.getBbWidth() * k(16), 1, 2);
        }
        if (on[15] && !mc.options.getCameraType().isFirstPerson())
            circle(g, p.getPosition(partial).add(0, p.getBbHeight() + 0.55, 0), 0.32 * k(15), 1, 3);
        // шляпа: конус из линий, видно от третьего лица (F5)
        if (on[8] && !mc.options.getCameraType().isFirstPerson()) {
            Vec3 base = p.getPosition(partial).add(0, p.getBbHeight() + 0.02, 0);
            float[] top = project(g, base.x, base.y + 0.32, base.z);
            if (top != null) for (int i = 0; i < 96; i++) {
                double a = Math.PI * 2 * i / 96;
                float[] s = project(g, base.x + Math.cos(a) * 0.65 * k(8), base.y, base.z + Math.sin(a) * 0.65 * k(8));
                if (s != null) line(g, top[0], top[1], s[0], s[1], alpha(color(i), 0.35f), 2);
            }
            circle(g, base, 0.65 * k(8), 1, 2);
        }
    }

    private void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.options.hideGui) return;
        int w = g.guiWidth(), h = g.guiHeight(), y = 5;
        long now = System.currentTimeMillis();
        for (int i = 0; i < on.length; i++) anim[i] += ((on[i] ? 1 : 0) - anim[i]) * 0.12f;

        world(g, mc, delta.getGameTimeDeltaPartialTick(true));

        boolean l = mc.options.keyAttack.isDown(), r = mc.options.keyUse.isDown();
        if (l && !wasLeft) left.add(now);
        if (r && !wasRight) right.add(now);
        wasLeft = l;
        wasRight = r;
        while (!left.isEmpty() && now - left.peek() > 1000) left.poll();
        while (!right.isEmpty() && now - right.peek() > 1000) right.poll();

        if (on[0]) {
            String s = "SATURN VISUALS  |  " + mc.getFps() + " FPS";
            box(g, 5, y, mc.font.width(s) + 14, 17);
            text(g, s, 12, y + 5, color(0));
            y += 21;
        }
        if (on[1]) {
            double speed = Math.hypot(p.getX() - p.xOld, p.getZ() - p.zOld) * 20;
            String s = String.format("XYZ %.0f %.0f %.0f  |  %.1f b/s", p.getX(), p.getY(), p.getZ(), speed);
            box(g, 5, y, mc.font.width(s) + 14, 17);
            text(g, s, 12, y + 5, 0xFFFFFFFF);
            y += 21;
        }
        if (on[2]) {
            key(g, 27, y, 20, "W", mc.options.keyUp.isDown());
            key(g, 5, y + 22, 20, "A", mc.options.keyLeft.isDown());
            key(g, 27, y + 22, 20, "S", mc.options.keyDown.isDown());
            key(g, 49, y + 22, 20, "D", mc.options.keyRight.isDown());
            key(g, 5, y + 44, 31, "L " + left.size(), l);
            key(g, 38, y + 44, 31, "R " + right.size(), r);
            y += 70;
        }
        if (on[4]) for (var e : p.getActiveEffects()) {
            int sec = Math.max(0, e.getDuration() / 20);
            String s = e.getEffect().value().getDisplayName().getString() + " " + (e.getAmplifier() + 1)
                    + (e.isInfiniteDuration() ? "" : String.format("  %d:%02d", sec / 60, sec % 60));
            box(g, 5, y, mc.font.width(s) + 14, 15);
            text(g, s, 12, y + 4, 0xFFFFFFFF);
            y += 18;
        }
        if (on[3]) {
            int ay = h - 100;
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
                var item = p.getItemBySlot(slot);
                if (item.isEmpty()) continue;
                g.renderItem(item, w - 22, ay);
                g.renderItemDecorations(mc.font, item, w - 22, ay);
                ay += 18;
            }
        }
        targetAnim += ((on[5] && target != null ? 1 : 0) - targetAnim) * 0.15f;
        if (targetAnim > 0.05f && shown != null) {
            float part = Math.max(0, Math.min(1, shown.getHealth() / shown.getMaxHealth()));
            hpAnim += (part - hpAnim) * 0.1f;
            g.pose().pushMatrix();
            g.pose().translate(w / 2f + 85, h / 2f + 30);
            g.pose().scale(targetAnim, targetAnim);
            box(g, -65, -20, 130, 40);
            text(g, shown.getName().getString(), -57, -14, 0xFFFFFFFF);
            text(g, String.format("%.1f HP", shown.getHealth()), -57, -2, 0xFFBBBBBB);
            g.fill(-57, 11, 57, 15, 0xFF2A2A38);
            g.fill(-57, 11, -57 + (int) (114 * hpAnim), 15, color(0));
            g.pose().popMatrix();
        }
        if (on[21]) {
            String time = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
            box(g, w / 2 - 22, 4, 44, 17);
            g.drawCenteredString(mc.font, time, w / 2, 9, color(0));
        }
        if (on[6]) {
            int my = 5;
            for (int i = 0; i < NAMES.length; i++) {
                if (anim[i] < 0.03f) continue;
                int tw = mc.font.width(NAMES[i]), x = w - (int) ((tw + 9) * anim[i]);
                g.fill(x, my, x + tw + 9, my + 11, 0xC00E0E16);
                g.fill(w - 2, my, w, my + 11, color(i * 5));
                text(g, NAMES[i], x + 4, my + 2, color(i * 5));
                my += 11;
            }
        }
        float hit = 1 - (now - hitTime) / 300f;
        if (on[11] && hit > 0) for (int sx = -1; sx <= 1; sx += 2)
            for (int sy = -1; sy <= 1; sy += 2)
                line(g, w / 2f + sx * 5, h / 2f + sy * 5, w / 2f + sx * 10 * k(11), h / 2f + sy * 10 * k(11),
                        alpha(0xFFFFFFFF, hit), 1);
        if (on[12] && p.getHealth() < 8) {
            float pulse = 0.25f + 0.15f * (float) Math.sin(now / 150.0);
            g.fillGradient(0, 0, w, h / 5, alpha(0xFFFF2030, pulse), 0x00FF2030);
            g.fillGradient(0, h - h / 5, w, h, 0x00FF2030, alpha(0xFFFF2030, pulse));
        }
        if (on[13]) {
            int totems = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                var item = p.getInventory().getItem(i);
                if (item.is(Items.TOTEM_OF_UNDYING)) totems += item.getCount();
            }
            if (totems > 0) {
                g.renderItem(Items.TOTEM_OF_UNDYING.getDefaultInstance(), w / 2 - 14, h / 2 + 14);
                text(g, "x" + totems, w / 2 + 3, h / 2 + 19, color(0));
            }
        }
        if (on[14] && goal != null) {
            double dx = goal.x - p.getX(), dz = goal.z - p.getZ();
            float angle = (float) (Math.atan2(-dx, dz) - Math.toRadians(p.getYRot()));
            g.pose().pushMatrix();
            g.pose().translate(w / 2f, h / 2f);
            g.pose().rotate(angle);
            g.pose().scale(k(14), k(14));
            for (int i = 0; i < 9; i++) g.fill(-i, -38 + i, i + 1, -37 + i, color(i * 3));
            g.pose().popMatrix();
            String s = String.format("Ивент: %.0f %.0f %.0f  (%.0f м)", goal.x, goal.y, goal.z, Math.hypot(dx, dz));
            int tw = mc.font.width(s);
            box(g, w / 2 - tw / 2 - 7, 24, tw + 14, 17);
            text(g, s, w / 2 - tw / 2, 29, 0xFFFFFFFF);
        }
    }

    private void key(GuiGraphics g, int x, int y, int w, String s, boolean down) {
        g.fill(x, y, x + w, y + 20, down ? color(x) : 0xC00E0E16);
        g.drawCenteredString(Minecraft.getInstance().font, s, x + w / 2, y + 6, down ? 0xFF000000 : 0xFFFFFFFF);
    }

    static class Menu extends Screen {
        private final long opened = System.currentTimeMillis();
        private final float[] knob = new float[NAMES.length];
        private static int cat = 3;

        Menu() {
            super(Component.literal("Saturn Visuals"));
        }

        private int left() { return width / 2 - 160; }

        private int top() { return height / 2 - 115; }

        private List<Integer> modules() {
            List<Integer> list = new ArrayList<>();
            for (int i = 0; i < NAMES.length; i++) if (CAT[i] == cat) list.add(i);
            return list;
        }

        private static boolean in(double mx, double my, int x, int y, int w) {
            return mx >= x && mx < x + w && my >= y && my < y + 18;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            float t = Math.min(1, (System.currentTimeMillis() - opened) / 250f);
            int x = left(), y = top();
            g.fill(0, 0, width, height, alpha(0xFF000000, t * 0.45f));
            g.pose().pushMatrix();
            g.pose().translate(0, (1 - t) * (1 - t) * 60);
            box(g, x, y, 320, 232);
            text(g, "SATURN VISUALS", x + 10, y + 9, color(0));
            for (int c = 0; c < CATS.length; c++) {
                int cy = y + 28 + c * 22;
                g.fill(x + 6, cy, x + 82, cy + 18, c == cat ? alpha(color(c * 8), 0.45f) : 0xFF181824);
                text(g, CATS[c], x + 13, cy + 5, 0xFFFFFFFF);
            }
            int row = 0;
            for (int i : modules()) {
                int ry = y + 28 + row++ * 20;
                knob[i] += ((on[i] ? 1 : 0) - knob[i]) * 0.2f;
                g.fill(x + 90, ry, x + 314, ry + 18, in(mx, my, x + 90, ry, 224) ? 0xFF262638 : 0xFF181824);
                text(g, NAMES[i], x + 97, ry + 5, on[i] ? 0xFFFFFFFF : 0xFF8888A0);
                if (HAS_SIZE[i]) text(g, SIZES[size[i]] + "%", x + 245, ry + 5, color(0));
                g.fill(x + 286, ry + 5, x + 308, ry + 14, mix(0xFF3A3A4C, color(i * 4), knob[i]));
                int kx = x + 287 + (int) (13 * knob[i]);
                g.fill(kx, ry + 6, kx + 7, ry + 13, 0xFFFFFFFF);
            }
            text(g, "Тема: " + THEMES[theme], x + 10, y + 196, color(0));
            text(g, "Сброс метки", x + 10, y + 214, 0xFF8888A0);
            text(g, "ЛКМ вкл/выкл, ПКМ размер", x + 100, y + 214, 0xFF666680);
            g.pose().popMatrix();
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
            int x = left(), y = top();
            for (int c = 0; c < CATS.length; c++)
                if (in(e.x(), e.y(), x + 6, y + 28 + c * 22, 76)) cat = c;
            int row = 0;
            for (int i : modules()) {
                if (!in(e.x(), e.y(), x + 90, y + 28 + row++ * 20, 224)) continue;
                if (e.button() == 1) {
                    if (HAS_SIZE[i]) size[i] = (size[i] + 1) % SIZES.length;
                } else on[i] = !on[i];
            }
            if (in(e.x(), e.y(), x + 6, y + 191, 80)) theme = (theme + 1) % THEMES.length;
            if (in(e.x(), e.y(), x + 6, y + 209, 80)) goal = null;
            return true;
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
