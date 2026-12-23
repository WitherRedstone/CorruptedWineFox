package com.chinaex123.corrupted_wine_fox.mixin.client;

import com.chinaex123.corrupted_wine_fox.client.DragonScytheVisuals;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void cwf$dragonScythePose(LivingEntity entity, float stride, float amount, float age, float headYaw, float headPitch,
                              CallbackInfo callback) {
        if (entity instanceof Player player) {
            DragonScytheVisuals.arms(player, (HumanoidModel<?>) (Object) this, age - player.tickCount);
        }
    }
}
