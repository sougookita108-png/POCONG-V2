package id.yudistira.pocong;

import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Pocong horor. Tidak punya AI mob biasa; dikendalikan state machine:
 *  PEEK    - berdiri diam jauh, ngintip. Kalau terus ditatap -> CHASE. Kalau pemain membuang muka -> teleport mendekat.
 *  CHASE   - mengejar dengan LOMPAT (bukan teleport). Kena -> jumpscare.
 *  AMBUSH  - muncul tiba-tiba di depan mata, lalu jumpscare.
 *  BEDSIDE - mengintip pemain yang tidur, makin dekat (teleport), lalu jumpscare + pemain dibangunkan.
 *  SCARED  - sesudah jumpscare: diam menatap lalu menghilang.
 */
public class PocongEntity extends Monster {
	public static final int STATE_PEEK = 0;
	public static final int STATE_CHASE = 1;
	public static final int STATE_AMBUSH = 2;
	public static final int STATE_BEDSIDE = 3;
	public static final int STATE_SCARED = 4;

	private static final EntityDataAccessor<Integer> DATA_STATE =
			SynchedEntityData.defineId(PocongEntity.class, EntityDataSerializers.INT);

	private static final double STARE_DOT = 0.965;  // menatap langsung (~15 derajat)
	private static final double VIEW_DOT = 0.80;    // masih ada di sudut pandang

	private UUID targetId;
	private int stateTicks;
	private int orphanTicks;
	private int stareTicks;
	private int lookAwayTicks;
	private int hopCooldown;
	private boolean wasOnGround = true;
	private int stuckCheck;
	private Vec3 stuckPos = Vec3.ZERO;
	private int stuckStrikes;

	public PocongEntity(EntityType<? extends PocongEntity> type, Level level) {
		super(type, level);
		this.xpReward = 10;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 30.0)
				.add(Attributes.MOVEMENT_SPEED, 0.22)
				.add(Attributes.ATTACK_DAMAGE, 4.0)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_STATE, STATE_PEEK);
	}

	public int getPocongState() {
		return this.entityData.get(DATA_STATE);
	}

	private void setPocongState(int state) {
		this.entityData.set(DATA_STATE, state);
		this.stateTicks = 0;
	}

	/** Spawn pocong untuk seorang pemain. */
	public static PocongEntity spawn(ServerLevel level, Vec3 pos, int state, ServerPlayer target) {
		PocongEntity e = new PocongEntity(PocongMod.POCONG, level);
		e.moveTo(pos.x, pos.y, pos.z, 0.0f, 0.0f);
		e.targetId = target.getUUID();
		e.setPocongState(state);
		e.faceEntity(target);
		level.addFreshEntity(e);
		return e;
	}

	/** Dipakai perintah /pocong chase. */
	public void forceChase(ServerPlayer p) {
		this.targetId = p.getUUID();
		startChase(p);
	}

	// ------------------------------------------------------------------ server tick

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide) {
			return;
		}
		this.stateTicks++;

		ServerPlayer target = resolveTarget();
		if (target == null) {
			if (++orphanTicks > 100) this.discard();
			return;
		}
		orphanTicks = 0;

		switch (getPocongState()) {
			case STATE_PEEK -> tickPeek(target);
			case STATE_CHASE -> tickChase(target);
			case STATE_AMBUSH -> tickAmbush(target);
			case STATE_BEDSIDE -> tickBedside(target);
			case STATE_SCARED -> tickScared(target);
			default -> { }
		}
		this.wasOnGround = this.onGround();
	}

	private ServerPlayer resolveTarget() {
		if (targetId != null) {
			Player p = this.level().getPlayerByUUID(targetId);
			if (p instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && sp.level() == this.level()) {
				return sp;
			}
			return null;
		}
		Player near = this.level().getNearestPlayer(this, 64.0);
		if (near instanceof ServerPlayer sp) {
			targetId = sp.getUUID();
			return sp;
		}
		return null;
	}

	// ---- PEEK ----
	private void tickPeek(ServerPlayer p) {
		freeze();
		faceEntity(p);
		double dist = this.distanceTo(p);
		boolean staring = HauntSpots.isLookingAt(p, this, STARE_DOT);
		boolean inView = HauntSpots.isLookingAt(p, this, VIEW_DOT);

		if (staring) {
			stareTicks++;
			lookAwayTicks = 0;
			// detak jantung makin cepat saat ditatap
			if (stareTicks == 12 || (stareTicks > 12 && stareTicks % 16 == 0)) {
				playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 1.6f, 0.9f);
			}
		} else {
			if (stareTicks > 0) stareTicks--;
			if (!inView) lookAwayTicks++;
		}

		if (stareTicks >= PocongConfig.STARE_TICKS_TO_CHASE || dist < 5.0) {
			startChase(p);
			return;
		}
		if (lookAwayTicks >= PocongConfig.RELOCATE_AFTER_LOOKAWAY_TICKS) {
			relocate(p, dist);
			return;
		}
		if (stateTicks > PocongConfig.PEEK_LIFETIME_TICKS) {
			vanish(false);
		}
	}

	/** Teleport ke titik ngintip lain, sedikit lebih dekat (hanya saat tidak ditatap). */
	private void relocate(ServerPlayer p, double dist) {
		double min = Math.max(10.0, dist - 6.0);
		double max = Math.max(min + 4.0, dist - 1.0);
		Vec3 s = HauntSpots.findPeekSpot((ServerLevel) this.level(), p, min, max, 80.0, true, this.random);
		lookAwayTicks = 0;
		if (s == null) {
			return;
		}
		blinkTo(s);
		stareTicks = 0;
	}

	private void startChase(ServerPlayer p) {
		setPocongState(STATE_CHASE);
		stareTicks = 0;
		hopCooldown = 0;
		stuckStrikes = 0;
		this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 2.0f, 0.5f);
		this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.5f, 0.45f);
	}

	// ---- CHASE ----
	private void tickChase(ServerPlayer p) {
		faceEntity(p);
		if (hopCooldown > 0) hopCooldown--;

		// mendarat -> bunyi gedebuk
		if (this.onGround() && !wasOnGround) {
			this.playSound(SoundEvents.WOOL_FALL, 1.6f, 0.5f);
			this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.HOSTILE, 0.8f, 0.4f);
		}

		if (this.getBoundingBox().inflate(0.5, 0.0, 0.5).intersects(p.getBoundingBox())) {
			scare(p, 0);
			return;
		}

		Vec3 to = p.position().subtract(this.position());
		double hd = Math.sqrt(to.x * to.x + to.z * to.z);

		if (this.onGround() && hopCooldown <= 0 && hd > 0.5) {
			double rubber = 1.0 + Math.min(0.5, Math.max(0.0, hd - 8.0) / 50.0);
			double hv = PocongConfig.HOP_SPEED * rubber;
			double vy = this.horizontalCollision ? PocongConfig.HOP_HEIGHT + 0.2 : PocongConfig.HOP_HEIGHT;
			this.setDeltaMovement(to.x / hd * hv, vy, to.z / hd * hv);
			this.hasImpulse = true;
			this.hopCooldown = PocongConfig.HOP_COOLDOWN_TICKS;
			this.playSound(SoundEvents.WOOL_HIT, 1.0f, 0.5f);
		}

		// macet -> teleport ke dekat pemain (di luar pandangan)
		if (++stuckCheck >= 20) {
			stuckCheck = 0;
			double moved = this.position().subtract(stuckPos).horizontalDistance();
			stuckPos = this.position();
			if (moved < 1.0 && hd > 3.0) stuckStrikes++; else stuckStrikes = 0;
			if (stuckStrikes >= 2) {
				stuckStrikes = 0;
				Vec3 s = HauntSpots.findPeekSpot((ServerLevel) this.level(), p, 6.0, 10.0, 180.0, false, this.random);
				if (s != null) blinkTo(s);
			}
		}

		if (stateTicks > PocongConfig.CHASE_MAX_TICKS || this.distanceTo(p) > 70.0) {
			vanish(true);
		}
	}

	// ---- AMBUSH ----
	private void tickAmbush(ServerPlayer p) {
		freeze();
		faceEntity(p);
		if (stateTicks == 5) {
			scare(p, 0);
		}
	}

	// ---- BEDSIDE ----
	private void tickBedside(ServerPlayer p) {
		freeze();
		faceEntity(p);
		if (!p.isSleeping() && stateTicks > 2) {
			// pemain keburu bangun: lanjut jadi pengintai biasa
			setPocongState(STATE_PEEK);
			stareTicks = 0;
			lookAwayTicks = 0;
			return;
		}
		ServerLevel level = (ServerLevel) this.level();
		if (stateTicks == 1) {
			playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.8f);
		} else if (stateTicks == 30) {
			Vec3 s = HauntSpots.findAroundBed(level, p, 3.4);
			if (s != null) blinkTo(s);
			playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 1.6f, 1.0f);
		} else if (stateTicks == 52) {
			Vec3 s = HauntSpots.findAroundBed(level, p, 2.0);
			if (s != null) blinkTo(s);
			playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 2.0f, 1.2f);
		} else if (stateTicks == 62) {
			scare(p, 1);
			p.stopSleepInBed(true, true);
		}
	}

	// ---- SCARED ----
	private void tickScared(ServerPlayer p) {
		freeze();
		faceEntity(p);
		if (stateTicks > 24) {
			vanish(true);
		}
	}

	// ------------------------------------------------------------------ jumpscare

	private void scare(ServerPlayer p, int variant) {
		boolean wasChasing = getPocongState() == STATE_CHASE;
		setPocongState(STATE_SCARED);
		ServerPlayNetworking.send(p, new JumpscarePayload(variant));
		p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
		p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
		p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, false));
		if (wasChasing && p.getHealth() > 6.0f) {
			p.hurt(this.damageSources().mobAttack(this), PocongConfig.CATCH_DAMAGE);
		}
	}

	// ------------------------------------------------------------------ util

	private void blinkTo(Vec3 s) {
		this.moveTo(s.x, s.y, s.z, this.getYRot(), 0.0f);
		this.setDeltaMovement(Vec3.ZERO);
		this.fallDistance = 0.0f;
	}

	private void freeze() {
		if (this.onGround()) {
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		}
	}

	private void faceEntity(Entity e) {
		Vec3 to = e.getEyePosition().subtract(this.getEyePosition());
		float yaw = (float) (Mth.atan2(to.z, to.x) * (180.0 / Math.PI)) - 90.0f;
		float pitch = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;
	}

	private void playToPlayer(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
		this.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
	}

	public void vanish(boolean withEffects) {
		if (this.level() instanceof ServerLevel sl) {
			if (withEffects) {
				sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.2, getZ(), 18, 0.3, 0.9, 0.3, 0.02);
				sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.7f, 0.5f);
			}
		}
		this.discard();
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		int st = getPocongState();
		if (st != STATE_CHASE && st != STATE_SCARED && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// diserang saat ngintip/menyergap: hantunya melenyap
			if (!this.level().isClientSide && source.getEntity() instanceof Player) {
				vanish(true);
			}
			return false;
		}
		return super.hurt(source, amount);
	}

	@Override
	protected boolean shouldDespawnInPeaceful() {
		return false;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		if (getPocongState() != STATE_CHASE) return;
		this.playSound(SoundEvents.WOOL_STEP, 0.7f, 0.6f);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VEX_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.GHAST_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.6f;
	}
}
