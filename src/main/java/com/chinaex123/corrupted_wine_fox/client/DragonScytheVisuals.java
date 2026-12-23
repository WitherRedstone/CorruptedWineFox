package com.chinaex123.corrupted_wine_fox.client;

import com.chinaex123.corrupted_wine_fox.CorruptedWineFox;
import com.chinaex123.corrupted_wine_fox.init.CWFItems;
import com.chinaex123.corrupted_wine_fox.item.DragonScytheCombat;
import com.chinaex123.corrupted_wine_fox.item.DragonScytheCombo;
import com.chinaex123.corrupted_wine_fox.network.DragonScytheNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = CorruptedWineFox.MODID, value = Dist.CLIENT)
public final class DragonScytheVisuals {
    private static final Map<Player, Motion> PLAYING = new WeakHashMap<>();
    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(.51f, .09f, 1), 1.15f);
    private static final DustParticleOptions PEARL = new DustParticleOptions(new Vector3f(.97f, .74f, 1), .74f);

    private record Motion(int step, int start, float yaw, float pitch) {
        float age(Player player, float partial) {
            return player.tickCount - start + partial;
        }

        float power(float age) {
            float value = Math.clamp(Math.min(age / (step == 3 ? 5f : 3f),
                    (DragonScytheCombo.length(step) - age) / (step == 3 ? 5f : 4f)), 0f, 1f);
            return value * value * (3 - 2 * value);
        }
    }

    public static void receive(DragonScytheNetwork.Slash packet) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(packet.entity()) instanceof Player player) {
            PLAYING.put(player, new Motion(packet.step(), player.tickCount, packet.yaw(), packet.pitch()));
        }
    }

    @SubscribeEvent
    public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        var player = Minecraft.getInstance().player;
        if (!event.isAttack() || player == null || !DragonScytheCombat.equipped(player) || player.isUsingItem()) {
            return;
        }
        event.setSwingHand(false);
        event.setCanceled(true);
        PacketDistributor.sendToServer(new DragonScytheNetwork.Click());
    }

    @SubscribeEvent
    public static void trails(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null) {
            PLAYING.clear();
            return;
        }
        if (game.isPaused()) {
            return;
        }
        PLAYING.entrySet().removeIf(entry -> {
            Player player = entry.getKey();
            Motion motion = entry.getValue();
            int age = player.tickCount - motion.start;
            if (player.level() != game.level || player.isRemoved() || !DragonScytheCombat.equipped(player)
                    || player.isUsingItem() || age >= DragonScytheCombo.length(motion.step)) {
                return true;
            }
            boolean spin = motion.step == 3;
            if (age < (spin ? 5 : 3) || age > (spin ? 16 : 8)) {
                return false;
            }
            Vec3 eye = player.getEyePosition();
            double eyeHeight = player.getEyeHeight();
            for (int point = 0; point < 9; point++) {
                double time = age + point / 9.0;
                double progress = DragonScytheCombo.progress(motion.step, time);
                double swing = motion.yaw + DragonScytheCombo.angle(motion.step, time);
                Vec3 direction = Vec3.directionFromRotation(motion.pitch, (float) swing);
                double radius = spin ? 3.55 : 3.0;
                double wobble = spin ? .15 * Math.sin(Math.toRadians(swing) * 2) : 0;
                double heightOffset = spin ? 1.13 + wobble - eyeHeight : 2.14 - progress * 1.85 - eyeHeight;
                for (int band = 0; band < 2; band++) {
                    double size = radius - band * .22;
                    double px = eye.x + direction.x * size;
                    double py = eye.y + direction.y * size + heightOffset + band * .045;
                    double pz = eye.z + direction.z * size;
                    game.level.addParticle(band == 0 ? PEARL : VIOLET, px, py, pz, 0, 0, 0);
                    if (band == 0 && point % 4 == 0) {
                        double angle = Math.toRadians(swing);
                        game.level.addParticle(ParticleTypes.END_ROD, px, py, pz,
                                -Math.sin(angle) * .04, .025, Math.cos(angle) * .04);
                    }
                }
            }
            return false;
        });
    }

    public static void arms(Player player, HumanoidModel<?> model, float partial) {
        Motion motion = PLAYING.get(player);
        if (motion == null) {
            return;
        }
        float age = motion.age(player, partial);
        float power = motion.power(age);
        float progress = (float) DragonScytheCombo.progress(motion.step, age);
        boolean spin = motion.step == 3;
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        var main = left ? model.leftArm : model.rightArm;
        var free = left ? model.rightArm : model.leftArm;
        float cross = spin ? .75f : (float) Math.toRadians(DragonScytheCombo.angle(motion.step, age));
        float pitch = (float) Math.toRadians(player.getXRot()) * power;
        main.xRot += power * ((spin ? -1.49f : -2.43f + 1.79f * progress) - main.xRot) + pitch;
        main.yRot += power * (cross * .88f - main.yRot);
        main.zRot += power * ((left ? -.24f : .24f) - main.zRot);
        free.xRot += power * (-.78f - free.xRot) + pitch;
        free.zRot += power * ((left ? .81f : -.81f) - free.zRot);
        model.body.yRot += cross * power * .31f;
        model.body.xRot += power * (spin ? .15f : .22f * progress);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void turn(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        Motion motion = PLAYING.get(player);
        if (motion == null || motion.step != 3) {
            return;
        }
        float age = motion.age(player, event.getPartialTick());
        event.getPoseStack().pushPose();
        event.getPoseStack().mulPose(Axis.YP.rotationDegrees(-(float) DragonScytheCombo.angle(3, age)));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void restore(RenderPlayerEvent.Post event) {
        Motion motion = PLAYING.get(event.getEntity());
        if (motion != null && motion.step == 3) {
            event.getPoseStack().popPose();
        }
    }

    @SubscribeEvent
    public static void firstPerson(RenderHandEvent event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || event.getHand() != InteractionHand.MAIN_HAND
                || !event.getItemStack().is(CWFItems.DRAGON_SCYTHE.get())) {
            return;
        }
        Motion motion = PLAYING.get(player);
        if (motion == null) {
            return;
        }
        float age = motion.age(player, event.getPartialTick());
        float power = motion.power(age);
        float progress = (float) DragonScytheCombo.progress(motion.step, age);
        boolean spin = motion.step == 3;
        float sweep = spin ? (float) Math.sin(progress * Math.PI * 2) : (float) DragonScytheCombo.angle(motion.step, age) / 76;
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        float side = left ? -1 : 1;
        event.setCanceled(true);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(.56 * side * (1 - power) + sweep * .52 * power,
                -.52 + power * (spin ? .22 : .51 - .53 * progress), -.72 - .23 * power);
        pose.mulPose(Axis.ZP.rotationDegrees(-sweep * power * 58));
        pose.mulPose(Axis.XP.rotationDegrees((spin ? 68 : progress * 84 - 30) * power));
        game.getItemRenderer().renderStatic(player, event.getItemStack(),
                left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                left, pose, event.getMultiBufferSource(), player.level(), event.getPackedLight(),
                OverlayTexture.NO_OVERLAY, player.getId());
        pose.popPose();
    }
}
