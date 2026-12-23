package com.chinaex123.corrupted_wine_fox.entity.ai;

import com.chinaex123.corrupted_wine_fox.config.CWFConfig;
import com.chinaex123.corrupted_wine_fox.entity.AbstractBossEntity.Phases;
import com.chinaex123.corrupted_wine_fox.entity.CorruptedWineFoxBossEntity;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.entity.mobs.goals.WarlockAttackGoal;
import io.redspace.ironsspellbooks.entity.mobs.goals.melee.AttackAnimationData;
import io.redspace.ironsspellbooks.registries.SoundRegistry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class CorruptedWineFoxBossAttackGoal extends WarlockAttackGoal {

    /** 近战触发距离：3 格以内优先近战，超过 3 格用法术 */
    private static final float MELEE_RANGE = 3.0F;
    /** 追击时贴近到这个距离就停，保证近战冷却结束后能进入近战范围 */
    private static final float MELEE_APPROACH_RANGE = 2.3F;
    /** 命中帧发生时的前冲力度 */
    private static final float LUNGE_POWER = 0.45F;
    /** 命中判定的距离宽容倍率 */
    private static final float HIT_RANGE_MULTIPLIER = 1.35F;
    /** 玩家跑出这个倍率的距离就中途取消动作 */
    private static final float CANCEL_DISTANCE_MULTIPLIER = 1.6F;
    /** 单段命中后接下一段的概率 */
    private static final float COMBO_CHANCE = 0.65F;
    /** 贴身近战出刀时，改放一发单手快速法术的概率 */
    private static final float MELEE_QUICK_CAST_CHANCE = 0.3F;
    /** 两段近战之间的冷却（tick） */
    private static final int MELEE_COOLDOWN_MIN = 6;
    private static final int MELEE_COOLDOWN_MAX = 12;
    /** 默认的施法冷却（tick），各阶段可以覆盖 */
    private static final int DEFAULT_SPELL_COOLDOWN_MIN = 30;
    private static final int DEFAULT_SPELL_COOLDOWN_MAX = 60;
    /** 施放强力治疗的概率 */
    private static final float GREATER_HEAL_CHANCE = 0.05F;
    /** 想放法术时的最大距离 */
    private static final double CAST_RANGE = 12.0D;
    /** 距离很远（超出这个值）且瞬移冷却好了才会用血步/传送贴近 */
    private static final double TELEPORT_RANGE = 10.0D;
    private static final int TELEPORT_COOLDOWN = 100;
    /** 辅助法术的冷却与随机穿插概率 */
    private static final int SUPPORT_COOLDOWN = 100;
    private static final float SUPPORT_CHANCE = 0.35F;
    /** 持续类法术的冷却与随机穿插概率 */
    private static final int CONTINUOUS_COOLDOWN = 180;
    private static final float CONTINUOUS_CHANCE = 0.25F;
    /** 飞行阶段：玩家超过这个距离就飞过去贴近 */
    private static final double FLIGHT_FOLLOW_DISTANCE = 8.0D;
    /** 飞行阶段：追到这个距离以内就停下悬停施法 */
    private static final double FLIGHT_STOP_DISTANCE = 5.0D;

    private final CorruptedWineFoxBossEntity boss;
    private final List<AttackAnimationData> moveset;
    /** 直接攻击法术池 */
    private final List<AbstractSpell> attackSpells = new ArrayList<>();
    /** 瞬移法术池 */
    private final List<AbstractSpell> teleportSpells = new ArrayList<>();
    /** 持续类法术池 */
    private final List<AbstractSpell> continuousSpells = new ArrayList<>();
    /** 辅助法术池（含治疗） */
    private final List<AbstractSpell> supportSpells = new ArrayList<>();
    /** 本阶段的施法冷却区间 */
    private int spellCooldownMin = DEFAULT_SPELL_COOLDOWN_MIN;
    private int spellCooldownMax = DEFAULT_SPELL_COOLDOWN_MAX;
    private int healCooldown;
    private int teleportCooldown;
    private int supportCooldown;
    private int continuousCooldown;

    private AttackAnimationData currentAttack;
    private AttackAnimationData nextAttack;
    private AttackAnimationData queueCombo;

    /** 0 表示"这一段刚播完"，-1 表示空闲，>0 表示正在出手 */
    private int meleeAnimTimer = -1;
    private boolean playedSwingSound;
    /** 距离下次出手还差多少 tick */
    private int spellCooldown = 10;
    /** 近战冷却，和法术冷却分开算：贴脸时不被法术冷却卡住 */
    private int meleeCooldown;
    /** 飞行阶段是否正在追玩家（带滞回，避免在阈值边缘来回开关） */
    private boolean flightChasing;

    public CorruptedWineFoxBossAttackGoal(CorruptedWineFoxBossEntity boss, List<AttackAnimationData> moveset, double speed,
                                          int intervalMin, int intervalMax) {
        super(boss, speed, intervalMin, intervalMax);
        this.boss = boss;
        this.moveset = moveset;
    }

    /**
     * 设置本阶段的直接攻击法术池。
     */
    public void setAttackSpells(List<AbstractSpell> spells) {
        this.attackSpells.clear();
        this.attackSpells.addAll(spells);
    }

    /**
     * 设置本阶段的瞬移法术池。
     */
    public void setTeleportSpells(List<AbstractSpell> spells) {
        this.teleportSpells.clear();
        this.teleportSpells.addAll(spells);
    }

    /**
     * 设置本阶段的持续类法术池。
     */
    public void setContinuousSpells(List<AbstractSpell> spells) {
        this.continuousSpells.clear();
        this.continuousSpells.addAll(spells);
    }

    /**
     * 设置本阶段的辅助法术池（含治疗）。
     */
    public void setSupportSpells(List<AbstractSpell> spells) {
        this.supportSpells.clear();
        this.supportSpells.addAll(spells);
    }

    /**
     * 设置施法冷却区间，三阶段会更频繁。
     */
    public void setSpellCooldownRange(int min, int max) {
        this.spellCooldownMin = Math.max(1, min);
        this.spellCooldownMax = Math.max(this.spellCooldownMin, max);
    }

    @Override
    public void start() {
        super.start();
        this.nextAttack = this.pickAttack();
        this.spellCooldown = Mth.randomBetweenInclusive(this.boss.getRandom(), 4, 12);
        this.meleeCooldown = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean isActing() {
        return super.isActing() || this.meleeAnimTimer > 0;
    }

    @Override
    public boolean canContinueToUse() {
        return super.canContinueToUse() || this.meleeAnimTimer > 0;
    }

    @Override
    public float meleeRange() {
        return MELEE_RANGE;
    }

    @Override
    protected void handleAttackLogic(double distanceSqr) {
        LivingEntity target = this.target;
        if (target == null) {
            return;
        }

        if (this.healCooldown > 0) {
            this.healCooldown--;
        }
        if (this.teleportCooldown > 0) {
            this.teleportCooldown--;
        }
        if (this.supportCooldown > 0) {
            this.supportCooldown--;
        }
        if (this.continuousCooldown > 0) {
            this.continuousCooldown--;
        }
        if (this.meleeCooldown > 0) {
            this.meleeCooldown--;
        }
        // 法术冷却每 tick 都走（包括施法动作/近战期间），不再等动作演完才开始倒数
        if (this.spellCooldown > 0) {
            this.spellCooldown--;
        }
        this.boss.getLookControl().setLookAt(target);

        // 正在挥砍：推进动画
        if (this.meleeAnimTimer > 0 && this.currentAttack != null) {
            this.tickAttackAnimation(distanceSqr);
            return;
        }

        // 连招：上一刀命中时排进来的下一段
        if (this.queueCombo != null && !target.isDeadOrDying()) {
            this.nextAttack = this.queueCombo;
            this.queueCombo = null;
            this.doMeleeAction();
            return;
        }

        // 上一段刚播完：收尾并进入近战冷却
        if (this.meleeAnimTimer == 0) {
            this.nextAttack = this.pickAttack();
            this.meleeAnimTimer = -1;
            this.meleeCooldown = Mth.randomBetweenInclusive(this.boss.getRandom(), MELEE_COOLDOWN_MIN,
                    MELEE_COOLDOWN_MAX);
            return;
        }

        // 吟唱中或施法动作还没播完：等它演完再说
        if (this.boss.isCasting() || this.boss.isCastingVisual()) {
            return;
        }

        float range = this.meleeRange();
        boolean inMeleeRange = !this.boss.isFlying()
                && distanceSqr <= (double) (range * range)
                && Utils.hasLineOfSight(this.boss.level(), this.boss, target, true);

        // 3 格以内以近战为主：出刀时有一定概率改放一发单手快速法术，然后继续砍
        if (inMeleeRange) {
            if (this.meleeCooldown <= 0) {
                if (this.spellCooldown <= 0
                        && this.boss.getRandom().nextFloat() < MELEE_QUICK_CAST_CHANCE
                        && this.tryCastQuickSpell()) {
                    return;
                }
                this.doMeleeAction();
            }
            return;
        }

        if (this.spellCooldown > 0) {
            return;
        }
        if (this.tryCastSpell(target, distanceSqr)) {
            return;
        }
        // 既砍不到也放不出：下一 tick 立刻再试，交给移动逻辑去接近
        this.spellCooldown = 1;
    }

    /** 贴身近战时穿插的单手快速法术：只从攻击池里挑 resolveCastVisual 为 SHOT 的法术。 */
    private boolean tryCastQuickSpell() {
        List<AbstractSpell> quickSpells = new ArrayList<>();
        for (AbstractSpell spell : this.attackSpells) {
            if (this.boss.isQuickCastSpell(spell)) {
                quickSpells.add(spell);
            }
        }
        AbstractSpell spell = pickFrom(quickSpells);
        if (spell == null) {
            return false;
        }
        int level = this.pickSpellLevel(spell);
        this.boss.initiateCastSpell(spell, level);
        if (!this.boss.isCasting()) {
            this.spellCooldown = 4;
            return false;
        }
        this.spellCooldown = Mth.randomBetweenInclusive(this.boss.getRandom(), this.spellCooldownMin,
                this.spellCooldownMax);
        return true;
    }

    private boolean tryCastSpell(LivingEntity target, double distanceSqr) {
        if (distanceSqr > CAST_RANGE * CAST_RANGE) {
            return false;
        }
        if (!Utils.hasLineOfSight(this.boss.level(), this.boss, target, true)) {
            return false;
        }

        AbstractSpell spell = null;
        // 低血量优先治疗（治疗放在辅助池里）
        if (this.healCooldown <= 0 && this.boss.wantsHealSpell()) {
            spell = this.pickHealSpell();
            if (spell != null) {
                this.healCooldown = CWFConfig.HEAL_COOLDOWN.get();
            }
        }
        // 距离过远时优先瞬移贴近
        if (spell == null && this.teleportCooldown <= 0 && !this.teleportSpells.isEmpty()
                && distanceSqr > TELEPORT_RANGE * TELEPORT_RANGE) {
            spell = pickFrom(this.teleportSpells);
            if (spell != null) {
                this.teleportCooldown = TELEPORT_COOLDOWN;
            }
        }
        // 辅助法术：被连续攻击时优先，否则按概率穿插
        if (spell == null && this.supportCooldown <= 0 && !this.supportSpells.isEmpty()) {
            if (this.boss.wantsDefensiveSpell() || this.boss.getRandom().nextFloat() < SUPPORT_CHANCE) {
                spell = this.pickSupportSpell();
                if (spell != null) {
                    this.supportCooldown = SUPPORT_COOLDOWN;
                }
            }
        }
        // 持续类法术：按概率穿插
        if (spell == null && this.continuousCooldown <= 0 && !this.continuousSpells.isEmpty()
                && this.boss.getRandom().nextFloat() < CONTINUOUS_CHANCE) {
            spell = pickFrom(this.continuousSpells);
            if (spell != null) {
                this.continuousCooldown = CONTINUOUS_COOLDOWN;
            }
        }
        if (spell == null) {
            spell = pickFrom(this.attackSpells);
        }
        if (spell == null) {
            return false;
        }

        int level = this.pickSpellLevel(spell);
        this.boss.initiateCastSpell(spell, level);
        if (this.boss.isCasting()) {
            this.spellCooldown = Mth.randomBetweenInclusive(this.boss.getRandom(), this.spellCooldownMin,
                    this.spellCooldownMax);
        } else {
            // 没放出去（法术在冷却或条件不满足）：很快换个选择，别傻站着
            this.spellCooldown = 4;
        }
        return true;
    }

    /**
     * 按阶段决定施法等级：一阶段 1~3 级、二阶段 4~6 级、三阶段 7~10 级（不超过该法术最大等级）。
     * 法术最高等级低于阶段下限时（例如 3 级上限的法术放到三阶段），改按该法术的平均等级释放。
     */
    private int pickSpellLevel(AbstractSpell spell) {
        int maxLevel = Math.max(1, spell.getMaxLevel());
        int phase = this.boss.getPhase();
        int min;
        int max;
        if (phase == Phases.SecondPhase.ordinal()) {
            min = 4;
            max = 6;
        } else if (phase == Phases.ThirdPhase.ordinal()) {
            min = 7;
            max = 10;
        } else {
            min = 1;
            max = 3;
        }
        if (maxLevel < min) {
            // 没有对应的高等级：按该法术自身等级的平均值释放
            return Math.clamp(maxLevel, 1, (maxLevel + 1) / 2);
        }
        return Mth.randomBetweenInclusive(this.boss.getRandom(), min, Math.min(max, maxLevel));
    }

    @Nullable
    private AbstractSpell pickHealSpell() {
        AbstractSpell greaterHeal = SpellRegistry.GREATER_HEAL_SPELL.get();
        AbstractSpell heal = SpellRegistry.HEAL_SPELL.get();
        boolean hasGreater = this.supportSpells.contains(greaterHeal);
        boolean hasHeal = this.supportSpells.contains(heal);
        if (!hasGreater && !hasHeal) {
            return null;
        }
        if (hasGreater && (!hasHeal || this.boss.getRandom().nextFloat() < GREATER_HEAL_CHANCE)) {
            return greaterHeal;
        }
        return hasHeal ? heal : greaterHeal;
    }

    @Nullable
    private AbstractSpell pickSupportSpell() {
        AbstractSpell greaterHeal = SpellRegistry.GREATER_HEAL_SPELL.get();
        AbstractSpell heal = SpellRegistry.HEAL_SPELL.get();
        List<AbstractSpell> candidates = new ArrayList<>();
        for (AbstractSpell spell : this.supportSpells) {
            if (spell != heal && spell != greaterHeal) {
                candidates.add(spell);
            }
        }
        return pickFrom(candidates);
    }

    @Nullable
    private AbstractSpell pickFrom(List<AbstractSpell> pool) {
        if (pool.isEmpty()) {
            return null;
        }
        return pool.get(this.boss.getRandom().nextInt(pool.size()));
    }

    @Override
    protected void doMovement(double distanceSqr) {
        LivingEntity target = this.target;
        // 出手/施法期间不许往前挪
        if (this.meleeAnimTimer > 0 || this.boss.isCasting() || this.boss.isCastingVisual()) {
            this.boss.getNavigation().stop();
            this.stopDrift();
            if (target != null) {
                this.boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
            }
            return;
        }
        if (target == null) {
            this.boss.getNavigation().stop();
            return;
        }
        if (this.boss.isFlying()) {
            // 飞行阶段：玩家跑远了就飞过去贴近，追到身边后原地悬停施法（只按水平距离判断，飞行高度不参与）
            double dx = target.getX() - this.boss.getX();
            double dz = target.getZ() - this.boss.getZ();
            double horizontalSqr = dx * dx + dz * dz;
            if (this.flightChasing) {
                if (horizontalSqr <= FLIGHT_STOP_DISTANCE * FLIGHT_STOP_DISTANCE || target.isDeadOrDying()) {
                    this.flightChasing = false;
                }
            } else if (horizontalSqr >= FLIGHT_FOLLOW_DISTANCE * FLIGHT_FOLLOW_DISTANCE) {
                this.flightChasing = true;
            }
            if (this.flightChasing) {
                this.boss.getMoveControl().setWantedPosition(target.getX(), this.boss.getY(), target.getZ(), 1.0D);
            } else {
                this.boss.getNavigation().stop();
                this.stopDrift();
            }
            this.boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
            return;
        }

        float range = MELEE_APPROACH_RANGE;
        if (distanceSqr > (double) (range * range)) {
            this.boss.getNavigation().moveTo(target, 1.0D);
            this.boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
        } else {
            // 已经在攻击范围内：站住别绕圈
            this.boss.getNavigation().stop();
            this.stopDrift();
        }
    }

    private void stopDrift() {
        this.boss.getMoveControl().setWantedPosition(this.boss.getX(), this.boss.getY(), this.boss.getZ(), 0.0D);
    }

    @Override
    protected void doMeleeAction() {
        if (this.meleeAnimTimer > 0) {
            return;
        }
        if (this.moveset.isEmpty()) {
            super.doMeleeAction();
            return;
        }

        if (this.nextAttack == null) {
            this.nextAttack = this.pickAttack();
        }
        if (this.nextAttack == null) {
            return;
        }

        this.currentAttack = this.nextAttack;
        this.nextAttack = this.pickAttack();
        this.meleeAnimTimer = this.currentAttack.lengthInTicks;
        this.playedSwingSound = false;
        this.meleeCooldown = Mth.randomBetweenInclusive(this.boss.getRandom(), MELEE_COOLDOWN_MIN, MELEE_COOLDOWN_MAX);

        this.boss.swing(InteractionHand.MAIN_HAND);
        this.boss.getNavigation().stop();
        this.stopDrift();
        this.faceTarget();

        this.boss.serverTriggerAnimation(this.currentAttack.animationId + "|" + this.currentAttack.lengthInTicks);
    }

    private void tickAttackAnimation(double distanceSqr) {
        AttackAnimationData data = this.currentAttack;
        LivingEntity target = this.target;
        if (data == null || target == null) {
            this.meleeAnimTimer = 0;
            this.currentAttack = null;
            return;
        }

        int elapsed = data.lengthInTicks - this.meleeAnimTimer;

        this.boss.getNavigation().stop();
        this.faceTarget();

        if (!this.playedSwingSound && data.isHitFrame(elapsed + 4)) {
            this.playedSwingSound = true;
            this.playSwingSound();
        }
        if (target.isAlive() && data.isHitFrame(elapsed)) {
            this.performHit(target);
        }

        // 玩家跑掉了就别把整套动作挥完
        if (this.canCancelAttack(data, elapsed)) {
            this.stopMeleeAction(distanceSqr);
            return;
        }

        if (--this.meleeAnimTimer <= 0) {
            this.meleeAnimTimer = 0;
            this.currentAttack = null;
            if (this.queueCombo == null && this.boss.getRandom().nextFloat() < COMBO_CHANCE) {
                this.queueCombo = this.pickAttack();
            }
        }
    }

    private boolean canCancelAttack(AttackAnimationData data, int elapsed) {
        if (!data.canCancel || this.target == null) {
            return false;
        }
        if (!data.isSingleHit() && elapsed <= this.firstHitFrame(data)) {
            return false;
        }
        Vec3 delta = this.boss.position().subtract(this.target.position());
        double weighted = delta.x * delta.x + delta.y * delta.y * 0.25D + delta.z * delta.z;
        float limit = this.meleeRange() * CANCEL_DISTANCE_MULTIPLIER;
        return weighted > (double) limit * limit;
    }

    private int firstHitFrame(AttackAnimationData data) {
        int first = Integer.MAX_VALUE;
        for (var key : data.attacks.keySet()) {
            first = Math.min(first, key);
        }
        return first == Integer.MAX_VALUE ? 0 : first;
    }

    private void performHit(LivingEntity target) {
        Vec3 delta = target.position().subtract(this.boss.position());
        if (delta.horizontalDistanceSqr() > 1.0E-4D) {
            Vec3 direction = delta.normalize();
            this.boss.push(direction.x * LUNGE_POWER, 0.08D, direction.z * LUNGE_POWER);
        }

        float range = this.meleeRange() * HIT_RANGE_MULTIPLIER;
        if (this.boss.distanceToSqr(target) > (double) range * range) {
            return;
        }
        if (!Utils.hasLineOfSight(this.boss.level(), this.boss, target, true)) {
            return;
        }

        if (this.boss.doHurtTarget(target)) {
            target.invulnerableTime = 0;
            this.boss.onMeleeHit(target);
            this.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 1.0F);
            if (dataIsSingleHit(this.currentAttack)
                    && this.boss.getRandom().nextFloat() < COMBO_CHANCE * (target.isBlocking() ? 2.0F : 1.0F)) {
                this.queueCombo = this.pickAttack();
            }
        }
    }

    private static boolean dataIsSingleHit(@Nullable AttackAnimationData data) {
        return data != null && data.isSingleHit();
    }

    private void stopMeleeAction(double distanceSqr) {
        this.meleeAnimTimer = 0;
        this.currentAttack = null;
        this.queueCombo = null;
        this.boss.serverTriggerAnimation("");
    }

    @Nullable
    private AttackAnimationData pickAttack() {
        if (this.moveset.isEmpty()) {
            return null;
        }
        return this.moveset.get(this.boss.getRandom().nextInt(this.moveset.size()));
    }

    private void faceTarget() {
        LivingEntity target = this.target;
        if (target == null) {
            return;
        }
        double dx = target.getX() - this.boss.getX();
        double dz = target.getZ() - this.boss.getZ();
        if (dx * dx + dz * dz < 1.0E-4D) {
            return;
        }
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        this.boss.setYRot(yaw);
        this.boss.setYHeadRot(yaw);
        this.boss.setYBodyRot(yaw);
    }

    private void playSwingSound() {
        this.playSound(SoundRegistry.GENERIC_BLADE_SWING.get(), 1.0F,
                Mth.randomBetweenInclusive(this.boss.getRandom(), 12, 18) * 0.1F);
    }

    private void playSound(SoundEvent sound, float volume, float pitch) {
        this.boss.playSound(sound, volume, pitch);
    }

    public void interruptAttack() {
        if (this.meleeAnimTimer > 0) {
            this.stopMeleeAction(this.boss.distanceToSqr(this.target == null ? this.boss : this.target));
        }
    }

    @Override
    public void stop() {
        super.stop();
        this.currentAttack = null;
        this.nextAttack = null;
        this.queueCombo = null;
        this.meleeAnimTimer = -1;
        this.spellCooldown = 10;
        this.meleeCooldown = 0;
        this.healCooldown = 0;
        this.teleportCooldown = 0;
        this.supportCooldown = 0;
        this.continuousCooldown = 0;
    }

    public List<String> debugMoveset() {
        List<String> names = new ArrayList<>();
        for (AttackAnimationData data : this.moveset) {
            names.add(data.animationId);
        }
        return names;
    }
}
