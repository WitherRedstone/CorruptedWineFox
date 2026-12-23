package com.chinaex123.corrupted_wine_fox.entity;

import com.chinaex123.corrupted_wine_fox.config.CWFConfig;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.entity.mobs.IAnimatedAttacker;
import io.redspace.ironsspellbooks.entity.mobs.abstract_spell_casting_mob.AbstractSpellCastingMob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.*;

public abstract class AbstractBossEntity extends AbstractSpellCastingMob implements Enemy, IAnimatedAttacker {

    private static final EntityDataAccessor<Integer> DATA_PHASE = SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SPAWN_TIMER = SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CAST_STATE = SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    protected static final RawAnimation TRANSITION_ANIMATION = RawAnimation.begin().thenPlay("phase_transition");
    protected static final RawAnimation SPAWN_ANIMATION = RawAnimation.begin().thenPlay("spawn");
    protected static final RawAnimation IDLE_ANIMATION = RawAnimation.begin().thenLoop("idle");
    protected static final RawAnimation WALK_ANIMATION = RawAnimation.begin().thenLoop("walk");
    protected static final RawAnimation RUN_ANIMATION = RawAnimation.begin().thenLoop("run");
    protected static final RawAnimation SWIM_ANIMATION = RawAnimation.begin().thenLoop("swim");
    protected static final RawAnimation SWIM_STAND_ANIMATION = RawAnimation.begin().thenLoop("swim_stand");
    protected static final RawAnimation FLY_IDLE_ANIMATION = RawAnimation.begin().thenLoop("fly_idle");
    protected static final RawAnimation FLY_ANIMATION = RawAnimation.begin().thenLoop("fly");
    protected static final RawAnimation ATTACKED_ANIMATION = RawAnimation.begin().thenPlay("attacked");
    protected static final RawAnimation DEATH_ANIMATION = RawAnimation.begin().thenPlayAndHold("defeat_long");
    protected static final RawAnimation FLY_DEATH_ANIMATION = RawAnimation.begin().thenPlayAndHold("fly_death");

    protected static final RawAnimation GROUND_CAST_SHOT = RawAnimation.begin().thenPlayAndHold("ground_cast_shot");
    protected static final RawAnimation GROUND_CAST_BURST = RawAnimation.begin().thenPlayAndHold("ground_cast_burst");
    protected static final RawAnimation GROUND_CAST_SUMMON = RawAnimation.begin().thenPlayAndHold("ground_cast_summon");
    protected static final RawAnimation GROUND_CAST_SWEEP = RawAnimation.begin().thenPlayAndHold("ground_cast_sweep");
    protected static final RawAnimation GROUND_CAST_CHANNEL_START = RawAnimation.begin().thenPlayAndHold("ground_cast_channel_start");
    protected static final RawAnimation GROUND_CAST_CHANNEL_LOOP = RawAnimation.begin().thenLoop("ground_cast_channel_loop");
    protected static final RawAnimation GROUND_CAST_CHANNEL_END = RawAnimation.begin().thenPlayAndHold("ground_cast_channel_end");
    protected static final RawAnimation FLY_CAST_SHOT = RawAnimation.begin().thenPlayAndHold("fly_cast_shot");
    protected static final RawAnimation FLY_CAST_BURST = RawAnimation.begin().thenPlayAndHold("fly_cast_burst");
    protected static final RawAnimation FLY_CAST_SUMMON = RawAnimation.begin().thenPlayAndHold("fly_cast_summon");
    protected static final RawAnimation FLY_CAST_CHANNEL_START = RawAnimation.begin().thenPlayAndHold("fly_cast_channel_start");
    protected static final RawAnimation FLY_CAST_CHANNEL_LOOP = RawAnimation.begin().thenLoop("fly_cast_channel_loop");
    protected static final RawAnimation FLY_CAST_CHANNEL_END = RawAnimation.begin().thenPlayAndHold("fly_cast_channel_end");

    protected static final int CAST_VISUAL_SHOT = 1;
    protected static final int CAST_VISUAL_BURST = 2;
    protected static final int CAST_VISUAL_SUMMON = 3;
    protected static final int CAST_VISUAL_SWEEP = 4;
    protected static final int CAST_VISUAL_CHANNEL = 5;
    private static final int CAST_STATE_NONE = 0;
    private static final int CAST_STATE_CHANNEL_START = 5;
    private static final int CAST_STATE_CHANNEL_LOOP = 6;
    private static final int CAST_STATE_CHANNEL_END = 7;

    protected static final int SPAWN_TICKS = 80;
    /** 召唤动画结束后的额外无敌帧（tick） */
    protected static final int SPAWN_GRACE_TICKS = 20;
    /** 三阶段飞行时脚底离地面的最高高度（格） */
    public static final double FLY_HEIGHT = 5.0D;
    /** 飞行高度徘徊范围：3~5 格之间随机升降 */
    private static final double FLIGHT_HEIGHT_MIN = 3.0D;
    private static final double FLIGHT_HEIGHT_MAX = 5.0D;

    public final ServerBossEvent bossEvent = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);

    protected final AnimationController<AbstractBossEntity> transitionController;
    protected final AnimationController<AbstractBossEntity> meleeController;
    protected final AnimationController<AbstractBossEntity> spawnController;
    protected final AnimationController<AbstractBossEntity> locomotionController;
    protected final AnimationController<AbstractBossEntity> hurtController;
    protected final AnimationController<AbstractBossEntity> castController;
    protected final AnimationController<AbstractBossEntity> deathController;
    protected int phaseTransitionTimer;
    private int spawnTimer;
    /** 召唤动画播完后的短暂无敌帧计时 */
    private int spawnGraceTicks;
    protected RawAnimation animationToPlay;
    private int clientAttackAnimationLength;
    private int clientAttackAnimationElapsed;
    private int castStateTicks;
    private boolean stopClientAnimation;
    /** 当前飞行高度（脚底离正下方地面），会在 FLIGHT_HEIGHT_MIN~MAX 间随机变化 */
    private double flightHeight = FLY_HEIGHT;
    private int flightHeightTimer;

    protected AbstractBossEntity(EntityType<? extends AbstractBossEntity> type, Level level) {
        super(type, level);
        this.xpReward = 500;
        this.setPersistenceRequired();

        this.transitionController = new AnimationController<>(this, "phase_transition", 0, this::transitionPredicate);
        this.meleeController = new AnimationController<>(this, "melee_attack", 0, this::meleePredicate);
        this.spawnController = new AnimationController<>(this, "spawn", 0, this::spawnPredicate);
        this.spawnController.setAnimationSpeed(1.0D);
        this.locomotionController = new AnimationController<>(this, "locomotion", 5, this::locomotionPredicate);
        this.hurtController = new AnimationController<>(this, "hurt", 2, this::hurtPredicate);
        this.castController = new AnimationController<>(this, "cast", 2, this::castPredicate);
        this.deathController = new AnimationController<>(this, "death", 0, this::deathPredicate);

        if (!level.isClientSide) {
            this.spawnTimer = SPAWN_TICKS;
            this.entityData.set(DATA_SPAWN_TIMER, SPAWN_TICKS);
            this.setInvulnerable(true);
            this.setNoAi(true);
            this.setNoGravity(true);
        } else {
            this.spawnTimer = 0;
            this.entityData.set(DATA_SPAWN_TIMER, 0);
        }

        this.bossEvent.setName(this.buildBossName());
        this.bossEvent.setDarkenScreen(false);
    }

    public int getSpawnTimer() {
        return this.entityData.get(DATA_SPAWN_TIMER);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 不使用铁魔法自带的施法控制器（instant_casting / long_casting / other_casting），
        // 它们会去查 instant_projectile / long_cast 等本模组动画文件里不存在的动画并刷 ERROR 日志。
        controllers.add(this.locomotionController, this.hurtController, this.meleeController, this.castController,
                this.transitionController, this.spawnController, this.deathController);
    }

    private PlayState locomotionPredicate(AnimationState<AbstractBossEntity> state) {
        if (this.isDeadOrDying() || this.getSpawnTimer() > 0) {
            return PlayState.STOP;
        }
        if (this.getPhase() == Phases.Transitioning.ordinal()) {
            return PlayState.STOP;
        }
        double horizontalSpeed = this.getDeltaMovement().horizontalDistanceSqr();
        if (this.isFlying()) {
            return state.setAndContinue(horizontalSpeed > 0.002D ? FLY_ANIMATION : FLY_IDLE_ANIMATION);
        }
        if (this.isInWater()) {
            return state.setAndContinue(this.isUnderWater() ? SWIM_ANIMATION : SWIM_STAND_ANIMATION);
        }
        if (horizontalSpeed > 0.02D) {
            return state.setAndContinue(RUN_ANIMATION);
        }
        if (horizontalSpeed > 0.002D) {
            return state.setAndContinue(WALK_ANIMATION);
        }
        return state.setAndContinue(IDLE_ANIMATION);
    }

    private PlayState hurtPredicate(AnimationState<AbstractBossEntity> state) {
        if (this.isDeadOrDying() || this.getSpawnTimer() > 0
                || this.getPhase() == Phases.Transitioning.ordinal()) {
            return PlayState.STOP;
        }
        if (this.hurtTime > 0) {
            return state.setAndContinue(ATTACKED_ANIMATION);
        }
        return PlayState.STOP;
    }

    private PlayState castPredicate(AnimationState<AbstractBossEntity> state) {
        if (this.isDeadOrDying() || this.getSpawnTimer() > 0
                || this.getPhase() == Phases.Transitioning.ordinal()) {
            return PlayState.STOP;
        }
        RawAnimation animation = getCastAnimation(this.entityData.get(DATA_CAST_STATE), this.isFlying());
        if (animation == null) {
            return PlayState.STOP;
        }
        return state.setAndContinue(animation);
    }

    private PlayState deathPredicate(AnimationState<AbstractBossEntity> state) {
        if (this.isDeadOrDying()) {
            return state.setAndContinue(this.isFlying() ? FLY_DEATH_ANIMATION : DEATH_ANIMATION);
        }
        return PlayState.STOP;
    }

    private PlayState spawnPredicate(AnimationState<AbstractBossEntity> state) {
        if (this.getSpawnTimer() > 0) {
            return state.setAndContinue(SPAWN_ANIMATION);
        }
        return PlayState.STOP;
    }

    private PlayState transitionPredicate(AnimationState<AbstractBossEntity> state) {
        if (this.getSpawnTimer() > 0) {
            return PlayState.STOP;
        }
        if (this.getPhase() == Phases.Transitioning.ordinal()) {
            state.setAnimation(TRANSITION_ANIMATION);
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    private PlayState meleePredicate(AnimationState<AbstractBossEntity> state) {
        if (this.getSpawnTimer() > 0) {
            return PlayState.STOP;
        }
        if (this.stopClientAnimation) {
            this.stopClientAnimation = false;
            this.animationToPlay = null;
            this.clientAttackAnimationLength = 0;
            return PlayState.STOP;
        }
        if (this.animationToPlay != null) {
            this.meleeController.forceAnimationReset();
            state.setAnimation(this.animationToPlay);
            this.animationToPlay = null;
            this.clientAttackAnimationElapsed = 0;
            return PlayState.CONTINUE;
        }
        // 注意：不能用 state.getAnimationTick()，GeckoLib 里它是模型全局渲染时间而不是当前动画的进度
        if (this.clientAttackAnimationLength > 0) {
            this.clientAttackAnimationElapsed++;
            if (this.clientAttackAnimationElapsed >= this.clientAttackAnimationLength) {
                this.clientAttackAnimationLength = 0;
                this.clientAttackAnimationElapsed = 0;
                return PlayState.STOP;
            }
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    @Override
    public void playAnimation(String animationName) {
        if (!this.level().isClientSide || this.getPhase() == Phases.Transitioning.ordinal()) {
            return;
        }

        int length = 0;
        int separator = animationName.lastIndexOf('|');
        if (separator > 0) {
            try {
                length = Integer.parseInt(animationName.substring(separator + 1));
            } catch (NumberFormatException ignored) {
                length = 0;
            }
            animationName = animationName.substring(0, separator);
        }
        if (animationName.isEmpty()) {
            this.animationToPlay = null;
            this.clientAttackAnimationLength = 0;
            this.clientAttackAnimationElapsed = 0;
            this.stopClientAnimation = true;
            return;
        }

        this.animationToPlay = RawAnimation.begin().thenPlay(animationName);
        // 没带时长时给个兜底值，避免下一 tick 直接停掉
        this.clientAttackAnimationLength = length > 0 ? length : 10;
        this.clientAttackAnimationElapsed = 0;
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public void setPhase(int phase) {
        int previous = this.getPhase();
        if (previous == phase) {
            return;
        }
        this.handleBossSpellBoundary();
        this.entityData.set(DATA_PHASE, phase);
        this.onPhaseChanged(previous, phase);
    }

    protected void handleBossSpellBoundary() {
        if (this.isCasting()) {
            this.cancelCast();
        }
    }

    protected void onPhaseChanged(int oldPhase, int newPhase) {
    }

    protected void clearGoals() {
        this.goalSelector.getAvailableGoals().forEach(WrappedGoal::stop);
        this.goalSelector.removeAllGoals(goal -> true);
        this.targetSelector.getAvailableGoals().forEach(WrappedGoal::stop);
        this.targetSelector.removeAllGoals(goal -> true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, 0);
        builder.define(DATA_SPAWN_TIMER, 0);
        builder.define(DATA_CAST_STATE, CAST_STATE_NONE);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("phase", this.getPhase());
        tag.putInt("phase_transition_timer", this.phaseTransitionTimer);
        tag.putInt("spawn_timer", this.spawnTimer);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_PHASE, tag.getInt("phase"));
        this.phaseTransitionTimer = tag.getInt("phase_transition_timer");
        if (tag.contains("spawn_timer")) {
            this.spawnTimer = tag.getInt("spawn_timer");
        }
        this.entityData.set(DATA_SPAWN_TIMER, this.spawnTimer);
        this.setInvulnerable(this.spawnTimer > 0);
        this.setNoAi(this.spawnTimer > 0);
        this.setNoGravity(this.spawnTimer > 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.spawnTimer > 0) {
            this.tickSpawning();
        }
        if (this.spawnGraceTicks > 0) {
            this.spawnGraceTicks--;
        }
        if (this.showsBossBar()) {
            this.bossEvent.setProgress(this.getBossBarProgress());
        }
        if (this.isFlying()) {
            this.tickFlight();
        }
        this.tickCastVisual();
    }

    @Override
    public void initiateCastSpell(AbstractSpell spell, int spellLevel) {
        super.initiateCastSpell(spell, spellLevel);
        if (!this.level().isClientSide && this.isCasting()) {
            int visual = this.resolveCastVisual(spell);
            this.setCastState(visual == CAST_VISUAL_CHANNEL ? CAST_STATE_CHANNEL_START : visual);
        }
    }

    @Override
    public void cancelCast() {
        super.cancelCast();
        if (!this.level().isClientSide) {
            int state = this.entityData.get(DATA_CAST_STATE);
            if (state == CAST_STATE_CHANNEL_START || state == CAST_STATE_CHANNEL_LOOP) {
                this.setCastState(CAST_STATE_CHANNEL_END);
            } else if (state != CAST_STATE_NONE) {
                this.setCastState(CAST_STATE_NONE);
            }
        }
    }

    /**
     * 默认按施法类型粗分，具体法术的动画可在子类重写。
     */
    protected int resolveCastVisual(AbstractSpell spell) {
        return switch (spell.getCastType()) {
            case CONTINUOUS -> CAST_VISUAL_CHANNEL;
            case INSTANT -> CAST_VISUAL_SHOT;
            default -> CAST_VISUAL_BURST;
        };
    }

    public boolean isCastingVisual() {
        return this.entityData.get(DATA_CAST_STATE) != CAST_STATE_NONE;
    }

    /** 三阶段（转阶段动画播完）后为飞行状态，使用 fly_* 系列动画。 */
    public boolean isFlying() {
        return this.getPhase() == Phases.ThirdPhase.ordinal();
    }

    /** 飞行目标高度：正下方最高方块 + 当前飞行高度，头顶有方块时自动压低避免卡天花板。 */
    protected double getHoverTargetY() {
        BlockPos pos = this.blockPosition();
        double ground = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        double minY = ground + 2.0D;
        double targetY = ground + this.flightHeight;
        for (int i = 0; i < 8 && targetY > minY; i++) {
            if (this.level().noCollision(this, this.getBoundingBox().move(0.0D, targetY - this.getY(), 0.0D))) {
                break;
            }
            targetY -= 0.75D;
        }
        return Math.max(targetY, minY);
    }

    /** 定时在 3~5 格之间来回换高度：偏高就挑低位、偏低就挑高位，保证看得出忽上忽下。 */
    private void tickFlightHeight() {
        if (this.flightHeightTimer > 0) {
            this.flightHeightTimer--;
            return;
        }
        this.flightHeightTimer = Mth.randomBetweenInclusive(this.getRandom(), 60, 120);
        double mid = (FLIGHT_HEIGHT_MIN + FLIGHT_HEIGHT_MAX) * 0.5D;
        if (this.flightHeight >= mid) {
            // 当前偏高：飞下来
            this.flightHeight = Mth.nextDouble(this.getRandom(), FLIGHT_HEIGHT_MIN, mid - 0.2D);
        } else {
            // 当前偏低：飞上去
            this.flightHeight = Mth.nextDouble(this.getRandom(), mid + 0.2D, FLIGHT_HEIGHT_MAX);
        }
    }

    private void tickFlight() {
        if (!this.isNoGravity()) {
            this.setNoGravity(true);
        }
        this.resetFallDistance();
        if (!this.level().isClientSide) {
            this.tickFlightHeight();
        }
        double dy = this.getHoverTargetY() - this.getY();
        Vec3 movement = this.getDeltaMovement();
        double vy = Math.abs(dy) > 0.05D ? Mth.clamp(dy * 0.12D, -0.35D, 0.35D) : 0.0D;
        if (movement.y != vy) {
            this.setDeltaMovement(movement.x, vy, movement.z);
        }
    }

    @Override
    protected void tickDeath() {
        ++this.deathTime;
        int duration = this.isFlying() ? 40 : 60;
        if (this.deathTime >= duration && !this.level().isClientSide() && !this.isRemoved()) {
            this.level().broadcastEntityEvent(this, (byte) 60);
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    private void setCastState(int state) {
        this.entityData.set(DATA_CAST_STATE, state);
        this.castStateTicks = this.castStateDurationTicks(state);
    }

    private int castStateDurationTicks(int state) {
        boolean flying = this.isFlying();
        return switch (state) {
            case CAST_VISUAL_SHOT -> flying ? 14 : 12;
            case CAST_VISUAL_BURST -> flying ? 30 : 24;
            case CAST_VISUAL_SUMMON -> flying ? 32 : 24;
            case CAST_VISUAL_SWEEP -> flying ? 14 : 20;
            case CAST_STATE_CHANNEL_START -> flying ? 12 : 8;
            case CAST_STATE_CHANNEL_END -> flying ? 12 : 8;
            default -> 0;
        };
    }

    private void tickCastVisual() {
        int state = this.entityData.get(DATA_CAST_STATE);
        if (state == CAST_STATE_NONE) {
            return;
        }
        if (state == CAST_STATE_CHANNEL_START) {
            if (this.castStateTicks > 0 && --this.castStateTicks <= 0) {
                this.setCastState(this.isCasting() ? CAST_STATE_CHANNEL_LOOP : CAST_STATE_CHANNEL_END);
            }
            return;
        }
        if (state == CAST_STATE_CHANNEL_LOOP) {
            if (!this.isCasting()) {
                this.setCastState(CAST_STATE_CHANNEL_END);
            }
            return;
        }
        if (state == CAST_STATE_CHANNEL_END) {
            if (--this.castStateTicks <= 0) {
                this.setCastState(CAST_STATE_NONE);
            }
            return;
        }
        // 一次性施法动作：至少完整播完一遍；引导时间比动作长时保持末帧直到施法结束
        if (this.castStateTicks > 0) {
            this.castStateTicks--;
        }
        if (this.castStateTicks <= 0 && !this.isCasting()) {
            this.setCastState(CAST_STATE_NONE);
        }
    }

    private static RawAnimation getCastAnimation(int state, boolean flying) {
        return switch (state) {
            case CAST_VISUAL_SHOT -> flying ? FLY_CAST_SHOT : GROUND_CAST_SHOT;
            case CAST_VISUAL_BURST -> flying ? FLY_CAST_BURST : GROUND_CAST_BURST;
            case CAST_VISUAL_SUMMON -> flying ? FLY_CAST_SUMMON : GROUND_CAST_SUMMON;
            case CAST_VISUAL_SWEEP -> flying ? FLY_CAST_SHOT : GROUND_CAST_SWEEP;
            case CAST_STATE_CHANNEL_START -> flying ? FLY_CAST_CHANNEL_START : GROUND_CAST_CHANNEL_START;
            case CAST_STATE_CHANNEL_LOOP -> flying ? FLY_CAST_CHANNEL_LOOP : GROUND_CAST_CHANNEL_LOOP;
            case CAST_STATE_CHANNEL_END -> flying ? FLY_CAST_CHANNEL_END : GROUND_CAST_CHANNEL_END;
            default -> null;
        };
    }

    private void tickSpawning() {
        if (this.spawnTimer == SPAWN_TICKS) {
            this.playSound(SoundEvents.WITHER_AMBIENT, 1.0F, 0.5F);
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 0.2D, this.getZ(),
                        30, 0.5D, 0.3D, 0.5D, 0.02D);
            }
        }
        this.spawnTimer--;
        this.entityData.set(DATA_SPAWN_TIMER, this.spawnTimer);
        if (this.spawnTimer <= 0) {
            // 召唤动画自然播完：再给一段额外无敌帧
            this.spawnGraceTicks = SPAWN_GRACE_TICKS;
            this.finishSpawning();
        }
    }

    protected void finishSpawning() {
        this.spawnTimer = 0;
        this.entityData.set(DATA_SPAWN_TIMER, 0);
        this.setInvulnerable(false);
        this.setNoAi(false);
        this.setNoGravity(false);
    }

    protected void skipSpawnAnimation() {
        this.spawnTimer = 0;
        this.finishSpawning();
    }

    /** 召唤动画期间 + 结束后短暂无敌帧 */
    public boolean isSpawnProtected() {
        return this.spawnTimer > 0 || this.spawnGraceTicks > 0;
    }

    protected boolean showsBossBar() {
        return true;
    }

    protected float getBossBarProgress() {
        return this.getHealth() / this.getMaxHealth();
    }

    protected static boolean ignoresBossProtection(DamageSource source) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD);
    }

    /** 该法术是否走“单手快速施法”动作（供近战穿插快施选择用）。 */
    public boolean isQuickCastSpell(AbstractSpell spell) {
        return this.resolveCastVisual(spell) == CAST_VISUAL_SHOT;
    }

    /** 伤害来源是否来自 Boss 自己 / 分身 / 同队友方（含其投射物、区域云）。 */
    private boolean isFriendlyFire(DamageSource source) {
        // 原版闪电实体不记录施法者，雷暴/落雷又是 Boss 自己召的，闪电伤害一律不算友伤以外的伤害来源
        if (source.is(DamageTypes.LIGHTNING_BOLT)) {
            return true;
        }
        return this.isFriendlySourceEntity(source.getEntity())
                || this.isFriendlySourceEntity(source.getDirectEntity());
    }

    private boolean isFriendlySourceEntity(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (entity == this || entity instanceof AbstractBossEntity) {
            return true;
        }
        if (entity.getTeam() != null && this.isAlliedTo(entity)) {
            return true;
        }
        if (entity instanceof Projectile projectile && projectile.getOwner() != null) {
            return this.isFriendlySourceEntity(projectile.getOwner());
        }
        if (entity instanceof OwnableEntity ownable && ownable.getOwner() != null) {
            return this.isFriendlySourceEntity(ownable.getOwner());
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isFriendlyFire(source)) {
            return false;
        }
        if (this.getPhase() == Phases.Transitioning.ordinal() && !ignoresBossProtection(source)) {
            return false;
        }
        if (this.isSpawnProtected() && !ignoresBossProtection(source)) {
            return false;
        }
        if (source.is(DamageTypeTags.IS_PROJECTILE) && !ignoresBossProtection(source)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (this.isFriendlyFire(source)) {
            return true;
        }
        if (this.isSpawnProtected() && !ignoresBossProtection(source)) {
            return true;
        }
        return !ignoresBossProtection(source) && super.isInvulnerableTo(source);
    }

    @Override
    protected float getFlyingSpeed() {
        if (this.isFlying()) {
            // 原版非玩家空中默认速度写死 0.02（约 4 格/秒），飞行追人太慢；按移动速度属性放大到约 12~13 格/秒
            return Math.max(0.045F, this.getSpeed() * 0.24F);
        }
        return super.getFlyingSpeed();
    }

    @Override
    protected void onBelowWorld() {
        if (!this.level().isClientSide) {
            this.kill();
        }
    }

    protected boolean shouldApplyDamageCap() {
        return true;
    }

    @Override
    protected float getDamageAfterArmorAbsorb(DamageSource source, float damage) {
        float result = super.getDamageAfterArmorAbsorb(source, damage);
        if (CWFConfig.ENABLE_DAMAGE_CAP.get() && this.shouldApplyDamageCap() && !ignoresBossProtection(source)) {
            result = Math.min(result, CWFConfig.MAX_DAMAGE_PER_HIT.get().floatValue());
        }
        return result;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        // 免疫所有负面效果
        if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
            return false;
        }
        return super.canBeAffected(effect);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (this.showsBossBar()) {
            this.bossEvent.addPlayer(player);
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.buildBossName());
    }

    @Override
    public void die(DamageSource source) {
        this.bossEvent.setProgress(0.0F);
        this.bossEvent.removeAllPlayers();
        if (this.isCasting()) {
            this.cancelCast();
        }
        super.die(source);
    }

    @Override
    public boolean shouldAlwaysAnimateHead() {
        return this.getPhase() != Phases.Transitioning.ordinal();
    }

    @Override
    public boolean shouldAlwaysAnimateLegs() {
        return this.getPhase() == Phases.FirstPhase.ordinal();
    }

    protected void spawnRingOfLightning(ServerLevel level, int count, double radius) {
        Vec3 center = this.position();
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0D / count) * i;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt == null) {
                continue;
            }
            double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) x, (int) z);
            bolt.moveTo(x, y, z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    protected Component buildBossName() {
        Component base = this.getCustomName() != null ? this.getCustomName() : this.getDisplayName();
        return Component.translatable("%s %s", base,
                Component.translatable("boss.corrupted_wine_fox_boss.phase." + this.getPhaseKey()));
    }

    protected String getPhaseKey() {
        return switch (this.getPhase()) {
            case 1 -> "second";
            case 2 -> "transitioning";
            case 3 -> "final";
            default -> "first";
        };
    }

    public enum Phases {
        FirstPhase,
        SecondPhase,
        Transitioning,
        ThirdPhase
    }
}