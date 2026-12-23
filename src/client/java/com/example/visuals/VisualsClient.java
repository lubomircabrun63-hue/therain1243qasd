package com.example.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CloudStatus;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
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
            "Nimbus", "Target Ring", "Hit Particles", "Hit Sound", "World Particles", "Night Vision", "Clock",
            "No Clouds", "No Shadows", "Low Distance", "Near Entities", "Zoom (C)",
            "Compass", "Session Time", "Speed Graph", "Held Count", "Durability Alert", "Food Info",
            "Death Point", "Nether Coords", "Arrow Count", "Gapple Count", "Day Counter", "Cooldowns",
            "Memory", "Combo", "Hit Distance", "Wings", "Orbs", "Footsteps", "Target Souls",
            "Custom Hands", "Swing Style", "Custom Fog", "Menu Style", "Hand Distance"};
    static final String[] CATS = {"Мир", "ПВП", "Визуалы", "Экран", "Буст FPS", "Инфо"};
    static final int[] CAT = {3,3,3,3,3,1,3,3,2,2,2,1,3,1,0,2,1,1,1,0,0,3,4,4,4,4,3,
            3,5,3,5,3,5,5,5,5,5,5,3,5,1,1,2,2,2,1,2,2,0,3,2};
    static final int[] SIZES = {50, 75, 100, 125, 150, 200};
    static final int[] size = new int[NAMES.length];
    static final boolean[] HAS_SIZE = new boolean[NAMES.length];
    static {
        for (int i : new int[]{7,8,9,10,11,14,15,16,17,18,19,42,43,45,46,47,48,50}) HAS_SIZE[i] = true;
    }
    static float k(int i) { return SIZES[size[i]] / 100f; }
    private boolean addedVision;
    private Integer oldFov;
    static final int[][] off = new int[11][2], rect = new int[11][4];
    private final List<Circle> steps = new ArrayList<>();
    private final ArrayDeque<Double> speeds = new ArrayDeque<>();
    private final long started = System.currentTimeMillis();
    private Vec3 death;
    private int combo, ticks;
    private long comboTime;
    private float reach;

    static void begin(GuiGraphics g, int id, int x, int y, int w, int h) {
        rect[id] = new int[]{x + off[id][0], y + off[id][1], w, h};
        g.pose().pushMatrix();
        g.pose().translate(off[id][0], off[id][1]);
    }

    static void end(GuiGraphics g) { g.pose().popMatrix(); }

    static final String[] DESC = {"Название и FPS", "Координаты и скорость", "Клавиши и CPS", "Броня на экране",
            "Активные зелья", "Здоровье цели", "Список функций", "Прицел по центру", "Шляпа (F5)",
            "Круги при прыжке", "Шлейф при беге", "Крестик при ударе", "Мало HP", "Сколько тотемов",
            "Стрелка на ивент", "Нимб (F5)", "Кольцо на цели", "Искры при ударе", "Звук удара",
            "Искры вокруг", "Видно в темноте", "Реальное время", "Убрать облака", "Убрать тени",
            "Прорисовка 8 чанков", "Мобы ближе", "Держи клавишу C",
            "Полоса сторон света", "Время в игре", "График скорости", "Предметов в руке", "Вещь ломается",
            "Голод и насыщение", "Где ты умер", "Координаты ада", "Запас стрел", "Яблоки", "День мира",
            "Перезарядка вещей", "Память Java", "Серия ударов", "Дистанция удара", "Крылья (F5)",
            "Шары вокруг (F5)", "Следы шагов", "Духи вокруг цели", "Размер предмета", "Стиль удара, ПКМ",
            "Дальность тумана", "Главное меню", "Руки ближе/дальше"};

    /** Меняет обычные настройки игры; выключение возвращает стандартные. */
    static void apply(int i) {
        var o = Minecraft.getInstance().options;
        if (i == 22) o.cloudStatus().set(on[i] ? CloudStatus.OFF : CloudStatus.FANCY);
        else if (i == 23) o.entityShadows().set(!on[i]);
        else if (i == 24) {
            o.renderDistance().set(on[i] ? 8 : 12);
            o.simulationDistance().set(on[i] ? 5 : 12);
        } else if (i == 25) o.entityDistanceScaling().set(on[i] ? 0.75 : 1.0);
        else return;
        o.save();
    }

    /** Прямоугольник со скруглёнными углами. */
    static void round(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int in = r - (int) Math.round(Math.sqrt(r * r - d * d));
            g.fill(x + in, y + i, x + w - in, y + i + 1, c);
            g.fill(x + in, y + h - i - 1, x + w - in, y + h - i, c);
        }
        g.fill(x, y + r, x + w, y + h - r, c);
    }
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
        titleScreen();
        KeyMapping zoom = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.visuals.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean hold = on[26] && zoom.isDown() && mc.screen == null;
            if (hold && oldFov == null) {
                oldFov = mc.options.fov().get();
                mc.options.fov().set(30);
            } else if (!hold && oldFov != null) {
                mc.options.fov().set(oldFov);
                oldFov = null;
            }
        });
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
        on[19] = on[20] = on[22] = on[23] = on[24] = on[25] = false;
        Arrays.fill(size, 2);
        for (int i = 28; i < on.length; i++) on[i] = i == 31 || i == 49;
        Properties p = new Properties();
        try (var in = Files.newInputStream(FILE)) {
            p.load(in);
            for (int i = 0; i < on.length; i++)
                on[i] = Boolean.parseBoolean(p.getProperty(NAMES[i], "" + on[i]));
            for (int i = 0; i < size.length; i++)
                size[i] = Math.floorMod(Integer.parseInt(p.getProperty(NAMES[i] + ".size", "2")), SIZES.length);
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), THEMES.length);
            for (int i = 0; i < off.length; i++) {
                off[i][0] = Integer.parseInt(p.getProperty("x" + i, "0"));
                off[i][1] = Integer.parseInt(p.getProperty("y" + i, "0"));
            }
        } catch (Exception ignored) { }
    }

    static void save() {
        Properties p = new Properties();
        for (int i = 0; i < on.length; i++) p.setProperty(NAMES[i], "" + on[i]);
        for (int i = 0; i < size.length; i++) p.setProperty(NAMES[i] + ".size", "" + size[i]);
        p.setProperty("theme", "" + theme);
        for (int i = 0; i < off.length; i++) {
            p.setProperty("x" + i, "" + off[i][0]);
            p.setProperty("y" + i, "" + off[i][1]);
        }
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
        round(g, x - 1, y - 1, w + 2, h + 2, 6, alpha(color(0), 0.18f));
        round(g, x, y, w, h, 5, 0xE012121C);
        for (int i = 6; i < w - 6; i++)
            g.fill(x + i, y, x + i + 1, y + 1, alpha(color(i / 3), 1 - Math.abs(i - w / 2f) / (w / 2f)));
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
        ticks++;
        if (p.isDeadOrDying()) death = p.position();
        double moved = Math.hypot(p.getX() - p.xOld, p.getZ() - p.zOld);
        speeds.add(moved * 20);
        while (speeds.size() > 60) speeds.poll();
        if (on[44] && ticks % 6 == 0 && p.onGround() && moved > 0.05)
            steps.add(new Circle(p.position().add(0, 0.02, 0), System.currentTimeMillis()));
        if (System.currentTimeMillis() - comboTime > 3000 || p.hurtTime > 0) combo = 0;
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
                hitTime = comboTime = System.currentTimeMillis();
                combo++;
                reach = p.distanceTo(target);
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
        steps.removeIf(c -> now - c.start() > 1500);
        for (Circle c : steps) circle(g, c.pos(), 0.18, 1 - (now - c.start()) / 1500f, 1);
        boolean third = !mc.options.getCameraType().isFirstPerson();
        if (on[42] && third) {
            double yaw = Math.toRadians(p.yBodyRot), flap = Math.sin(now / 250.0) * 0.25, z = k(42);
            Vec3 back = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw)), side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
            Vec3 root = p.getPosition(partial).add(back.scale(0.25)).add(0, p.getBbHeight() * 0.7, 0);
            float[] r = project(g, root.x, root.y, root.z);
            if (r != null) for (int dir = -1; dir <= 1; dir += 2) for (int i = 0; i <= 12; i++) {
                double f = i / 12.0, reachOut = (1.2 - f * 0.6) * z;
                Vec3 tip = root.add(side.scale(dir * reachOut)).add(back.scale(0.3 + flap * (1 - f)))
                        .add(0, (0.7 - f * 1.3 + flap) * z, 0);
                float[] t = project(g, tip.x, tip.y, tip.z);
                if (t != null) line(g, r[0], r[1], t[0], t[1], alpha(color(i * 4), 0.6f), 2);
            }
        }
        if (on[43] && third) orbit(g, p.getPosition(partial).add(0, 1, 0), 0.9 * k(43), now);
        if (on[45] && target != null) orbit(g, target.getPosition(partial).add(0, target.getBbHeight() / 2, 0),
                target.getBbWidth() * k(45), now * 2);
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

    private void orbit(GuiGraphics g, Vec3 c, double radius, long time) {
        for (int orb = 0; orb < 3; orb++) for (int tail = 0; tail < 10; tail++) {
            double a = time / 400.0 + orb * Math.PI * 2 / 3 - tail * 0.09;
            float[] s = project(g, c.x + Math.cos(a) * radius, c.y + Math.sin(a * 1.5) * 0.4, c.z + Math.sin(a) * radius);
            if (s == null) continue;
            int d = 6 - tail / 2;
            round(g, (int) s[0] - d / 2, (int) s[1] - d / 2, d, d, d / 2, alpha(color(orb * 30), 1 - tail / 10f));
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
            begin(g, 0, 5, y, mc.font.width(s) + 14, 17);
            box(g, 5, y, mc.font.width(s) + 14, 17);
            text(g, s, 12, y + 5, color(0));
            end(g);
            y += 21;
        }
        if (on[1]) {
            double speed = Math.hypot(p.getX() - p.xOld, p.getZ() - p.zOld) * 20;
            String s = String.format("XYZ %.0f %.0f %.0f  |  %.1f b/s", p.getX(), p.getY(), p.getZ(), speed);
            begin(g, 1, 5, y, mc.font.width(s) + 14, 17);
            box(g, 5, y, mc.font.width(s) + 14, 17);
            text(g, s, 12, y + 5, 0xFFFFFFFF);
            end(g);
            y += 21;
        }
        if (on[2]) {
            begin(g, 2, 5, y, 64, 64);
            key(g, 27, y, 20, "W", mc.options.keyUp.isDown());
            key(g, 5, y + 22, 20, "A", mc.options.keyLeft.isDown());
            key(g, 27, y + 22, 20, "S", mc.options.keyDown.isDown());
            key(g, 49, y + 22, 20, "D", mc.options.keyRight.isDown());
            key(g, 5, y + 44, 31, "L " + left.size(), l);
            key(g, 38, y + 44, 31, "R " + right.size(), r);
            end(g);
            y += 70;
        }
        begin(g, 3, 5, y, 110, 34);
        if (on[4]) for (var e : p.getActiveEffects()) {
            int sec = Math.max(0, e.getDuration() / 20);
            String s = e.getEffect().value().getDisplayName().getString() + " " + (e.getAmplifier() + 1)
                    + (e.isInfiniteDuration() ? "" : String.format("  %d:%02d", sec / 60, sec % 60));
            box(g, 5, y, mc.font.width(s) + 14, 15);
            text(g, s, 12, y + 4, 0xFFFFFFFF);
            y += 18;
        }
        end(g);
        if (on[3]) {
            int ay = h - 100;
            begin(g, 4, w - 24, ay, 20, 90);
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
                var item = p.getItemBySlot(slot);
                if (item.isEmpty()) continue;
                g.renderItem(item, w - 22, ay);
                g.renderItemDecorations(mc.font, item, w - 22, ay);
                ay += 18;
            }
            end(g);
        }
        targetAnim += ((on[5] && target != null ? 1 : 0) - targetAnim) * 0.15f;
        if (targetAnim > 0.05f && shown != null) {
            float part = Math.max(0, Math.min(1, shown.getHealth() / shown.getMaxHealth()));
            hpAnim += (part - hpAnim) * 0.1f;
            begin(g, 5, w / 2 + 20, h / 2 + 10, 130, 40);
            g.pose().pushMatrix();
            g.pose().translate(w / 2f + 85, h / 2f + 30);
            g.pose().scale(targetAnim, targetAnim);
            box(g, -65, -20, 130, 40);
            text(g, shown.getName().getString(), -57, -14, 0xFFFFFFFF);
            text(g, String.format("%.1f HP", shown.getHealth()), -57, -2, 0xFFBBBBBB);
            g.fill(-57, 11, 57, 15, 0xFF2A2A38);
            g.fill(-57, 11, -57 + (int) (114 * hpAnim), 15, color(0));
            g.pose().popMatrix();
            end(g);
        }
        if (on[21]) {
            String time = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
            begin(g, 7, w / 2 - 22, 4, 44, 17);
            box(g, w / 2 - 22, 4, 44, 17);
            g.drawCenteredString(mc.font, time, w / 2, 9, color(0));
            end(g);
        }
        if (on[6]) {
            int my = 5;
            begin(g, 6, w - 90, 5, 90, 100);
            for (int i = 0; i < NAMES.length; i++) {
                if (anim[i] < 0.03f || CAT[i] == 4 || my > h - 120) continue;
                int tw = mc.font.width(NAMES[i]), x = w - (int) ((tw + 9) * anim[i]);
                g.fill(x, my, x + tw + 9, my + 11, 0xC00E0E16);
                g.fill(w - 2, my, w, my + 11, color(i * 5));
                text(g, NAMES[i], x + 4, my + 2, color(i * 5));
                my += 11;
            }
            end(g);
        }
        extras(g, mc, w, h, now);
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

    private int count(net.minecraft.world.item.Item type) {
        var inv = Minecraft.getInstance().player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).is(type)) n += inv.getItem(i).getCount();
        return n;
    }

    private void extras(GuiGraphics g, Minecraft mc, int w, int h, long now) {
        var p = mc.player;
        var held = p.getMainHandItem();
        List<String> info = new ArrayList<>();
        long sec = (now - started) / 1000;
        if (on[28]) info.add(String.format("Сессия %d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60));
        if (on[30] && !held.isEmpty()) info.add("Всего в инвентаре: " + count(held.getItem()));
        if (on[32]) info.add(String.format("Голод %d  Насыщение %.1f", p.getFoodData().getFoodLevel(),
                p.getFoodData().getSaturationLevel()));
        if (on[33] && death != null) info.add(String.format("Смерть: %.0f %.0f %.0f", death.x, death.y, death.z));
        if (on[34]) info.add(String.format("Ад %.0f %.0f  |  Мир %.0f %.0f", p.getX() / 8, p.getZ() / 8,
                p.getX() * 8, p.getZ() * 8));
        if (on[35]) info.add("Стрелы: " + count(Items.ARROW));
        if (on[36]) info.add("Яблоки: " + count(Items.GOLDEN_APPLE) + " / зач. " + count(Items.ENCHANTED_GOLDEN_APPLE));
        if (on[37]) info.add("День " + mc.level.getDayTime() / 24000);
        if (on[39]) info.add("Память " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576 + " МБ");
        if (on[40] && combo > 1) info.add("Комбо x" + combo);
        if (on[41] && reach > 0) info.add(String.format("Удар с %.1f м", reach));
        int y = h - 40 - info.size() * 16;
        begin(g, 8, 5, y, 150, Math.max(16, info.size() * 16));
        for (String line : info) {
            box(g, 5, y, mc.font.width(line) + 14, 14);
            text(g, line, 12, y + 3, 0xFFFFFFFF);
            y += 16;
        }
        end(g);
        if (on[38]) {
            begin(g, 9, w / 2 - 90, h - 75, 180, 18);
            int x = w / 2 - 90;
            for (int i = 0; i < 9; i++, x += 20) {
                var item = p.getInventory().getItem(i);
                float cd = p.getCooldowns().getCooldownPercent(item, 0);
                if (cd <= 0) continue;
                g.renderItem(item, x + 2, h - 74);
                g.fill(x + 2, h - 58, x + 2 + (int) (16 * cd), h - 56, color(i * 8));
            }
            end(g);
        }
        if (on[27]) {
            begin(g, 10, w / 2 - 80, 24, 160, 14);
            box(g, w / 2 - 80, 24, 160, 14);
            String[] dirs = {"Ю", "ЮЗ", "З", "СЗ", "С", "СВ", "В", "ЮВ"};
            for (int i = 0; i < 8; i++) {
                float d = ((i * 45 - p.getYRot()) % 360 + 540) % 360 - 180;
                if (Math.abs(d) < 72) g.drawCenteredString(mc.font, dirs[i], w / 2 + (int) d, 27,
                        i % 2 == 0 ? color(i * 9) : 0xFF8888A0);
            }
            g.fill(w / 2, 36, w / 2 + 1, 40, 0xFFFFFFFF);
            end(g);
        }
        if (on[29]) {
            int x = w / 2 - 60, i = 0;
            for (double v : speeds) {
                g.fill(x + i * 2, h - 80 - (int) Math.min(30, v * 3), x + i * 2 + 1, h - 80, color(i));
                i++;
            }
        }
        if (on[31] && held.isDamageableItem() && held.getMaxDamage() - held.getDamageValue() < held.getMaxDamage() / 10)
            g.drawCenteredString(mc.font, "Предмет скоро сломается!", w / 2, h / 2 - 30, 0xFFFF5555);
    }

    private void key(GuiGraphics g, int x, int y, int w, String s, boolean down) {
        round(g, x, y, w, 20, 4, down ? color(x) : 0xD012121C);
        g.drawCenteredString(Minecraft.getInstance().font, s, x + w / 2, y + 6, down ? 0xFF000000 : 0xFFFFFFFF);
    }

    static class Menu extends Screen {
        private final long opened = System.currentTimeMillis();
        private final float[] knob = new float[NAMES.length], glow = new float[NAMES.length];
        private static int cat = 3;
        private float slider = cat;

        Menu() {
            super(Component.literal("Saturn Visuals"));
        }

        private int left() { return width / 2 - 200; }

        private int top() { return height / 2 - 118; }

        private static int page;

        private int pages() {
            int n = 0;
            for (int c : CAT) if (c == cat) n++;
            return Math.max(1, (n + 9) / 10);
        }

        private List<Integer> modules() {
            page = Math.min(page, pages() - 1);
            List<Integer> all = everything();
            return all.subList(page * 10, Math.min(all.size(), page * 10 + 10));
        }

        private List<Integer> everything() {
            List<Integer> list = new ArrayList<>();
            for (int i = 0; i < NAMES.length; i++) if (CAT[i] == cat) list.add(i);
            return list;
        }

        private int cardX(int n) { return left() + 100 + (n % 2) * 148; }

        private int cardY(int n) { return top() + 40 + (n / 2) * 37; }

        private static boolean in(double mx, double my, int x, int y, int w, int h) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            float t = Math.min(1, (System.currentTimeMillis() - opened) / 300f);
            float ease = 1 - (1 - t) * (1 - t) * (1 - t);
            int x = left(), y = top();
            g.fillGradient(0, 0, width, height, alpha(0xFF05050A, ease * 0.5f), alpha(color(0), ease * 0.25f));
            // звёзды на фоне
            long now = System.currentTimeMillis();
            for (int i = 0; i < 60; i++) {
                int sx = (int) ((i * 97 + now / (40 + i % 5 * 12)) % Math.max(1, width));
                int sy = (i * 53) % Math.max(1, height);
                g.fill(sx, sy, sx + 1 + i % 2, sy + 1 + i % 2, alpha(color(i), ease * 0.7f));
            }
            g.pose().pushMatrix();
            g.pose().translate(width / 2f, height / 2f);
            g.pose().scale(0.85f + 0.15f * ease, 0.85f + 0.15f * ease);
            g.pose().translate(-width / 2f, -height / 2f);
            for (int i = 4; i > 0; i--)
                round(g, x - i, y - i, 400 + i * 2, 236 + i * 2, 10 + i, alpha(color(i * 5), 0.07f));
            round(g, x, y, 400, 236, 10, 0xF20E0E17);
            round(g, x + 5, y + 5, 88, 226, 8, 0xFF151521);

            // логотип: планета с кольцом
            round(g, x + 14, y + 13, 14, 14, 7, color(0));
            line(g, x + 10, y + 25, x + 32, y + 14, color(30), 2);
            text(g, "SATURN", x + 37, y + 12, color(0));
            text(g, "visuals", x + 37, y + 22, 0xFF77778C);

            slider += (cat - slider) * 0.2f;
            round(g, x + 10, y + 40 + Math.round(slider * 24), 78, 21, 6, alpha(color(0), 0.35f));
            round(g, x + 10, y + 44 + Math.round(slider * 24), 3, 13, 1, color(0));
            for (int c = 0; c < CATS.length; c++)
                text(g, CATS[c], x + 19, y + 47 + c * 24, c == cat ? 0xFFFFFFFF : 0xFF8A8AA0);

            text(g, "Темы", x + 14, y + 190, 0xFF77778C);
            int current = theme;
            for (int i = 0; i < THEMES.length; i++) {
                theme = i;
                int dot = color(0);
                if (i == current) round(g, x + 11 + i * 16, y + 204, 12, 12, 6, 0xFFFFFFFF);
                round(g, x + 13 + i * 16, y + 206, 8, 8, 4, dot);
            }
            theme = current;

            text(g, CATS[cat], x + 102, y + 14, 0xFFFFFFFF);
            text(g, "Колесо: стр. " + (page + 1) + "/" + pages() + "  |  ПКМ настройка", x + 102, y + 25, 0xFF66667C);
            round(g, x + 240, y + 12, 74, 18, 6, 0xFF1C1C2A);
            text(g, "Двигать HUD", x + 244, y + 17, color(0));
            round(g, x + 318, y + 12, 74, 18, 6, 0xFF1C1C2A);
            text(g, "Сброс метки", x + 323, y + 17, 0xFFAAAABC);

            List<Integer> list = modules();
            for (int n = 0; n < list.size(); n++) {
                int i = list.get(n), cx = cardX(n), cy = cardY(n);
                knob[i] += ((on[i] ? 1 : 0) - knob[i]) * 0.2f;
                glow[i] += ((in(mx, my, cx, cy, 144, 33) ? 1 : 0) - glow[i]) * 0.2f;
                round(g, cx - 1, cy - 1, 146, 35, 7, alpha(color(i * 4), 0.08f + 0.5f * glow[i] + 0.2f * knob[i]));
                round(g, cx, cy, 144, 33, 6, mix(0xFF171724, 0xFF222234, glow[i]));
                text(g, NAMES[i], cx + 8, cy + 6, mix(0xFF9999AE, 0xFFFFFFFF, knob[i]));
                g.pose().pushMatrix();
                g.pose().translate(cx + 8, cy + 20);
                g.pose().scale(0.75f, 0.75f);
                text(g, DESC[i] + (HAS_SIZE[i] ? "  " + (i == 47 ? "№" + (size[i] % 3 + 1) : SIZES[size[i]] + "%") : ""), 0, 0, 0xFF6E6E86);
                g.pose().popMatrix();
                round(g, cx + 115, cy + 6, 22, 11, 5, mix(0xFF34344A, color(i * 4), knob[i]));
                round(g, cx + 117 + Math.round(11 * knob[i]), cy + 8, 7, 7, 3, 0xFFFFFFFF);
            }
            g.pose().popMatrix();
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
            int x = left(), y = top();
            for (int c = 0; c < CATS.length; c++)
                if (in(e.x(), e.y(), x + 10, y + 40 + c * 24, 78, 21)) {
                    cat = c;
                    page = 0;
                }
            for (int i = 0; i < THEMES.length; i++)
                if (in(e.x(), e.y(), x + 11 + i * 16, y + 204, 14, 14)) theme = i;
            if (in(e.x(), e.y(), x + 318, y + 12, 74, 18)) goal = null;
            if (in(e.x(), e.y(), x + 240, y + 12, 74, 18)) {
                minecraft.setScreen(new Editor());
                return true;
            }
            List<Integer> list = modules();
            for (int n = 0; n < list.size(); n++) {
                int i = list.get(n);
                if (!in(e.x(), e.y(), cardX(n), cardY(n), 144, 33)) continue;
                if (e.button() == 1) {
                    if (HAS_SIZE[i]) size[i] = (size[i] + 1) % SIZES.length;
                } else {
                    on[i] = !on[i];
                    apply(i);
                }
            }
            return true;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double sx, double sy) {
            page = Math.max(0, Math.min(pages() - 1, page - (int) Math.signum(sy)));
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

    static class Editor extends Screen {
        private int held = -1;
        private double lastX, lastY;

        Editor() {
            super(Component.literal("HUD"));
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            g.drawCenteredString(font, "Тащи рамки мышкой. ПКМ: сброс. ESC: сохранить", width / 2, height / 2 - 40, color(0));
            for (int[] r : rect) {
                if (r[2] > 0) round(g, r[0], r[1], r[2], r[3], 4, alpha(color(0), 0.25f));
            }
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
            for (int i = 0; i < rect.length; i++) {
                int[] r = rect[i];
                if (e.x() < r[0] || e.x() > r[0] + r[2] || e.y() < r[1] || e.y() > r[1] + r[3]) continue;
                if (e.button() == 1) off[i] = new int[2];
                else held = i;
                lastX = e.x();
                lastY = e.y();
                break;
            }
            return true;
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
            if (held >= 0) {
                int mx = (int) (e.x() - lastX), my = (int) (e.y() - lastY);
                off[held][0] += mx;
                off[held][1] += my;
                lastX += mx;
                lastY += my;
            }
            return true;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent e) {
            held = -1;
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

    public static float fogEnd() { return on[48] ? 64 * k(48) : 0; }

    /** Положение, размер и анимация предмета в руке. */
    public static void hand(PoseStack pose, int side, float swing) {
        if (on[50]) pose.translate(side * 0.08f, 0, (k(50) - 1) * 0.5f);
        float wave = (float) Math.sin(swing * Math.PI);
        pose.translate(side * 0.5f, -0.4f, -0.7f);
        if (on[46]) pose.scale(k(46), k(46), k(46));
        if (on[47]) switch (size[47] % 3) {
            case 0 -> pose.mulPose(Axis.ZP.rotationDegrees(side * wave * 60));
            case 1 -> pose.mulPose(Axis.YP.rotationDegrees(side * swing * 360));
            default -> pose.translate(0, 0, -wave * 0.4f);
        }
        pose.translate(-side * 0.5f, 0.4f, 0.7f);
    }

    /** Украшения и кнопка в главном меню. */
    static void titleScreen() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof TitleScreen)) return;
            Screens.getButtons(screen).add(Button.builder(Component.literal("✦ Saturn Visuals"),
                    b -> client.setScreen(new Menu())).bounds(8, h - 46, 110, 20).build());
            ScreenEvents.afterRender(screen).register((sc, g, mx, my, delta) -> {
                if (!on[49]) return;
                long now = System.currentTimeMillis();
                for (int i = 0; i < 70; i++) {
                    int x = (int) ((i * 89 + now / (30 + i % 6 * 10)) % Math.max(1, w));
                    int y = (int) ((i * 47 + now / (60 + i % 4 * 20)) % Math.max(1, h));
                    g.fill(x, y, x + 1 + i % 2, y + 1 + i % 2, alpha(color(i), 0.7f));
                }
                int bob = (int) (Math.sin(now / 500.0) * 3);
                box(g, 8, 8 + bob, 124, 34);
                round(g, 17, 18 + bob, 14, 14, 7, color(0));
                line(g, 13, 30 + bob, 35, 19 + bob, color(30), 2);
                text(g, "SATURN VISUALS", 42, 16 + bob, color(0));
                text(g, "добро пожаловать", 42, 27 + bob, 0xFF9999AE);
            });
        });
    }
}
