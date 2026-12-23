package com.chinaex123.corrupted_wine_fox.entity;

import com.chinaex123.corrupted_wine_fox.CorruptedWineFox;
import com.chinaex123.corrupted_wine_fox.config.CWFConfig;
import com.chinaex123.corrupted_wine_fox.entity.ai.CorruptedWineFoxBossAttackGoal;
import com.chinaex123.corrupted_wine_fox.init.CWFEntities;
import com.chinaex123.corrupted_wine_fox.init.CWFItems;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.entity.mobs.goals.PatrolNearLocationGoal;
import io.redspace.ironsspellbooks.entity.mobs.goals.melee.AttackAnimationData;
import io.redspace.ironsspellbooks.entity.mobs.wizards.fire_boss.FireBossMoveControl;
import io.redspace.ironsspellbooks.entity.mobs.wizards.fire_boss.NotIdioticNavigation;
import io.redspace.ironsspellbooks.spells.ender.TeleportSpell;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

import java.util.*;
import java.util.function.Supplier;

public class CorruptedWineFoxBossEntity extends AbstractBossEntity {

    public static final float MAX_BOSS_HEALTH = 600.0F;

    public static float getConfiguredMaxHealth() {
        return (float) Math.max(20.0D, CWFConfig.MAX_HEALTH.get());
    }

    public static float getConfiguredSecondPhaseHealth() {
        float max = getConfiguredMaxHealth();
        return Mth.clamp(CWFConfig.SECOND_PHASE_HEALTH.get().floatValue(), 1.0F, max - 1.0F);
    }

    public static float getConfiguredThirdPhaseHealth() {
        float second = getConfiguredSecondPhaseHealth();
        return Mth.clamp(CWFConfig.THIRD_PHASE_HEALTH.get().floatValue(), 1.0F, second - 1.0F);
    }

    private static final int TRANSITION_TIME = 200;
    /** 三阶段全部法术强度 +5% */
    private static final ResourceLocation THIRD_PHASE_SPELL_POWER_ID =
            ResourceLocation.fromNamespaceAndPath(CorruptedWineFox.MODID, "third_phase_spell_power");
    private static final double THIRD_PHASE_SPELL_POWER_BONUS = 0.05D;
    /** 转阶段升空时的扩张圆环特效时间窗口 */
    private static final int RING_EFFECT_START_TICK = 130;
    private static final int RING_EFFECT_END_TICK = 170;

    // attack 0.375s：手臂在 0.25s 完全伸展，命中帧 5 tick（剩 3）
    private static final AttackAnimationData ATTACK_QUICK = new AttackAnimationData(8, "attack", 3);
    // attack_cross 1.25s：两段躯干挥转峰值 0.45s / 0.7s，命中帧 9 / 14 tick（剩 16 / 11）
    private static final AttackAnimationData ATTACK_CROSS = new AttackAnimationData(25, "attack_cross", 16, 11);
    // attack_foxfire 1.9s：双手前推 1.1s，命中帧 22 tick（剩 16）
    private static final AttackAnimationData ATTACK_FOXFIRE = new AttackAnimationData(38, "attack_foxfire", 16);
    // attack_tail_spin 1.6s：0.4~0.8s 旋转扫过正面，命中帧 10 tick / 0.5s（剩 22）
    private static final AttackAnimationData ATTACK_TAIL_SPIN = new AttackAnimationData(32, "attack_tail_spin", 22);
    // attack_skyfall 2.1s：1.15s 落地，命中帧 23 tick（剩 19）
    private static final AttackAnimationData ATTACK_SKYFALL = new AttackAnimationData(42, "attack_skyfall", 19);

    private static final List<AttackAnimationData> FIRST_PHASE_MOVESET = List.of(
            ATTACK_QUICK,
            ATTACK_CROSS,
            ATTACK_TAIL_SPIN);

    private static final List<AttackAnimationData> SECOND_PHASE_MOVESET = List.of(
            ATTACK_QUICK,
            ATTACK_CROSS,
            ATTACK_FOXFIRE,
            ATTACK_TAIL_SPIN);

    private static final List<AttackAnimationData> THIRD_PHASE_MOVESET = List.of(
            ATTACK_QUICK,
            ATTACK_CROSS,
            ATTACK_FOXFIRE,
            ATTACK_TAIL_SPIN,
            ATTACK_SKYFALL);

    private static final String BOSS_TEAM_NAME = "corrupted_wine_fox_boss_family";

    private CorruptedWineFoxBossAttackGoal attackGoal;

    private boolean isClone;
    private int cloneLifetime;
    private int cloneSummonCooldown;
    private int shadowstepCooldown;
    private int mirrorTheftCooldown;
    private int lifeDrainCooldown;
    private int lifestealCooldown;
    private int adaptationTicks;
    private String adaptationSignature = "";
    private String lastDamageSignature = "";
    private int repeatedDamageCount;
    private int recentHits;
    private boolean transitionPlayed;
    /** 是否是从存档/NBT 读出来的（有 Health 存档才保留残血，新召唤的一律补满到配置上限） */
    private boolean loadedFromSave;
    private double transitionTargetY = Double.NaN;
    private final Set<UUID> activeClones = new HashSet<>();

    public CorruptedWineFoxBossEntity(EntityType<? extends CorruptedWineFoxBossEntity> type, Level level) {
        super(type, level);
        this.moveControl = new FireBossMoveControl(this);
        this.applyConfiguredHealth();
        // 父类构造器是按属性表里的 MAX_BOSS_HEALTH=600 设的初始血量，配置改大后要把当前血量补满到配置上限
        this.setHealth(this.getMaxHealth());
    }

    private void applyConfiguredHealth() {
        AttributeInstance attribute = this.getAttribute(Attributes.MAX_HEALTH);
        if (attribute != null) {
            attribute.setBaseValue(this.isClone ? CWFConfig.CLONE_MAX_HEALTH.get().floatValue() : getConfiguredMaxHealth());
        }
        if (this.getHealth() > this.getMaxHealth()) {
            this.setHealth(this.getMaxHealth());
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_BOSS_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.26D)
                .add(Attributes.ARMOR, 20.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 8.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5D)
                .add(Attributes.ATTACK_KNOCKBACK, 1.0D)
                .add(Attributes.ENTITY_INTERACTION_RANGE, 3.0D)
                .add(AttributeRegistry.MAX_MANA, 600.0D)
                .add(AttributeRegistry.MANA_REGEN, 12.0D)
                .add(AttributeRegistry.SPELL_POWER, 1.0D);
    }

    @Override
    protected int resolveCastVisual(AbstractSpell spell) {
        // 持续类：走 channel start -> loop -> end 三段施法动作
        if (spell.getCastType() == CastType.CONTINUOUS
                || spell == SpellRegistry.FIREBALL_SPELL.get()
                || spell == SpellRegistry.THUNDERSTORM_SPELL.get()) {
            return CAST_VISUAL_CHANNEL;
        }
        // 横扫：斩击/环绕类
        if (spell == SpellRegistry.BLOOD_SLASH_SPELL.get()
                || spell == SpellRegistry.SHADOW_SLASH.get()
                || spell == SpellRegistry.ECHOING_STRIKES_SPELL.get()
                || spell == SpellRegistry.HEAT_SURGE_SPELL.get()) {
            return CAST_VISUAL_SWEEP;
        }
        // 高举召唤：瞬移、控制、增益、闪避、治疗类
        if (spell == SpellRegistry.BLOOD_STEP_SPELL.get()
                || spell == SpellRegistry.TELEPORT_SPELL.get()
                || spell == SpellRegistry.ARCANE_SHACKLE_SPELL.get()
                || spell == SpellRegistry.ICE_SPIKES_SPELL.get()
                || spell == SpellRegistry.EVASION_SPELL.get()
                || spell == SpellRegistry.CHARGE_SPELL.get()
                || spell == SpellRegistry.HEAL_SPELL.get()
                || spell == SpellRegistry.GREATER_HEAL_SPELL.get()) {
            return CAST_VISUAL_SUMMON;
        }
        // 双手重型：高威力弹道/射线/范围
        if (spell == SpellRegistry.ARROW_VOLLEY_SPELL.get()
                || spell == SpellRegistry.WITHER_SKULL_SPELL.get()
                || spell == SpellRegistry.SUNBEAM_SPELL.get()
                || spell == SpellRegistry.RAY_OF_FROST_SPELL.get()
                || spell == SpellRegistry.FIRECRACKER_SPELL.get()) {
            return CAST_VISUAL_BURST;
        }
        // 单手快速：常规弹道/瞬间伤害
        if (spell == SpellRegistry.MAGIC_MISSILE_SPELL.get()
                || spell == SpellRegistry.FIREBOLT_SPELL.get()
                || spell == SpellRegistry.ICICLE_SPELL.get()
                || spell == SpellRegistry.CHAIN_LIGHTNING_SPELL.get()
                || spell == SpellRegistry.LIGHTNING_BOLT_SPELL.get()
                || spell == SpellRegistry.ACUPUNCTURE_SPELL.get()) {
            return CAST_VISUAL_SHOT;
        }
        return super.resolveCastVisual(spell);
    }

    @SafeVarargs
    private static List<AbstractSpell> spellsOf(Supplier<? extends AbstractSpell>... suppliers) {
        List<AbstractSpell> spells = new ArrayList<>();
        for (Supplier<? extends AbstractSpell> supplier : suppliers) {
            AbstractSpell spell = supplier == null ? null : supplier.get();
            if (spell == null || spell == SpellRegistry.none()) {
                CorruptedWineFox.LOGGER.warn("Missing Iron's Spells entry {}, skipped", supplier);
                continue;
            }
            spells.add(spell);
        }
        return spells;
    }

    @Override
    protected void registerGoals() {
        this.registerFirstPhaseGoals();
    }

    private void registerFirstPhaseGoals() {
        this.clearGoals();
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.attackGoal = this.createAttackGoal(FIRST_PHASE_MOVESET, 1.15D, 28, 44,
                spellsOf(
                        SpellRegistry.BLOOD_SLASH_SPELL,      // 猩红斩击
                        SpellRegistry.ACUPUNCTURE_SPELL,      // 猩红刺狱
                        SpellRegistry.SHADOW_SLASH,           // 暗影斩击
                        SpellRegistry.MAGIC_MISSILE_SPELL,    // 魔法飞弹
                        SpellRegistry.ARROW_VOLLEY_SPELL      // 万箭齐发
                ),
                spellsOf(
                        SpellRegistry.BLOOD_STEP_SPELL        // 血步
                ),
                spellsOf(
                        SpellRegistry.FIREBALL_SPELL          // 火球术（穿插）
                ),
                spellsOf(
                        SpellRegistry.ARCANE_SHACKLE_SPELL,   // 奥术镣铐
                        SpellRegistry.ECHOING_STRIKES_SPELL,  // 回响打击
                        SpellRegistry.HEAT_SURGE_SPELL,       // 焰涌
                        SpellRegistry.ICE_SPIKES_SPELL        // 冰霜尖刺
                ),
                40, 70);
        this.goalSelector.addGoal(2, this.attackGoal);
        this.goalSelector.addGoal(6, new PatrolNearLocationGoal(this, 32.0F, 0.9D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 8, true, false,
                living -> living instanceof Enemy && !this.isAlliedTo(living)));
    }

    private void registerSecondPhaseGoals() {
        this.clearGoals();
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.attackGoal = this.createAttackGoal(SECOND_PHASE_MOVESET, 1.25D, 20, 34,
                spellsOf(
                        SpellRegistry.WITHER_SKULL_SPELL,     // 凋零之首
                        SpellRegistry.FIRECRACKER_SPELL,      // 烟火四射
                        SpellRegistry.FIREBOLT_SPELL,         // 火焰箭
                        SpellRegistry.ICICLE_SPELL,           // 冰锥
                        SpellRegistry.RAY_OF_FROST_SPELL      // 冰霜射线
                ),
                spellsOf(
                        SpellRegistry.TELEPORT_SPELL          // 传送术
                ),
                spellsOf(
                        SpellRegistry.FIREBALL_SPELL          // 火球术
                ),
                spellsOf(
                        SpellRegistry.EVASION_SPELL,          // 末影闪避
                        SpellRegistry.ECHOING_STRIKES_SPELL,  // 回响打击
                        SpellRegistry.HEAL_SPELL,             // 治疗
                        SpellRegistry.ICE_SPIKES_SPELL        // 冰霜尖刺
                ),
                30, 55);
        this.goalSelector.addGoal(2, this.attackGoal);
        this.goalSelector.addGoal(6, new PatrolNearLocationGoal(this, 32.0F, 1.0D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16.0F));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 8, true, false,
                living -> living instanceof Enemy && !this.isAlliedTo(living)));
    }

    private void registerThirdPhaseGoals() {
        this.clearGoals();
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.attackGoal = this.createAttackGoal(THIRD_PHASE_MOVESET, 1.4D, 12, 24,
                spellsOf(
                        SpellRegistry.WITHER_SKULL_SPELL,     // 凋零之首
                        SpellRegistry.FIRECRACKER_SPELL,      // 烟火四射
                        SpellRegistry.SUNBEAM_SPELL,          // 烈阳射线
                        SpellRegistry.ICICLE_SPELL,           // 冰锥
                        SpellRegistry.RAY_OF_FROST_SPELL,     // 冰霜射线
                        SpellRegistry.CHAIN_LIGHTNING_SPELL,  // 连锁闪电
                        SpellRegistry.LIGHTNING_BOLT_SPELL    // 落雷
                ),
                spellsOf(),
                spellsOf(
                        SpellRegistry.THUNDERSTORM_SPELL,     // 雷暴
                        SpellRegistry.FIREBALL_SPELL          // 火球术
                ),
                spellsOf(
                        SpellRegistry.ARCANE_SHACKLE_SPELL,   // 奥术镣铐
                        SpellRegistry.ECHOING_STRIKES_SPELL,  // 回响打击
                        SpellRegistry.EVASION_SPELL,          // 末影闪避
                        SpellRegistry.HEAL_SPELL,             // 治疗
                        SpellRegistry.CHARGE_SPELL            // 超负荷
                ),
                18, 34);
        this.goalSelector.addGoal(2, this.attackGoal);
        this.goalSelector.addGoal(6, new PatrolNearLocationGoal(this, 32.0F, 1.0D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 20.0F));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 8, true, false,
                living -> living instanceof Enemy && !this.isAlliedTo(living)));
    }

    private CorruptedWineFoxBossAttackGoal createAttackGoal(List<AttackAnimationData> moveset, double speed, int intervalMin,
                                                            int intervalMax, List<AbstractSpell> attack,
                                                            List<AbstractSpell> teleport, List<AbstractSpell> continuous,
                                                            List<AbstractSpell> support,
                                                            int spellCooldownMin, int spellCooldownMax) {
        CorruptedWineFoxBossAttackGoal goal = new CorruptedWineFoxBossAttackGoal(this, moveset, speed, intervalMin, intervalMax);
        goal.setMeleeAttackInverval(10, 30);
        goal.setMeleeMovespeedModifier(1.5F);
        goal.setSpellQuality(1.0F, 2.0F);
        goal.setSpells(attack, List.of(), continuous, support);
        goal.setAttackSpells(attack);
        goal.setTeleportSpells(teleport);
        goal.setContinuousSpells(continuous);
        goal.setSupportSpells(support);
        goal.setSpellCooldownRange(spellCooldownMin, spellCooldownMax);
        return goal;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.isDeadOrDying()) {
            return;
        }

        this.tickCooldowns();

        if (this.isClone) {
            this.tickClone();
            return;
        }

        int phase = this.getPhase();
        if (phase != Phases.Transitioning.ordinal()) {
            int desired = this.getDesiredPhase();
            if (desired > phase) {
                this.changePhase(desired);
                phase = this.getPhase();
            }
        }

        switch (phase) {
            case 1 -> this.tickSecondPhase();
            case 2 -> this.tickTransition();
            case 3 -> this.tickThirdPhase();
            default -> {
            }
        }
    }

    private int getDesiredPhase() {
        if (this.getHealth() <= getConfiguredThirdPhaseHealth()) {
            return Phases.ThirdPhase.ordinal();
        }
        if (this.getHealth() <= getConfiguredSecondPhaseHealth()) {
            return Phases.SecondPhase.ordinal();
        }
        return Phases.FirstPhase.ordinal();
    }

    private void changePhase(int desired) {
        if (desired == Phases.ThirdPhase.ordinal() && !this.transitionPlayed) {
            this.transitionPlayed = true;
            this.setPhase(Phases.Transitioning.ordinal());
            return;
        }
        this.setPhase(desired);
    }

    private void tickCooldowns() {
        if (this.recentHits > 0) {
            this.recentHits--;
        }
        if (this.adaptationTicks > 0) {
            this.adaptationTicks--;
            if (this.adaptationTicks == 0) {
                this.adaptationSignature = "";
            }
        }
        if (this.cloneSummonCooldown > 0) {
            this.cloneSummonCooldown--;
        }
        if (this.shadowstepCooldown > 0) {
            this.shadowstepCooldown--;
        }
        if (this.mirrorTheftCooldown > 0) {
            this.mirrorTheftCooldown--;
        }
        if (this.lifeDrainCooldown > 0) {
            this.lifeDrainCooldown--;
        }
        if (this.lifestealCooldown > 0) {
            this.lifestealCooldown--;
        }
    }

    private void tickClone() {
        if (--this.cloneLifetime <= 0) {
            this.playSound(SoundEvents.WITHER_DEATH, 0.8F, 1.7F);
            this.discard();
            return;
        }
        LivingEntity target = this.getTarget();
        if (target != null && this.distanceToSqr(target) < 3.0D * 3.0D) {
            Vec3 away = this.position().subtract(target.position()).normalize().scale(0.06D);
            this.push(away.x, 0.0D, away.z);
        }
    }

    private void tickSecondPhase() {
        Player target = this.getTarget() instanceof Player player ? player
                : this.level().getNearestPlayer(this, 32.0D);
        if (target != null && this.shadowstepCooldown <= 0 && !this.isCasting() && !this.isCastingVisual()
                && this.distanceToSqr(target) > 8.0D * 8.0D) {
            if (this.shadowstepBehind(target)) {
                this.shadowstepCooldown = CWFConfig.SHADOWSTEP_COOLDOWN.get();
            }
        }

        if (this.cloneSummonCooldown <= 0 && this.countActiveClones() < CWFConfig.MAX_CLONES_PHASE_TWO.get()) {
            try {
                this.summonClones(1, CWFConfig.CLONE_LIFETIME.get());
            } catch (RuntimeException exception) {
                CorruptedWineFox.LOGGER.error("Failed to summon a corrupted wine fox clone", exception);
            }
            this.cloneSummonCooldown = CWFConfig.CLONE_COOLDOWN_PHASE_TWO.get();
        }
    }

    private void tickThirdPhase() {
        this.ensurePermanentResistance();
        this.applyThirdPhaseSpellPower();
        Player target = this.getTarget() instanceof Player player ? player
                : this.level().getNearestPlayer(this, 32.0D);
        if (target == null) {
            return;
        }

        if (this.mirrorTheftCooldown <= 0 && this.distanceToSqr(target) < 18.0D * 18.0D) {
            if (this.tryMirrorTheft(target)) {
                this.mirrorTheftCooldown = CWFConfig.MIRROR_THEFT_COOLDOWN.get();
            }
        }

        if (this.lifeDrainCooldown <= 0) {
            this.lifeDrain();
            this.lifeDrainCooldown = CWFConfig.LIFE_DRAIN_COOLDOWN.get();
        }

        if (this.cloneSummonCooldown <= 0 && this.countActiveClones() < CWFConfig.MAX_CLONES_PHASE_THREE.get()) {
            try {
                this.summonClones(1, CWFConfig.CLONE_LIFETIME.get());
            } catch (RuntimeException exception) {
                CorruptedWineFox.LOGGER.error("Failed to summon a corrupted wine fox clone", exception);
            }
            this.cloneSummonCooldown = CWFConfig.CLONE_COOLDOWN_PHASE_THREE.get();
        }
    }

    private void lifeDrain() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        float healed = 0.0F;
        for (Player player : serverLevel.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(8.0D))) {
            if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
                continue;
            }
            if (player.hurt(this.damageSources().magic(), 4.0F)) {
                healed += 4.0F;
            }
            serverLevel.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0D, player.getZ(),
                    10, 0.3D, 0.6D, 0.3D, 0.02D);
        }
        if (healed > 0.0F) {
            this.heal(Math.min(healed, 12.0F));
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.2D, this.getZ(),
                    16, 0.4D, 0.7D, 0.4D, 0.02D);
        }
    }

    public void onMeleeHit(LivingEntity target) {
        // 近战吸血只在一、二阶段生效（三阶段飞行只施法不近战）
        int phase = this.getPhase();
        boolean meleePhase = phase == Phases.FirstPhase.ordinal() || phase == Phases.SecondPhase.ordinal();
        if (!meleePhase || this.level().isClientSide || this.lifestealCooldown > 0) {
            return;
        }
        float hearts = CWFConfig.MELEE_LIFESTEAL_HEARTS.get().floatValue();
        if (hearts <= 0.0F || this.getHealth() >= this.getMaxHealth()) {
            return;
        }
        this.heal(hearts * 2.0F);
        this.lifestealCooldown = CWFConfig.MELEE_LIFESTEAL_COOLDOWN.get() * 20;
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, target.getX(), target.getY() + 1.0D,
                    target.getZ(), 8, 0.3D, 0.5D, 0.3D, 0.02D);
        }
    }

    private int countActiveClones() {
        if (this.level() instanceof ServerLevel serverLevel) {
            this.activeClones.removeIf(uuid -> {
                Entity entity = serverLevel.getEntity(uuid);
                return !(entity instanceof CorruptedWineFoxBossEntity boss) || !boss.isClone || !boss.isAlive();
            });
        } else {
            this.activeClones.clear();
        }
        return this.activeClones.size();
    }

    private void summonClones(int count, int lifetime) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LivingEntity currentTarget = this.getTarget();

        for (int index = 0; index < count; index++) {
            CorruptedWineFoxBossEntity clone = CWFEntities.CORRUPTED_WINE_FOX.get().create(serverLevel);
            if (clone == null) {
                continue;
            }

            clone.isClone = true;
            clone.cloneLifetime = lifetime;
            clone.skipSpawnAnimation();
            if (this.getCustomName() != null) {
                clone.setCustomName(this.getCustomName().copy());
            }
            clone.setCustomNameVisible(false);

            setBaseValue(clone, Attributes.MAX_HEALTH, CWFConfig.CLONE_MAX_HEALTH.get().floatValue());
            setBaseValue(clone, Attributes.ATTACK_DAMAGE, CWFConfig.CLONE_ATTACK_DAMAGE.get().floatValue());
            setBaseValue(clone, Attributes.MOVEMENT_SPEED, 0.3D);
            clone.setHealth(CWFConfig.CLONE_MAX_HEALTH.get().floatValue());

            double angle = (Math.PI * 2.0D / count) * index + this.random.nextDouble() * 0.7D;
            double radius = 3.5D + this.random.nextDouble() * 1.5D;
            double x = this.getX() + Math.cos(angle) * radius;
            double z = this.getZ() + Math.sin(angle) * radius;
            // 三阶段 Boss 在空中，分身要落到落点正下方的地面生成，不然会从 3~5 格高空摔下来扣血
            double baseY = this.isFlying()
                    ? serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z))
                    : this.getY();
            double y = baseY;
            for (double dy : new double[]{0.0D, 1.0D, -1.0D, 2.0D}) {
                double candidateY = baseY + dy;
                if (serverLevel.noCollision(clone, clone.getBoundingBox()
                        .move(x - clone.getX(), candidateY - clone.getY(), z - clone.getZ()))) {
                    y = candidateY;
                    break;
                }
            }

            clone.moveTo(x, y, z, this.getYRot(), 0.0F);
            clone.resetFallDistance();
            serverLevel.addFreshEntity(clone);
            clone.joinBossTeam();
            if (currentTarget != null) {
                clone.setTarget(currentTarget);
            }
            if (clone.getAttackGoal() != null) {
                // 分身只按第一阶段池子行动，不再单独塞治疗
                clone.getAttackGoal().setSupportSpells(List.of());
            }
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1.0D, z, 24, 0.4D, 0.8D, 0.4D, 0.1D);
            this.activeClones.add(clone.getUUID());
        }

        this.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.0F, 0.6F);
    }

    private static void setBaseValue(LivingEntity entity, Holder<Attribute> attribute, double value) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    public boolean isClone() {
        return this.isClone;
    }

    /** 击杀掉落法术卷轴用的法术池：Boss 三个阶段会用到的全部法术（去重）。 */
    public static List<AbstractSpell> getDropSpellPool() {
        return spellsOf(
                // 一阶段
                SpellRegistry.BLOOD_SLASH_SPELL,
                SpellRegistry.ACUPUNCTURE_SPELL,
                SpellRegistry.SHADOW_SLASH,
                SpellRegistry.MAGIC_MISSILE_SPELL,
                SpellRegistry.ARROW_VOLLEY_SPELL,
                SpellRegistry.BLOOD_STEP_SPELL,
                SpellRegistry.FIREBALL_SPELL,
                SpellRegistry.ARCANE_SHACKLE_SPELL,
                SpellRegistry.ECHOING_STRIKES_SPELL,
                SpellRegistry.HEAT_SURGE_SPELL,
                SpellRegistry.ICE_SPIKES_SPELL,
                // 二阶段
                SpellRegistry.WITHER_SKULL_SPELL,
                SpellRegistry.FIRECRACKER_SPELL,
                SpellRegistry.FIREBOLT_SPELL,
                SpellRegistry.ICICLE_SPELL,
                SpellRegistry.RAY_OF_FROST_SPELL,
                SpellRegistry.TELEPORT_SPELL,
                SpellRegistry.EVASION_SPELL,
                SpellRegistry.HEAL_SPELL,
                // 三阶段
                SpellRegistry.SUNBEAM_SPELL,
                SpellRegistry.CHAIN_LIGHTNING_SPELL,
                SpellRegistry.LIGHTNING_BOLT_SPELL,
                SpellRegistry.CHARGE_SPELL,
                SpellRegistry.THUNDERSTORM_SPELL
        );
    }

    private boolean shadowstepBehind(Player target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        Vec3 look = target.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() < 1.0E-4D) {
            return false;
        }
        horizontal = horizontal.normalize();
        Vec3 behind = target.position().subtract(horizontal.scale(3.0D));
        double baseY = this.isFlying()
                ? serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(behind.x), Mth.floor(behind.z)) + FLY_HEIGHT
                : target.getY();

        for (double dy : new double[]{0.0D, 1.0D, -1.0D, 2.0D}) {
            double candidateY = baseY + dy;
            if (!serverLevel.noCollision(this, this.getBoundingBox()
                    .move(behind.x - this.getX(), candidateY - this.getY(), behind.z - this.getZ()))) {
                continue;
            }
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(),
                    28, 0.4D, 0.8D, 0.4D, 0.12D);
            this.teleportTo(behind.x, candidateY, behind.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.resetFallDistance();
            this.getMoveControl().setWantedPosition(behind.x, candidateY, behind.z, 0.0D);
            serverLevel.sendParticles(ParticleTypes.PORTAL, behind.x, candidateY + 1.0D, behind.z,
                    32, 0.4D, 0.8D, 0.4D, 0.15D);
            this.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.2F, 0.7F);
            this.getNavigation().stop();
            this.getLookControl().setLookAt(target, 60.0F, 60.0F);
            return true;
        }
        return false;
    }

    @Override
    public boolean setTeleportLocationBehindTarget(int distance) {
        if (!this.isFlying()) {
            return super.setTeleportLocationBehindTarget(distance);
        }
        LivingEntity target = this.getTarget();
        if (target == null) {
            return false;
        }
        Vec3 look = target.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() < 1.0E-4D) {
            return false;
        }
        Vec3 behind = target.position().subtract(horizontal.normalize().scale(distance));
        double baseY = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING,
                Mth.floor(behind.x), Mth.floor(behind.z)) + FLY_HEIGHT;
        for (double dy : new double[]{0.0D, 1.0D, -1.0D, 2.0D}) {
            Vec3 candidate = new Vec3(behind.x, baseY + dy + 0.1D, behind.z);
            if (this.level().noCollision(this, this.getBoundingBox().move(candidate.subtract(this.position())))) {
                this.getMagicData().setAdditionalCastData(new TeleportSpell.TeleportData(candidate));
                return true;
            }
        }
        return false;
    }

    private boolean tryMirrorTheft(Player target) {
        List<MobEffectInstance> candidates = new ArrayList<>();
        for (MobEffectInstance effect : target.getActiveEffects()) {
            MobEffect mobEffect = effect.getEffect().value();
            if (!mobEffect.isBeneficial() || mobEffect.isInstantenous() || effect.getDuration() <= 0) {
                continue;
            }
            candidates.add(effect);
        }
        Collections.shuffle(candidates, new java.util.Random(this.random.nextLong()));

        for (MobEffectInstance stolen : candidates) {
            Holder<MobEffect> holder = stolen.getEffect();
            MobEffectInstance existing = this.getEffect(holder);
            if (existing != null && existing.isInfiniteDuration()) {
                continue;
            }
            int duration = Mth.randomBetweenInclusive(this.random, 600, 1200);
            int amplifier = stolen.getAmplifier();
            if (existing != null) {
                amplifier = Math.max(amplifier, existing.getAmplifier());
            }
            target.removeEffect(holder);
            this.addEffect(new MobEffectInstance(holder, duration, amplifier, false, true, true));
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.2D, this.getZ(),
                        18, 0.4D, 0.7D, 0.4D, 0.02D);
            }
            this.playSound(SoundEvents.SOUL_ESCAPE.value(), 1.0F, 0.8F);
            return true;
        }
        return false;
    }

    private float applyDamageAdaptation(DamageSource source, float amount) {
        String signature = source.getMsgId();

        if (this.adaptationTicks > 0 && signature.equals(this.adaptationSignature)) {
            amount *= 0.65F;
        }

        if (signature.equals(this.lastDamageSignature)) {
            this.repeatedDamageCount++;
        } else {
            this.lastDamageSignature = signature;
            this.repeatedDamageCount = 1;
        }

        if (this.repeatedDamageCount >= 3 && !signature.equals(this.adaptationSignature)) {
            this.adaptationSignature = signature;
            this.adaptationTicks = this.getPhase() >= Phases.ThirdPhase.ordinal() ? 220 : 160;
            this.repeatedDamageCount = 0;
            this.playSound(SoundEvents.ANVIL_LAND, 1.0F, 0.5F);
        }
        return amount;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        // 分身不摔血：三阶段高空召唤、落点被挡等情况下也绝不扣血
        if (this.isClone) {
            this.resetFallDistance();
            return false;
        }
        return super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && this.isSpawnProtected() && !ignoresBossProtection(source)) {
            return false;
        }
        boolean interrupted = !this.level().isClientSide && this.isCastingHealSpell();
        if (!this.level().isClientSide && !this.isClone) {
            this.recentHits = Math.min(this.recentHits + 2, 40);
            amount = this.applyDamageAdaptation(source, amount);
        }
        boolean damaged = super.hurt(source, amount);
        if (damaged && interrupted && this.isCasting()) {
            this.playSound(SoundEvents.FIRE_EXTINGUISH, 1.0F, 0.7F);
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.2D, this.getZ(),
                        16, 0.4D, 0.6D, 0.4D, 0.02D);
            }
        }
        return damaged;
    }

    private boolean isCastingHealSpell() {
        if (!this.isCasting()) {
            return false;
        }
        SpellData casting = this.getMagicData().getCastingSpell();
        if (casting == null) {
            return false;
        }
        AbstractSpell spell = casting.getSpell();
        return spell == SpellRegistry.HEAL_SPELL.get() || spell == SpellRegistry.GREATER_HEAL_SPELL.get();
    }

    public boolean wantsDefensiveSpell() {
        return this.recentHits >= 6;
    }

    public boolean wantsHealSpell() {
        return !this.isClone && this.getHealth() <= CWFConfig.LOW_HEALTH_THRESHOLD.get().floatValue();
    }

    @Override
    protected boolean shouldApplyDamageCap() {
        return !this.isClone;
    }

    @Override
    protected float getBossBarProgress() {
        float max = getConfiguredMaxHealth();
        if (!CWFConfig.USE_PHASE_BARS.get()) {
            return Mth.clamp(this.getHealth() / Math.max(1.0F, max), 0.0F, 1.0F);
        }
        float second = getConfiguredSecondPhaseHealth();
        float third = getConfiguredThirdPhaseHealth();
        float floor;
        float span;
        switch (this.getPhase()) {
            case 0 -> {
                floor = second;
                span = max - second;
            }
            case 1 -> {
                floor = third;
                span = second - third;
            }
            default -> {
                floor = 0.0F;
                span = third;
            }
        }
        return Mth.clamp((this.getHealth() - floor) / Math.max(1.0F, span), 0.0F, 1.0F);
    }

    @Override
    protected boolean showsBossBar() {
        return !this.isClone;
    }

    @Override
    protected LookControl createLookControl() {
        return new LookControl(this) {
            @Override
            protected float rotateTowards(float from, float to, float maxDelta) {
                return super.rotateTowards(from, to, maxDelta * 2.5F);
            }

            @Override
            protected boolean resetXRotOnTick() {
                return getTarget() == null;
            }
        };
    }

    @Override
    protected @NotNull PathNavigation createNavigation(Level level) {
        return new NotIdioticNavigation(this, level);
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!this.level().isClientSide) {
            this.applyConfiguredHealth();
            if (!this.loadedFromSave) {
                // 新召唤：按配置最大血量补满（覆盖任何在构造后把血量按 600 初始化的路径）
                this.setHealth(this.getMaxHealth());
            }
            this.joinBossTeam();
            this.updateHeldWeapon();
        }
    }

    /** 地面阶段（一、二阶段）手持蚀月龙镰挥砍，转阶段升空后空手（镰刀消失）。 */
    private void updateHeldWeapon() {
        boolean holdScythe = !this.isFlying() && this.getPhase() != Phases.Transitioning.ordinal();
        this.setItemSlot(EquipmentSlot.MAINHAND,
                holdScythe ? new ItemStack(CWFItems.DRAGON_SCYTHE.get()) : ItemStack.EMPTY);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    private void joinBossTeam() {
        Scoreboard scoreboard = this.level().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(BOSS_TEAM_NAME);
        if (team == null) {
            team = scoreboard.addPlayerTeam(BOSS_TEAM_NAME);
            team.setAllowFriendlyFire(false);
            team.setSeeFriendlyInvisibles(true);
        }
        scoreboard.addPlayerToTeam(this.getScoreboardName(), team);
    }

    @Override
    public void die(DamageSource source) {
        if (this.isClone) {
            this.playSound(SoundEvents.WITHER_DEATH, 0.8F, 1.7F);
            this.discard();
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 1.0D, this.getZ(),
                    80, 0.6D, 1.2D, 0.6D, 0.05D);
        }
        this.discardAllClones();
        super.die(source);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (!this.isClone) {
            this.discardAllClones();
        }
        super.remove(reason);
    }

    private void discardAllClones() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            this.activeClones.clear();
            return;
        }
        for (UUID uuid : this.activeClones) {
            Entity entity = serverLevel.getEntity(uuid);
            if (entity instanceof CorruptedWineFoxBossEntity clone && clone.isClone) {
                serverLevel.sendParticles(ParticleTypes.SOUL, clone.getX(), clone.getY() + 1.0D, clone.getZ(),
                        20, 0.4D, 0.8D, 0.4D, 0.03D);
                clone.playSound(SoundEvents.WITHER_DEATH, 0.8F, 1.7F);
                clone.discard();
            }
        }
        this.activeClones.clear();
    }

    private void ensurePermanentResistance() {
        MobEffectInstance current = this.getEffect(MobEffects.DAMAGE_RESISTANCE);
        boolean valid = current != null
                && current.isInfiniteDuration()
                && current.getAmplifier() >= 2
                && current.isVisible()
                && current.showIcon();
        if (valid) {
            return;
        }
        if (current != null) {
            this.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        }
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, -1, 2, false, true, true));
    }

    private void applyThirdPhaseSpellPower() {
        AttributeInstance attribute = this.getAttribute(AttributeRegistry.SPELL_POWER);
        if (attribute != null && attribute.getModifier(THIRD_PHASE_SPELL_POWER_ID) == null) {
            attribute.addPermanentModifier(new AttributeModifier(THIRD_PHASE_SPELL_POWER_ID,
                    THIRD_PHASE_SPELL_POWER_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    private void removeThirdPhaseSpellPower() {
        AttributeInstance attribute = this.getAttribute(AttributeRegistry.SPELL_POWER);
        if (attribute != null) {
            attribute.removeModifier(THIRD_PHASE_SPELL_POWER_ID);
        }
    }

    @Override
    protected void onPhaseChanged(int oldPhase, int newPhase) {
        if (this.level().isClientSide) {
            return;
        }

        this.bossEvent.setName(this.buildBossName());
        this.updateHeldWeapon();

        if (newPhase == Phases.FirstPhase.ordinal()) {
            this.setNoGravity(false);
            this.bossEvent.setColor(BossEvent.BossBarColor.BLUE);
            this.bossEvent.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
            this.removeEffect(MobEffects.DAMAGE_RESISTANCE);
            this.removeThirdPhaseSpellPower();
            this.registerFirstPhaseGoals();
        } else if (newPhase == Phases.SecondPhase.ordinal()) {
            this.setNoGravity(false);
            this.bossEvent.setColor(BossEvent.BossBarColor.PINK);
            this.bossEvent.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
            this.removeEffect(MobEffects.DAMAGE_RESISTANCE);
            this.removeThirdPhaseSpellPower();
            this.registerSecondPhaseGoals();
            if (oldPhase == Phases.FirstPhase.ordinal()) {
                this.playSound(SoundEvents.WITHER_AMBIENT, 2.0F, 0.8F);
            }
        } else if (newPhase == Phases.Transitioning.ordinal()) {
            this.removeThirdPhaseSpellPower();
            this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
            this.bossEvent.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
            this.phaseTransitionTimer = TRANSITION_TIME;
            this.transitionTargetY = this.getHoverTargetY();
            this.setNoGravity(true);
            this.clearGoals();
            this.goalSelector.addGoal(0, new FloatGoal(this));
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);

            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.0D, this.getZ(),
                        3, 0.5D, 0.5D, 0.5D, 0.0D);
                this.spawnRingOfLightning(serverLevel, 8, 5.0D);
            }
            this.playSound(SoundEvents.WITHER_AMBIENT, 2.0F, 0.6F);
        } else if (newPhase == Phases.ThirdPhase.ordinal()) {
            this.setNoGravity(true);
            this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
            this.bossEvent.setOverlay(BossEvent.BossBarOverlay.NOTCHED_10);
            this.registerThirdPhaseGoals();
            this.serverTriggerAnimation("");
            this.ensurePermanentResistance();
            this.applyThirdPhaseSpellPower();
            if (oldPhase == Phases.Transitioning.ordinal()) {
                this.playSound(SoundEvents.WITHER_SPAWN, 2.0F, 0.7F);
                if (this.level() instanceof ServerLevel serverLevel) {
                    this.spawnRingOfLightning(serverLevel, 12, 7.0D);
                }
            }
        }
    }

    private void tickTransition() {
        this.phaseTransitionTimer--;

        if (Double.isNaN(this.transitionTargetY)) {
            this.transitionTargetY = this.getHoverTargetY();
        }
        int remaining = Math.max(1, this.phaseTransitionTimer);
        double dy = this.transitionTargetY - this.getY();
        if (Math.abs(dy) > 1.0E-3D) {
            double step = Mth.clamp(dy / remaining, -0.4D, 0.4D);
            this.move(MoverType.SELF, new Vec3(0.0D, step, 0.0D));
        }
        this.setDeltaMovement(Vec3.ZERO);
        this.resetFallDistance();

        Player nearest = this.level().getNearestPlayer(this, 32.0D);
        if (nearest != null) {
            this.getLookControl().setLookAt(nearest, 30.0F, 30.0F);
        }

        if (this.level() instanceof ServerLevel serverLevel) {
            int elapsedTransition = TRANSITION_TIME - this.phaseTransitionTimer;
            if (elapsedTransition >= RING_EFFECT_START_TICK && elapsedTransition <= RING_EFFECT_END_TICK) {
                this.spawnTransitionExpandingRing(serverLevel, elapsedTransition);
            }
            if (this.phaseTransitionTimer == TRANSITION_TIME - 20 || this.phaseTransitionTimer == 60
                    || this.phaseTransitionTimer == 1) {
                this.spawnRingOfLightning(serverLevel, 8, 6.0D);
                this.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 2.0F, 0.8F);
            }
        }

        if (this.phaseTransitionTimer <= 0) {
            this.setPhase(Phases.ThirdPhase.ordinal());
        }
    }

    /**
     * 转阶段升空时以 Boss 为中心向外炸开的球形特效：紫色尘埃 + 末地烛白色粒子 + 传送门紫色碎点。
     * 球面粒子带沿法线向外的初速，速度按"在窗口结束时飞到约 10.5 格"来算，粒子只往外飞、壳内不留粒子，
     * 整体像一个不断膨胀的爆炸球壳；中心随 Boss 升空移动。
     */
    private void spawnTransitionExpandingRing(ServerLevel level, int elapsedTransition) {
        double progress = Mth.clamp(
                (elapsedTransition - RING_EFFECT_START_TICK)
                        / (double) (RING_EFFECT_END_TICK - RING_EFFECT_START_TICK),
                0.0D, 1.0D);
        // 先快后慢的扩散曲线
        double eased = 1.0D - (1.0D - progress) * (1.0D - progress);
        double radius = 0.8D + eased * 8.6D;
        double cx = this.getX();
        double cy = this.getY() + 1.1D;
        double cz = this.getZ();
        double spin = elapsedTransition * 0.14D;

        // 壳层粒子外扩初速：按剩余时间算出「窗口结束时刚好飞到 10.5 格」所需速度，粒子随壳一起走、不会留在里面
        int ticksLeft = Math.max(1, RING_EFFECT_END_TICK - elapsedTransition);
        double travel = Math.max(0.25D, 10.5D - radius);
        double baseSpeed = Mth.clamp(travel * 0.02D / (1.0D - Math.pow(0.98D, ticksLeft)), 0.12D, 0.5D);

        DustParticleOptions purple = new DustParticleOptions(new Vector3f(0.62F, 0.25F, 1.0F), 1.7F);
        DustParticleOptions bright = new DustParticleOptions(new Vector3f(0.86F, 0.58F, 1.0F), 1.35F);

        // 纬度层仰角（度）：从下到上拼成球壳
        double[] elevations = {-62.0D, -36.0D, -12.0D, 12.0D, 36.0D, 62.0D, 82.0D};
        int pointIndex = 0;
        for (int ring = 0; ring < elevations.length; ring++) {
            double phi = Math.toRadians(elevations[ring]);
            double cosPhi = Math.cos(phi);
            double sinPhi = Math.sin(phi);
            double ringRadius = Math.max(0.05D, radius * cosPhi);
            // 纵向稍微压扁一点（0.85），贴合 Boss 身高比例
            double ringY = cy + radius * sinPhi * 0.85D;
            int count = Math.max(4, (int) Math.round(11.0D * cosPhi));
            double ringOffset = spin + ring * 1.1D;
            for (int i = 0; i < count; i++) {
                double angle = Math.PI * 2.0D * i / count + ringOffset;
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                double wave = Math.sin(angle * 2.0D + progress * 8.0D + ring) * 0.12D;
                double x = cx + cos * ringRadius;
                double z = cz + sin * ringRadius;
                double y = ringY + wave;

                // 球面向外的单位方向（与压扁系数一致，再归一化）
                double nx = cos * cosPhi;
                double ny = sinPhi * 0.85D;
                double nz = sin * cosPhi;
                double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1.0E-4D) {
                    len = 1.0D;
                }
                nx /= len;
                ny /= len;
                nz /= len;

                // 球壳主体：紫色尘埃（部分点用亮紫），带向外初速
                double speed = baseSpeed * (0.88D + this.random.nextDouble() * 0.24D);
                level.sendParticles((pointIndex % 3 == 0) ? bright : purple,
                        x, y, z, 0, nx, ny, nz, speed);
                // 隔点嵌末地烛白色粒子，白点飞得稍快一点形成外沿火花
                if ((pointIndex & 1) == 0) {
                    double rodSpeed = speed * 1.06D;
                    level.sendParticles(ParticleTypes.END_ROD, x, y, z, 0, nx, ny, nz, rodSpeed);
                }
                // 少量传送门紫粒子，速度更快做向外拖尾
                if (pointIndex % 6 == 0) {
                    double portalSpeed = Math.min(0.6D, speed * 1.35D + 0.03D);
                    level.sendParticles(ParticleTypes.PORTAL, x, y, z, 0, nx, ny, nz, portalSpeed);
                }
                pointIndex++;
            }
        }
        // 南北极各补一颗，球壳收口
        level.sendParticles(ParticleTypes.END_ROD, cx, cy + radius * 0.9D, cz, 0, 0.0D, 1.0D, 0.0D, baseSpeed);
        level.sendParticles(purple, cx, cy - radius * 0.9D, cz, 0, 0.0D, -1.0D, 0.0D, baseSpeed);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType,
                                        SpawnGroupData spawnGroupData) {
        this.setCustomName(Component.translatable("entity.corrupted_wine_fox.corrupted_wine_fox"));
        return super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("IsClone", this.isClone);
        tag.putInt("CloneLifetime", this.cloneLifetime);
        tag.putBoolean("TransitionPlayed", this.transitionPlayed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.loadedFromSave = tag.contains("Health");
        this.isClone = tag.getBoolean("IsClone");
        this.cloneLifetime = tag.getInt("CloneLifetime");
        this.transitionPlayed = tag.getBoolean("TransitionPlayed");

        if (this.isClone) {
            this.skipSpawnAnimation();
            if (!this.level().isClientSide) {
                setBaseValue(this, Attributes.MAX_HEALTH, CWFConfig.CLONE_MAX_HEALTH.get().floatValue());
                setBaseValue(this, Attributes.ATTACK_DAMAGE, CWFConfig.CLONE_ATTACK_DAMAGE.get().floatValue());
                setBaseValue(this, Attributes.MOVEMENT_SPEED, 0.3D);
                this.setHealth(Math.min(this.getHealth(), CWFConfig.CLONE_MAX_HEALTH.get().floatValue()));
                this.updateHeldWeapon();
            }
        } else if (!this.level().isClientSide) {
            this.restorePhaseSetup();
        }
    }

    private void restorePhaseSetup() {
        this.updateHeldWeapon();
        this.bossEvent.setName(this.buildBossName());
        switch (this.getPhase()) {
            case 1 -> {
                this.setNoGravity(false);
                this.bossEvent.setColor(BossEvent.BossBarColor.PINK);
                this.bossEvent.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
                this.removeEffect(MobEffects.DAMAGE_RESISTANCE);
                this.removeThirdPhaseSpellPower();
                this.registerSecondPhaseGoals();
            }
            case 2 -> {
                this.removeThirdPhaseSpellPower();
                this.setNoGravity(true);
                this.transitionTargetY = this.getHoverTargetY();
                this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
                this.bossEvent.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
                this.clearGoals();
                this.goalSelector.addGoal(0, new FloatGoal(this));
            }
            case 3 -> {
                this.setNoGravity(true);
                this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
                this.bossEvent.setOverlay(BossEvent.BossBarOverlay.NOTCHED_10);
                this.registerThirdPhaseGoals();
                this.ensurePermanentResistance();
                this.applyThirdPhaseSpellPower();
            }
            default -> {
                this.bossEvent.setColor(BossEvent.BossBarColor.BLUE);
                this.bossEvent.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
                this.removeEffect(MobEffects.DAMAGE_RESISTANCE);
                this.removeThirdPhaseSpellPower();
                this.registerFirstPhaseGoals();
            }
        }
    }

    public CorruptedWineFoxBossAttackGoal getAttackGoal() {
        return this.attackGoal;
    }
}
