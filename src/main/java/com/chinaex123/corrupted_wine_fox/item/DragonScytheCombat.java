package com.chinaex123.corrupted_wine_fox.item;

import com.chinaex123.corrupted_wine_fox.init.CWFItems;
import com.chinaex123.corrupted_wine_fox.network.DragonScytheNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

public final class DragonScytheCombat {
    private static final WeakHashMap<ServerPlayer, DragonScytheCombat> STATES = new WeakHashMap<>();
    private final Set<Integer> struck = new HashSet<>();
    private int step;
    private int started;
    private boolean queued;
    private float yaw;
    private float pitch;
    private ItemStack weapon;

    private DragonScytheCombat() {
    }

    public static boolean equipped(Player player) {
        return player.isAlive() && !player.isSpectator() && player.getMainHandItem().is(CWFItems.DRAGON_SCYTHE.get());
    }

    public static void blockVanillaAttack(AttackEntityEvent event) {
        if (equipped(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    public static void click(ServerPlayer player) {
        if (!equipped(player) || player.isUsingItem() || player.getCooldowns().isOnCooldown(CWFItems.DRAGON_SCYTHE.get())) {
            return;
        }
        DragonScytheCombat state = STATES.computeIfAbsent(player, ignored -> new DragonScytheCombat());
        int elapsed = player.tickCount - state.started;
        if (state.step != 0 && elapsed < DragonScytheCombo.length(state.step)) {
            if (elapsed >= DragonScytheCombo.length(state.step) - 5 && state.step < 3) {
                state.queued = true;
            }
            return;
        }
        if (player.getAttackStrengthScale(0.5f) < .85f) {
            return;
        }
        state.begin(player);
    }

    private void begin(ServerPlayer player) {
        step = DragonScytheCombo.next(step, player.tickCount - started);
        started = player.tickCount;
        queued = false;
        yaw = player.getYRot();
        pitch = player.getXRot();
        weapon = player.getMainHandItem();
        struck.clear();
        player.resetAttackStrengthTicker();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new DragonScytheNetwork.Slash(player.getId(), step, yaw, pitch));
    }

    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        DragonScytheCombat state = STATES.get(player);
        if (state == null) {
            return;
        }
        if (!equipped(player) || player.isUsingItem() || player.getMainHandItem() != state.weapon
                || player.getCooldowns().isOnCooldown(CWFItems.DRAGON_SCYTHE.get())) {
            STATES.remove(player);
            return;
        }
        int elapsed = player.tickCount - state.started;
        if (state.queued && elapsed >= DragonScytheCombo.length(state.step)) {
            state.begin(player);
            return;
        }
        if (elapsed > DragonScytheCombo.length(state.step) + 14) {
            STATES.remove(player);
        } else if (DragonScytheCombo.active(state.step, elapsed)) {
            state.strike(player, elapsed);
        }
    }

    private void strike(ServerPlayer player, int elapsed) {
        boolean spin = step == 3;
        if (elapsed == 5 || spin && elapsed == 11) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                    1.1f, spin ? .68f : step == 1 ? 1.15f : .92f);
        }
        double reach = spin ? 3.9 : 3.45;
        double swingAngle = spin ? DragonScytheCombo.angle(step, elapsed) : 0;
        Vec3 forward = Vec3.directionFromRotation(this.pitch, this.yaw + (float) swingAngle);
        Vec3 origin = player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D);
        double minDot = Math.cos(Math.toRadians(spin ? 34 : 70));
        boolean damaged = false;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(reach, reach, reach))) {
            if (target == player || !target.isAlive() || target.isSpectator() || !target.isAttackable()
                    || target.isInvulnerable() || player.isAlliedTo(target)) {
                continue;
            }
            if (target instanceof Player other && !player.canHarmPlayer(other)) {
                continue;
            }
            if (struck.contains(target.getId()) || !player.hasLineOfSight(target)) {
                continue;
            }
            Vec3 offset = target.getBoundingBox().getCenter().subtract(origin);
            double length = offset.length();
            if (length > reach + target.getBbWidth() * .5) {
                continue;
            }
            Vec3 directionToTarget = length > 1.0E-5 ? offset.scale(1.0 / length) : forward;
            if (directionToTarget.dot(forward) < minDot) {
                continue;
            }
            struck.add(target.getId());
            float amount = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * (spin ? 1.5f : step == 2 ? 1.1f : 1f);
            Vec3 horizontal = new Vec3(directionToTarget.x, 0, directionToTarget.z);
            double horizontalLength = horizontal.length();
            if (horizontalLength > 1.0E-5) {
                horizontal = horizontal.scale(1.0 / horizontalLength);
            } else {
                horizontal = new Vec3(0, 0, 1);
            }
            if (target.hurt(player.damageSources().playerAttack(player), amount)) {
                target.knockback(spin ? .72 : .2, -horizontal.x, -horizontal.z);
                damaged = true;
            }
        }
        if (damaged && !player.isCreative()) {
            weapon.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
    }
}
