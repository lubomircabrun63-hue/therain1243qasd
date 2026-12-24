package com.example.visuals.mixin;
import com.example.visuals.VisualsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class HandMixin {
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int saturn$light(int light) {
        return VisualsClient.handLight(light);
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void saturn$before(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
            float swing, ItemStack item, float equip, PoseStack pose, SubmitNodeCollector nodes, int light,
            CallbackInfo ci) {
        pose.pushPose();
        VisualsClient.hand(pose, hand == InteractionHand.MAIN_HAND ? 1 : -1, swing);
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void saturn$after(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
            float swing, ItemStack item, float equip, PoseStack pose, SubmitNodeCollector nodes, int light,
            CallbackInfo ci) {
        pose.popPose();
    }
}
