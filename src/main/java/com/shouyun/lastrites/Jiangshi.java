package com.shouyun.lastrites;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.syncher.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class Jiangshi extends Monster implements GeoEntity {
    static final EntityDataAccessor<Boolean> LED = SynchedEntityData.defineId(Jiangshi.class, EntityDataSerializers.BOOLEAN);
    Escort escort;
    @Override protected net.minecraft.world.InteractionResult mobInteract(Player p, net.minecraft.world.InteractionHand hand) {
        if (p.getItemInHand(hand).getItem() instanceof RitualProp prop && prop.name.equals("bell")) {
            if (!level().isClientSide) escort.toggle(p);
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(p, hand);
    }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        escort.save(tag);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        escort.load(tag);
    }
    private static final EntityDataAccessor<Long> RISE_END =
            SynchedEntityData.defineId(Jiangshi.class, EntityDataSerializers.LONG);
    private static final RawAnimation REPOSE = RawAnimation.begin().thenLoop("repose");
    private static final RawAnimation RISE = RawAnimation.begin().thenPlayAndHold("rise");

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LED, false);
        builder.define(RISE_END, 0L);
    }

    void beginRise(int delay) { beginRise(delay, true); }

    void beginRise(int delay, boolean persistent) {
        entityData.set(RISE_END, level().getGameTime() + delay + 32);
        yBodyRot = yHeadRot = getYRot();
        if (persistent) setPersistenceRequired();
    }

    boolean rising() { return entityData.get(RISE_END) != 0 && isAlive(); }
    int remaining() { return (int)(entityData.get(RISE_END) - level().getGameTime()); }

    @Override protected boolean isImmobile() { return rising() || super.isImmobile(); }
    @Override public boolean isPushable() { return !rising() && super.isPushable(); }

    @Override
    public void aiStep() {
        if (this.isAlive() && !rising() && this.isSunBurnTick()) {
            ItemStack head = this.getItemBySlot(EquipmentSlot.HEAD);
            boolean burn = true;
            if (!head.isEmpty()) {
                if (head.isDamageableItem()) {
                    Item item = head.getItem();
                    head.setDamageValue(head.getDamageValue() + this.random.nextInt(2));
                    if (head.getDamageValue() >= head.getMaxDamage()) {
                        this.onEquippedItemBroken(item, EquipmentSlot.HEAD);
                        this.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    }
                }
                burn = false;
            }
            if (burn) {
                this.igniteForSeconds(8.0F);
            }
        }
        super.aiStep();
    }

    @Override public void tick() {
        if (rising()) setDeltaMovement(Vec3.ZERO);
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        if (!rising()) {
            if (tickCount%10==0) CorpseKind.combat(this,server);
            return;
        }
        int left = remaining();
        if (left == 29) playSound(SoundEvents.ZOMBIE_AMBIENT, .75f, .65f);
        if (left > 0 && left <= 32 && left % 2 == 0) {
            double a = left * .41;
            for (int i : new int[]{-1, 1})
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX() + i * .46 * Math.cos(a),
                        getY() + 1.45 - left * .049, getZ() + i * .46 * Math.sin(a), 1, .02, .02, .02, .008);
        }
        if (left <= 0) {
            entityData.set(RISE_END, 0L);
            Vec3 forward = Vec3.directionFromRotation(0, getYRot());
            setDeltaMovement(forward.scale(.38).add(0, .43, 0));
            hasImpulse = true;
            server.sendParticles(ParticleTypes.POOF, getX(), getY(), getZ(), 14, .36, .08, .36, .04);
            playSound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, .45f, .82f);
        }
    }

    private static final RawAnimation RELEASE = RawAnimation.begin().thenPlay("release");
    private static final RawAnimation BOUND = RawAnimation.begin().thenPlayAndHold("bound");
    private StrikeGoal strike;

    void interruptStrike() {
        if (strike != null) strike.stop();
        stopTriggeredAnim("motion","strike");
    }

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation HOP = RawAnimation.begin().thenLoop("hop");
    static final RawAnimation STRIKE = RawAnimation.begin().thenPlay("strike");
    // Two controller transition ticks plus the 0.20 s extension key in strike.
    static final int STRIKE_WINDUP = 6;
    private static final RawAnimation HURT = RawAnimation.begin().thenPlay("hurt");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "motion", 2, state -> {
            if (isDeadOrDying()) return state.setAndContinue(DEATH);
            if (CorpseSeal.bound(this)) return state.setAndContinue(BOUND);
            if (rising()) return state.setAndContinue(remaining() > 32 ? REPOSE : RISE);
            if (hurtTime > 0) return state.setAndContinue(HURT);
            return state.setAndContinue(state.isMoving() ? HOP : IDLE);
        }).triggerableAnim("strike", STRIKE).triggerableAnim("release", RELEASE));
    }

    public Jiangshi(EntityType<? extends Jiangshi> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, .19).add(Attributes.ATTACK_DAMAGE, 3);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, escort = new Escort(this));
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, strike = new StrikeGoal());
        goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, .8));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private final class StrikeGoal extends MeleeAttackGoal {
        private LivingEntity victim;
        private int windup;

        StrikeGoal() {
            super(Jiangshi.this, 1, false);
        }

        @Override
        public boolean canContinueToUse() {
            // Navigation can finish while the arms are still extending.
            return (windup > 0 && victim == getTarget() && victim.isAlive()) || super.canContinueToUse();
        }

        @Override
        public void stop() {
            windup = 0;
            victim = null;
            super.stop();
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (windup > 0) {
                // Recheck range and line of sight at full extension. Never hit a replacement target.
                if (--windup == 0 && victim == target && canAttack(target)
                        && isWithinMeleeAttackRange(target) && getSensing().hasLineOfSight(target)) {
                    swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    if (doHurtTarget(target)) {
                        var kind = CorpseKind.of(Jiangshi.this);
                        if (kind==CorpseKind.WHITE) target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,65));
                        if (kind==CorpseKind.BLACK) target.knockback(.7,getX()-target.getX(),getZ()-target.getZ());
                    }
                }
            } else if (canPerformAttack(target)) {
                resetAttackCooldown();
                victim = target;
                windup = STRIKE_WINDUP;
                playSound(SoundEvents.ZOMBIE_AMBIENT,.42f,1.45f);
                triggerAnim("motion", "strike");
            }
        }
    }
}
