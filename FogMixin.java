package com.example.visuals.mixin;
import com.example.visuals.VisualsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogMixin {
    @Inject(method = "setupFog", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"))
    private void saturn$fog(CallbackInfoReturnable<Vector4f> cir, @Local FogData fog) {
        float end = VisualsClient.fogEnd();
        if (end > 0) {
            fog.environmentalStart = end * 0.25f;
            fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
        }
    }
}
