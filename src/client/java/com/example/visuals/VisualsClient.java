package com.example.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;

public class VisualsClient implements ClientModInitializer {
    private boolean enabled = true;
    private boolean wasOnGround, wasLeft, wasRight;
    private final ArrayDeque<Long> left = new ArrayDeque<>();
    private final ArrayDeque<Long> right = new ArrayDeque<>();

    @Override
    public void onInitializeClient() {
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.visuals.toggle", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggle.consumeClick()) enabled = !enabled;
            if (enabled) effects(mc);
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visuals", "hud"),
                (g, delta) -> draw(g));
    }

    /** Круг при прыжке и след при беге. Видно только тебе. */
    private void effects(Minecraft mc) {
        var p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) return;

        if (wasOnGround && !p.onGround() && p.getDeltaMovement().y > 0) {
            for (int i = 0; i < 32; i++) {
                double a = Math.PI * 2 * i / 32;
                mc.level.addParticle(ParticleTypes.END_ROD,
                        p.getX() + Math.cos(a) * 0.4, p.getY() + 0.1, p.getZ() + Math.sin(a) * 0.4,
                        Math.cos(a) * 0.08, 0, Math.sin(a) * 0.08);
            }
        }
        wasOnGround = p.onGround();

        if (p.isSprinting()) {
            mc.level.addParticle(ParticleTypes.WITCH, p.getX(), p.getY() + 0.1, p.getZ(), 0, 0, 0);
        }
    }

    private void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || mc.player == null || mc.options.hideGui) return;

        long now = System.currentTimeMillis();
        boolean l = mc.options.keyAttack.isDown();
        boolean r = mc.options.keyUse.isDown();
        if (l && !wasLeft) left.add(now);
        if (r && !wasRight) right.add(now);
        wasLeft = l;
        wasRight = r;
        while (!left.isEmpty() && now - left.peek() > 1000) left.poll();
        while (!right.isEmpty() && now - right.peek() > 1000) right.poll();

        int color = java.awt.Color.HSBtoRGB((now % 6000) / 6000f, 0.6f, 1f); // радуга
        var p = mc.player;

        g.fill(5, 5, 150, 41, 0xAA101018);
        g.fill(5, 5, 7, 41, color);
        g.drawString(mc.font, "VISUALS | " + mc.getFps() + " FPS", 12, 11, color, true);
        g.drawString(mc.font, String.format("XYZ: %.0f %.0f %.0f", p.getX(), p.getY(), p.getZ()),
                12, 27, 0xFFFFFFFF, true);

        int y = 48;
        key(g, 27, y, 20, "W", mc.options.keyUp.isDown(), color);
        key(g, 5, y + 22, 20, "A", mc.options.keyLeft.isDown(), color);
        key(g, 27, y + 22, 20, "S", mc.options.keyDown.isDown(), color);
        key(g, 49, y + 22, 20, "D", mc.options.keyRight.isDown(), color);
        key(g, 5, y + 44, 31, "L " + left.size(), l, color);
        key(g, 38, y + 44, 31, "R " + right.size(), r, color);
    }

    private void key(GuiGraphics g, int x, int y, int w, String text, boolean down, int color) {
        Minecraft mc = Minecraft.getInstance();
        g.fill(x, y, x + w, y + 20, down ? color : 0xAA101018);
        g.drawCenteredString(mc.font, text, x + w / 2, y + 6, down ? 0xFF000000 : 0xFFFFFFFF);
    }
}
