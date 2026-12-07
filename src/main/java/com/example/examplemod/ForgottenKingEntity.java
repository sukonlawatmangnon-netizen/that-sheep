package com.example.examplemod;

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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

public class ForgottenKingEntity extends PathfinderMob {

    // ===== ค่าที่ปรับบาลานซ์ได้ =====
    public static final int HAND_COUNT = 10;
    public static final float HAND_MAX_HP = 600.0F;
    public static final float HAND_SIZE = 2.5F;
    private static final float MIN_DAMAGE = 0.1F;              // ดาเมจขั้นต่ำที่เข้าตัว
    private static final float HAND_REGEN_PER_TICK = 0.5F;     // มือรีเจน 10 เลือด/วินาที
    private static final float BODY_REGEN_PER_TICK = 0.05F;    // ตัวรีเจน 1 เลือด/วินาที (ตอนมือครบ)
    private static final float RING_RADIUS = 5.5F;
    private static final float RING_HEIGHT = 6.5F;

    private static final EntityDataAccessor<Integer> HANDS_ALIVE =
            SynchedEntityData.defineId(ForgottenKingEntity.class, EntityDataSerializers.INT);

    private final HandPart[] hands = new HandPart[HAND_COUNT];
    private final float[] handHp = new float[HAND_COUNT];
    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Component.literal("ผู้พิทักษ์ผืนป่า"),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.PROGRESS);

    public ForgottenKingEntity(EntityType<? extends ForgottenKingEntity> type, Level level) {
        super(type, level);
        this.noCulling = true;
        this.setNoGravity(true);
        this.setPersistenceRequired();
        for (int i = 0; i < HAND_COUNT; i++) {
            hands[i] = new HandPart(this, i);
            handHp[i] = HAND_MAX_HP;
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(HANDS_ALIVE, (1 << HAND_COUNT) - 1);
    }

    // ===== ระบบชิ้นส่วน (เหมือน Ender Dragon) =====
    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return hands;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < hands.length; i++) {
            hands[i].setId(id + i + 1);
        }
    }

    public boolean isHandAlive(int i) {
        return (this.entityData.get(HANDS_ALIVE) & (1 << i)) != 0;
    }

    public int aliveHands() {
        return Integer.bitCount(this.entityData.get(HANDS_ALIVE));
    }

    /** ตำแหน่งมือที่ i เทียบกับตัวบอส (ใช้ทั้งฝั่งเกมและฝั่งเรนเดอร์) */
    public Vec3 getHandOffset(int i, float partialTick) {
        double a = (Math.PI * 2.0 / HAND_COUNT) * i + (this.tickCount + partialTick) * 0.02D;
        float yaw = Mth.rotLerp(partialTick, this.yRotO, this.getYRot()) * ((float) Math.PI / 180F);
        double rightX = Math.cos(yaw), rightZ = Math.sin(yaw);
        double fwdX = -Math.sin(yaw), fwdZ = Math.cos(yaw);
        double c = Math.cos(a) * RING_RADIUS;
        double h = RING_HEIGHT + Math.sin(a) * RING_RADIUS;
        return new Vec3(rightX * c - fwdX * 1.5D, h, rightZ * c - fwdZ * 1.5D);
    }

    private void updateHandPositions() {
        for (int i = 0; i < HAND_COUNT; i++) {
            Vec3 o = getHandOffset(i, 0.0F);
            hands[i].setPos(getX() + o.x, getY() + o.y - HAND_SIZE / 2.0D, getZ() + o.z);
        }
    }

    // ===== ดาเมจ =====
    /** ตีโดนตัวบอส */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide) {
            return false;
        }
        // /kill และ void ผ่านได้ (ไว้ให้แอดมินลบบอส)
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        float multiplier = 1.0F - 0.1F * aliveHands(); // 10 มือ = ต้านทาน 100%
        float reduced = Math.max(MIN_DAMAGE, amount * multiplier);
        return super.hurt(source, reduced);
    }

    /** ตีโดนมือ */
    public boolean hurtHand(HandPart part, DamageSource source, float amount) {
        if (this.level().isClientSide || !isHandAlive(part.index)) {
            return false;
        }
        handHp[part.index] -= amount;
        ((ServerLevel) this.level()).sendParticles(ParticleTypes.CRIT,
                part.getX(), part.getY(0.5D), part.getZ(), 8, 0.6D, 0.6D, 0.6D, 0.2D);
        if (handHp[part.index] <= 0.0F) {
            handHp[part.index] = 0.0F;
            killHand(part.index);
        }
        return true;
    }

    private void killHand(int i) {
        int mask = this.entityData.get(HANDS_ALIVE) & ~(1 << i);
        this.entityData.set(HANDS_ALIVE, mask);
        ((ServerLevel) this.level()).sendParticles(ParticleTypes.EXPLOSION,
                hands[i].getX(), hands[i].getY(0.5D), hands[i].getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
        this.playSound(SoundEvents.GENERIC_EXPLODE, 3.0F, 0.8F);
        updateBossBar();
    }

    // ===== ทุกๆ tick =====
    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            serverTick();
        }
        updateHandPositions();
    }

    private void serverTick() {
        // หันหน้าหาผู้เล่นที่ใกล้สุด
        Player target = this.level().getNearestPlayer(this, 80.0D);
        if (target != null && !target.isSpectator()) {
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        }
        int alive = aliveHands();
        // มือรีเจน
        for (int i = 0; i < HAND_COUNT; i++) {
            if (isHandAlive(i)) {
                handHp[i] = Math.min(HAND_MAX_HP, handHp[i] + HAND_REGEN_PER_TICK);
            }
        }
        // ตัวรีเจน: ยิ่งมือหาย ยิ่งรีเจนช้า
        if (alive > 0 && getHealth() > 0.0F && getHealth() < getMaxHealth()) {
            heal(BODY_REGEN_PER_TICK * alive / HAND_COUNT);
        }
        if (this.tickCount % 10 == 0) {
            updateBossBar();
        }
    }

    private void updateBossBar() {
        bossEvent.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0.0F, 1.0F));
        bossEvent.setName(Component.literal(
                "ผู้พิทักษ์ผืนป่า  [มือ " + aliveHands() + "/" + HAND_COUNT + "]"));
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    // ===== เซฟ/โหลด =====
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        for (int i = 0; i < HAND_COUNT; i++) {
            tag.putFloat("HandHp" + i, handHp[i]);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int mask = 0;
        for (int i = 0; i < HAND_COUNT; i++) {
            if (tag.contains("HandHp" + i)) {
                handHp[i] = tag.getFloat("HandHp" + i);
            }
            if (handHp[i] > 0.0F) {
                mask |= (1 << i);
            }
        }
        this.entityData.set(HANDS_ALIVE, mask);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ===== ชิ้นส่วนมือ =====
    public static class HandPart extends PartEntity<ForgottenKingEntity> {
        public final int index;
        private final EntityDimensions size;

        public HandPart(ForgottenKingEntity parent, int index) {
            super(parent);
            this.index = index;
            this.size = EntityDimensions.scalable(HAND_SIZE, HAND_SIZE);
            this.refreshDimensions();
        }

        @Override
        protected void defineSynchedData() {
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        public boolean isPickable() {
            return getParent().isHandAlive(index);
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return !this.isInvulnerableTo(source) && getParent().hurtHand(this, source, amount);
        }

        @Override
        public boolean is(Entity entity) {
            return this == entity || getParent() == entity;
        }

        @Override
        public EntityDimensions getDimensions(Pose pose) {
            return this.size;
        }
    }
}
