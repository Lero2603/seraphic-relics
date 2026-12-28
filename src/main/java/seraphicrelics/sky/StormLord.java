package seraphicrelics.sky;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentTable;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The master of the sky sanctuary: a huge breeze. The fight goes like that with the master of the citadel, in three phases with
 * a short shield and a wave of guards before each new one, but the spells are others: volleys of wind charges, lightning that
 * strikes where players run, a leap that shakes the ground and a gust around the boss. All of them can be seen coming.
 */
public class StormLord extends Breeze {
	/** Ignores armor but not Protection, like the fangs of the other boss. */
	private static final float LIGHTNING_DAMAGE = 10;
	private static final float GUST_DAMAGE = 10;
	private static final float SLAM_DAMAGE = 12;
	private static final double LIGHTNING_RADIUS = 1.9;
	private static final double GUST_RADIUS = 5.5;
	private static final double SLAM_RADIUS = 5;
	/** No single hit takes more than this, or a mace could end the fight at once. */
	private static final float MAX_HIT = 50;
	private static final int ARENA_RADIUS = 16;
	private static final int BAR_RANGE = 48;
	private static final int SIGHT = 40;
	private static final int SHIELD_TICKS = 50;
	private static final int FORGET_TICKS = 400;
	private static final int BLINK_COOLDOWN = 60;
	private static final float BLINK_DAMAGE = 45;
	private static final int MAX_BREEZES = 3;
	private static final int LEAP_TICKS = 24;
	private static final String GUARD_TAG = "seraphic_relics.sky_guard";

	private enum Attack {
		NONE(0), VOLLEY(16), LIGHTNING(20), LEAP(14), GUST(20), SUMMON(30);

		/** How long the boss gathers wind before the attack: the time to get away. */
		final int windup;

		Attack(int windup) {
			this.windup = windup;
		}
	}

	/** A place where lightning is about to strike. */
	private record Strike(Vec3 pos, int tick) { }

	private final ServerBossEvent bossBar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
	private final List<Strike> strikes = new ArrayList<>();
	private boolean fighting;
	private int phase = 1;
	private int shieldTicks;
	private int aloneTicks;
	private int blinkCooldown;
	private float damageSinceBlink;
	private @Nullable BlockPos treasure;
	private Direction treasureFacing = Direction.NORTH;

	// The attack that is going on. It is not saved: after a reload the boss just starts a new one.
	private @Nullable LivingEntity foe;
	private Attack attack = Attack.NONE;
	private Attack lastAttack = Attack.NONE;
	private int attackTicks;
	private int pause = 40;
	private int summonCooldown = 200;
	private Vec3 leapFrom = Vec3.ZERO;
	private Vec3 leapTo = Vec3.ZERO;

	public StormLord(EntityType<? extends StormLord> type, Level level) {
		super(type, level);
		this.xpReward = 500;
		// A default scale is not a change of the attribute, so the hitbox would stay that of a usual breeze.
		refreshDimensions();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 500)
				.add(Attributes.ARMOR, 10)
				.add(Attributes.ARMOR_TOUGHNESS, 4)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1)
				.add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1)
				.add(Attributes.MOVEMENT_SPEED, 0.45)
				.add(Attributes.FOLLOW_RANGE, SIGHT)
				.add(Attributes.STEP_HEIGHT, 1)
				.add(Attributes.SCALE, 2.2);
	}

	/** Ties the boss to its arena and tells it where its treasure appears: a double chest that starts at the given block. */
	void guard(BlockPos center, BlockPos treasure, Direction facing) {
		setHomeTo(center, ARENA_RADIUS);
		this.treasure = treasure.immutable();
		this.treasureFacing = facing;
	}

	// ---- The course of the fight ----

	/** Without the call of super: the brain of a breeze would fight in its own way. */
	@Override
	protected void customServerAiStep(ServerLevel level) {
		if (blinkCooldown > 0) {
			blinkCooldown--;
		}
		if (summonCooldown > 0) {
			summonCooldown--;
		}
		if (shieldTicks > 0) {
			shieldTicks--;
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(0.5), getZ(), 8, 0.9, 1.4, 0.9, 0.1);
		}
		if (tickCount % 10 == 0) {
			if (hasHome() && attack != Attack.LEAP && (!isInArena(position(), ARENA_RADIUS, 6) || isInWall())) {
				goHome(level);
			}
			updateFight(level);
			foe = findFoe(level);
		}
		tickStrikes(level);
		if (foe != null && !foe.isAlive()) {
			foe = null;
		}
		if (foe != null) {
			getLookControl().setLookAt(foe, 30, 30);
		}
		if (attack != Attack.NONE) {
			tickAttack(level);
		} else {
			move();
			if (foe != null && shieldTicks == 0 && --pause <= 0) {
				begin(chooseAttack(level));
			}
		}
		bossBar.setProgress(getHealth() / getMaxHealth());
	}

	private @Nullable LivingEntity findFoe(ServerLevel level) {
		return level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(SIGHT, 12, SIGHT), EntitySelector.NO_CREATIVE_OR_SPECTATOR).stream()
				.filter(player -> player.isAlive() && (fighting || hasLineOfSight(player)) && (!hasHome() || isInArena(player.position(), ARENA_RADIUS + 6, 16)))
				.min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
	}

	private boolean isInArena(Vec3 pos, double radius, double height) {
		Vec3 home = getHomePosition().getBottomCenter();
		return Math.hypot(pos.x - home.x, pos.z - home.z) <= radius && Math.abs(pos.y - home.y) <= height;
	}

	/** Keeps the bar up for those who are near, and forgets the fight when nobody is left. */
	private void updateFight(ServerLevel level) {
		if (!fighting) {
			return;
		}
		List<ServerPlayer> near = level.getPlayers(player -> player.isAlive() && player.distanceToSqr(this) < BAR_RANGE * BAR_RANGE);
		for (ServerPlayer player : List.copyOf(bossBar.getPlayers())) {
			if (!near.contains(player)) {
				bossBar.removePlayer(player);
			}
		}
		near.forEach(bossBar::addPlayer);
		if (hasHome()) {
			near.stream().filter(EntitySelector.NO_CREATIVE_OR_SPECTATOR).filter(this::hasFallenOff).forEach(player -> throwBack(level, player));
		}

		if (near.stream().anyMatch(EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
			aloneTicks = 0;
		} else if ((aloneTicks += 10) >= FORGET_TICKS) {
			fighting = false;
			aloneTicks = 0;
			phase = 1;
			setHealth(getMaxHealth());
			bossBar.setColor(BossEvent.BossBarColor.BLUE);
			bossBar.removeAllPlayers();
			stopAttack(40);
			strikes.clear();
			if (hasHome()) {
				goHome(level);
			}
		}
	}

	private boolean hasFallenOff(ServerPlayer player) {
		return !player.onGround() && !player.isFallFlying() && player.getY() < getHomePosition().getY() - 7 && player.getDeltaMovement().y < 0
				&& (player.fallDistance > 5 || player.hasEffect(MobEffects.SLOW_FALLING));
	}

	/** Falling off the arena costs some health but does not end the fight. */
	private void throwBack(ServerLevel level, ServerPlayer player) {
		Vec3 home = getHomePosition().getBottomCenter();
		Vec3 spot = null;
		for (int attempt = 0; attempt < 16 && spot == null; attempt++) {
			float angle = random.nextFloat() * Mth.TWO_PI;
			spot = floorAt(home.x + Mth.cos(angle) * 9, home.y + 2, home.z + Mth.sin(angle) * 9, 4);
		}
		if (spot == null) {
			spot = home;
		}
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, player.getX(), player.getY(), player.getZ(), 1, 0, 0, 0, 0);
		player.teleportTo(spot.x, spot.y + 3, spot.z);
		player.setDeltaMovement(Vec3.ZERO);
		player.hurtMarked = true;
		player.resetFallDistance();
		player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, true));
		float damage = Math.min(4, player.getHealth() - 1);
		if (damage > 0) {
			player.hurtServer(level, damageSources().indirectMagic(this, this), damage);
		}
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, spot.x, spot.y + 2, spot.z, 1, 0, 0, 0, 0);
		level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 2, 0.7F);
	}

	private void goHome(ServerLevel level) {
		Vec3 home = getHomePosition().getBottomCenter();
		blinkTo(level, home.x, home.y, home.z);
	}

	/** Keeps its distance and never stands still for long. */
	private void move() {
		if (tickCount % 30 != 0 || foe == null && random.nextInt(4) > 0) {
			return;
		}
		Vec3 center = hasHome() ? getHomePosition().getBottomCenter() : position();
		Vec3 best = null;
		double bestScore = Double.MAX_VALUE;
		for (int i = 0; i < 6; i++) {
			float angle = random.nextFloat() * Mth.TWO_PI;
			double distance = 3 + random.nextDouble() * 9;
			Vec3 spot = floorAt(center.x + Mth.cos(angle) * distance, center.y + 2, center.z + Mth.sin(angle) * distance, 4);
			if (spot == null) {
				continue;
			}
			double score = foe == null ? 0 : Math.abs(spot.distanceTo(foe.position()) - 9);
			if (score < bestScore) {
				bestScore = score;
				best = spot;
			}
		}
		if (best != null) {
			getNavigation().moveTo(best.x, best.y, best.z, 1);
		}
	}

	// ---- Attacks ----

	private Attack chooseAttack(ServerLevel level) {
		if (summonCooldown == 0 && breezes(level) < MAX_BREEZES) {
			return Attack.SUMMON;
		}
		if (foe != null && distanceToSqr(foe) < 20 && lastAttack != Attack.GUST) {
			return Attack.GUST;
		}
		List<Attack> choice = new ArrayList<>(List.of(Attack.VOLLEY, Attack.LIGHTNING));
		if (phase >= 2) {
			choice.add(Attack.LEAP);
		}
		choice.removeIf(next -> next == lastAttack);
		return choice.get(random.nextInt(choice.size()));
	}

	private void begin(Attack next) {
		attack = next;
		attackTicks = 0;
		getNavigation().stop();
		setPose(Pose.INHALING);
		playSound(next == Attack.LIGHTNING ? SoundEvents.BREEZE_CHARGE : SoundEvents.BREEZE_INHALE, 3, 0.7F);
	}

	private void stopAttack(int pause) {
		if (attack != Attack.NONE) {
			lastAttack = attack;
		}
		attack = Attack.NONE;
		this.pause = pause;
		setPose(Pose.STANDING);
	}

	private void tickAttack(ServerLevel level) {
		int time = ++attackTicks - attack.windup;
		int usualPause = 65 - phase * 15;
		if (foe == null && attack != Attack.LEAP) {
			stopAttack(usualPause);
			return;
		}
		switch (attack) {
			case VOLLEY -> {
				if (time >= 0 && time % 8 == 0) {
					setPose(Pose.SHOOTING);
					shoot(level);
				}
				if (time >= phase * 8) {
					stopAttack(usualPause);
				}
			}
			case LIGHTNING -> {
				if (time >= 0) {
					callLightning(level);
					stopAttack(usualPause + 15);
				}
			}
			case LEAP -> tickLeap(level, time, usualPause);
			case GUST -> {
				if (time < 0 && attackTicks % 3 == 0) {
					ring(level, ParticleTypes.SMALL_GUST, position(), GUST_RADIUS, 20);
				}
				if (time >= 0) {
					burst(level, position(), GUST_RADIUS, GUST_DAMAGE, 1.3);
					stopAttack(usualPause);
				}
			}
			case SUMMON -> {
				if (time >= 0) {
					int count = Math.min(phase, MAX_BREEZES - breezes(level));
					for (int i = 0; i < count; i++) {
						summonGuard(level, random.nextFloat() * Mth.TWO_PI, EntityType.BREEZE);
					}
					summonCooldown = 600 - phase * 60;
					stopAttack(usualPause);
				}
			}
			case NONE -> {
			}
		}
	}

	/** A fan of wind charges, wider in every phase. */
	private void shoot(ServerLevel level) {
		if (foe == null) {
			return;
		}
		Vec3 aim = new Vec3(foe.getX() - getX(), foe.getY(0.4) - getFiringYPosition(), foe.getZ() - getZ());
		for (int i = 1 - phase; i < phase; i++) {
			Vec3 way = aim.yRot(i * 0.22F);
			StormCharge charge = new StormCharge(this);
			charge.shoot(way.x, way.y, way.z, 0.9F, 1);
			level.addFreshEntity(charge);
		}
		playSound(SoundEvents.BREEZE_SHOOT, 2, 0.7F);
	}

	/** Lightning where every player is and will be; from the second phase on also around the nearest one. */
	private void callLightning(ServerLevel level) {
		setPose(Pose.SHOOTING);
		playSound(SoundEvents.TRIDENT_THUNDER.value(), 1.5F, 1.4F);
		for (Player player : players(level)) {
			Vec3 step = player.getKnownMovement().multiply(1, 0, 1);
			for (int wave = 0; wave <= phase; wave++) {
				Vec3 spot = player.position().add(step.scale(wave * 11));
				addStrike(spot.x, spot.y, spot.z, 22 + wave * 11);
			}
		}
		if (foe != null && phase >= 2) {
			int count = phase * 2;
			float turn = random.nextFloat() * Mth.TWO_PI;
			for (int i = 0; i < count; i++) {
				float angle = turn + Mth.TWO_PI * i / count;
				addStrike(foe.getX() + Mth.cos(angle) * 4.5, foe.getY(), foe.getZ() + Mth.sin(angle) * 4.5, 30);
			}
		}
	}

	private List<Player> players(ServerLevel level) {
		return level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(24, 10, 24), EntitySelector.NO_CREATIVE_OR_SPECTATOR);
	}

	private void addStrike(double x, double nearY, double z, int delay) {
		Vec3 floor = floorAt(x, nearY + 2, z, 8);
		if (floor != null) {
			strikes.add(new Strike(floor, tickCount + delay));
		}
	}

	private void tickStrikes(ServerLevel level) {
		for (Iterator<Strike> iterator = strikes.iterator(); iterator.hasNext(); ) {
			Strike strike = iterator.next();
			Vec3 pos = strike.pos;
			if (tickCount < strike.tick) {
				// The circle that shows where to run from.
				if (tickCount % 3 == 0) {
					ring(level, ParticleTypes.ELECTRIC_SPARK, pos, LIGHTNING_RADIUS, 12);
				}
				continue;
			}
			iterator.remove();
			LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
			if (bolt != null) {
				// Only for show: a real one would burn the drops and turn copper back.
				bolt.setVisualOnly(true);
				bolt.snapTo(pos.x, pos.y, pos.z);
				level.addFreshEntity(bolt);
			}
			for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(LIGHTNING_RADIUS + 0.3, 3, LIGHTNING_RADIUS + 0.3))) {
				if (Math.hypot(hit.getX() - pos.x, hit.getZ() - pos.z) <= LIGHTNING_RADIUS + 0.3 && !isFriend(hit)) {
					hit.hurtServer(level, damageSources().indirectMagic(this, this), LIGHTNING_DAMAGE);
				}
			}
		}
	}

	/** Jumps high and comes down where the target stood at the start. */
	private void tickLeap(ServerLevel level, int time, int usualPause) {
		if (time < 0) {
			return;
		}
		if (time == 0) {
			Vec3 goal = foe == null ? null : foe.position();
			if (goal != null && hasHome()) {
				// Never over the edge.
				Vec3 home = getHomePosition().getBottomCenter();
				Vec3 way = goal.subtract(home).multiply(1, 0, 1);
				goal = way.length() > 13 ? home.add(way.normalize().scale(13)) : goal;
			}
			goal = goal == null ? null : floorAt(goal.x, goal.y + 2, goal.z, 8);
			if (goal == null) {
				stopAttack(usualPause);
				return;
			}
			leapFrom = position();
			leapTo = goal;
			setPose(Pose.LONG_JUMPING);
			setNoGravity(true);
			playSound(SoundEvents.BREEZE_JUMP, 3, 0.7F);
			return;
		}
		if (time % 2 == 0) {
			ring(level, ParticleTypes.CLOUD, leapTo, SLAM_RADIUS, 24);
		}
		double part = Math.min(1, time / (double) LEAP_TICKS);
		Vec3 next = leapFrom.lerp(leapTo, part).add(0, 28 * part * (1 - part), 0);
		setDeltaMovement(next.subtract(position()));
		resetFallDistance();
		if (time > LEAP_TICKS || time > LEAP_TICKS / 2 && onGround()) {
			setNoGravity(false);
			setDeltaMovement(Vec3.ZERO);
			playSound(SoundEvents.BREEZE_LAND, 3, 0.6F);
			burst(level, position(), SLAM_RADIUS, SLAM_DAMAGE, 1.1);
			stopAttack(usualPause);
		}
	}

	/** Hurts and throws away everybody around. */
	private void burst(ServerLevel level, Vec3 center, double radius, float damage, double force) {
		// Small ones: bigger clouds hide the circles that warn of the next attack.
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, center.x, center.y + 1, center.z, 1, 0, 0, 0, 0);
		ring(level, ParticleTypes.SMALL_GUST, center, radius, 24);
		playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 3, 0.6F);
		for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius, 4, radius))) {
			double distance = Math.hypot(hit.getX() - center.x, hit.getZ() - center.z);
			if (hit == this || isFriend(hit) || distance > radius || !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(hit)) {
				continue;
			}
			if (hit.hurtServer(level, damageSources().indirectMagic(this, this), damage)) {
				push(hit, center, force);
			}
		}
	}

	private static void push(LivingEntity entity, Vec3 from, double force) {
		entity.knockback(force, from.x - entity.getX(), from.z - entity.getZ());
		entity.hurtMarked = true;
	}

	private static void ring(ServerLevel level, ParticleOptions particle, Vec3 center, double radius, int count) {
		for (int i = 0; i < count; i++) {
			float angle = Mth.TWO_PI * i / count;
			level.sendParticles(particle, center.x + Mth.cos(angle) * radius, center.y + 0.2, center.z + Mth.sin(angle) * radius, 1, 0, 0, 0, 0);
		}
	}

	// ---- Phases and guards ----

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean absolute = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
		if (shieldTicks > 0 && !absolute) {
			return false;
		}
		float before = getHealth();
		if (!super.hurtServer(level, source, absolute ? amount : Math.min(amount, MAX_HIT))) {
			return false;
		}
		if (!isAlive()) {
			return true;
		}
		if (!fighting) {
			fighting = true;
			updateFight(level);
		}
		int reached = getHealth() > getMaxHealth() * 2 / 3 ? 1 : getHealth() > getMaxHealth() / 3 ? 2 : 3;
		if (reached > phase) {
			startPhase(level, reached);
		} else {
			damageSinceBlink += before - getHealth();
			if (damageSinceBlink >= BLINK_DAMAGE && blinkCooldown == 0 && attack != Attack.LEAP) {
				blinkAway(level);
			}
		}
		return true;
	}

	private void startPhase(ServerLevel level, int newPhase) {
		phase = newPhase;
		shieldTicks = SHIELD_TICKS;
		if (phase == 3) {
			bossBar.setColor(BossEvent.BossBarColor.RED);
		}
		setNoGravity(false);
		stopAttack(20);
		if (hasHome()) {
			goHome(level);
		}
		playSound(SoundEvents.BREEZE_CHARGE, 4, 0.5F);
		for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(5), EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
			push(player, position(), 1.8);
		}
		for (int i = 0; i < 8; i++) {
			float angle = Mth.TWO_PI * i / 8;
			addStrike(getX() + Mth.cos(angle) * 5, getY(), getZ() + Mth.sin(angle) * 5, 25 + i % 2 * 10);
		}
		int guards = phase == 2 ? 3 : 4;
		for (int i = 0; i < guards; i++) {
			summonGuard(level, Mth.TWO_PI * i / guards, i % 2 == 0 ? EntityType.HUSK : EntityType.VINDICATOR);
		}
	}

	private int breezes(ServerLevel level) {
		return level.getEntitiesOfClass(Breeze.class, getBoundingBox().inflate(32), breeze -> breeze.isAlive() && breeze.getTags().contains(GUARD_TAG)).size();
	}

	private void summonGuard(ServerLevel level, float angle, EntityType<? extends Mob> type) {
		Vec3 spot = floorAt(getX() + Mth.cos(angle) * 5, getZ() + Mth.sin(angle) * 5);
		if (spot == null || !level.noCollision(type.getSpawnAABB(spot.x, spot.y, spot.z))) {
			spot = position();
		}
		Mob guard = type.create(level, EntitySpawnReason.MOB_SUMMONED);
		if (guard == null) {
			return;
		}
		guard.snapTo(spot.x, spot.y, spot.z, random.nextFloat() * 360, 0);
		guard.finalizeSpawn(level, level.getCurrentDifficultyAt(guard.blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
		if (type != EntityType.BREEZE) {
			guard.equip(new EquipmentTable(Sky.loot(type == EntityType.VINDICATOR ? "equipment/sky/floor_5_axe" : "equipment/sky/boss_guard_melee"), 0));
			setHealth(guard, 40);
			guard.setTarget(foe);
		}
		guard.addTag(GUARD_TAG);
		guard.setPersistenceRequired();
		level.addFreshEntityWithPassengers(guard);
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, spot.x, spot.y + 1, spot.z, 1, 0, 0, 0, 0);
	}

	private static void setHealth(Mob mob, double health) {
		AttributeInstance attribute = mob.getAttribute(Attributes.MAX_HEALTH);
		if (attribute != null) {
			attribute.setBaseValue(health);
			mob.setHealth(mob.getMaxHealth());
		}
	}

	boolean isFriend(Entity entity) {
		return entity == this || entity.getTags().contains(GUARD_TAG);
	}

	/** Leaves the attackers behind, with lightning where the boss has just stood. */
	private void blinkAway(ServerLevel level) {
		Vec3 center = hasHome() ? getHomePosition().getBottomCenter() : position();
		for (int attempt = 0; attempt < 16; attempt++) {
			Vec3 spot = floorAt(center.x + random.nextInt(19) - 9, center.z + random.nextInt(19) - 9);
			if (spot == null || spot.distanceToSqr(position()) < 36
					|| !level.noCollision(this, getBoundingBox().move(spot.subtract(position())))) {
				continue;
			}
			addStrike(getX(), getY(), getZ(), 18);
			blinkTo(level, spot.x, spot.y, spot.z);
			damageSinceBlink = 0;
			blinkCooldown = BLINK_COOLDOWN;
			return;
		}
	}

	private void blinkTo(ServerLevel level, double x, double y, double z) {
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, getX(), getY(0.5), getZ(), 1, 0, 0, 0, 0);
		playSound(SoundEvents.BREEZE_SLIDE, 3, 0.7F);
		getNavigation().stop();
		teleportTo(x, y, z);
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, x, y + 1.5, z, 1, 0, 0, 0, 0);
	}

	/** The floor near the height of the boss, or null where there is none. */
	private @Nullable Vec3 floorAt(double x, double z) {
		return floorAt(x, getY() + 2, z, 6);
	}

	private @Nullable Vec3 floorAt(double x, double fromY, double z, int depth) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(x, fromY, z).mutable();
		for (int i = 0; i < depth; i++) {
			BlockPos below = pos.below();
			if (level().getBlockState(below).isFaceSturdy(level(), below, Direction.UP)) {
				BlockState state = level().getBlockState(pos);
				double top = state.getCollisionShape(level(), pos).isEmpty() ? 0 : state.getCollisionShape(level(), pos).max(Direction.Axis.Y);
				if (top < 1) {
					return new Vec3(x, pos.getY() + top, z);
				}
			}
			pos.move(Direction.DOWN);
		}
		return null;
	}

	@Override
	public void die(DamageSource source) {
		boolean first = !dead;
		super.die(source);
		if (first && dead && level() instanceof ServerLevel level) {
			bossBar.setProgress(0);
			bossBar.removeAllPlayers();
			strikes.clear();
			setNoGravity(false);
			level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(32), mob -> mob.getTags().contains(GUARD_TAG)).forEach(guard -> guard.kill(level));
			if (treasure != null) {
				SkyPiece.placeTreasure(level, treasure, treasureFacing, random);
				treasure = null;
			}
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		bossBar.removeAllPlayers();
		super.remove(reason);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		bossBar.removePlayer(player);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("fighting", fighting);
		output.putInt("phase", phase);
		output.storeNullable("treasure", BlockPos.CODEC, treasure);
		output.store("treasure_facing", Direction.CODEC, treasureFacing);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		fighting = input.getBooleanOr("fighting", false);
		phase = Mth.clamp(input.getIntOr("phase", 1), 1, 3);
		treasure = input.read("treasure", BlockPos.CODEC).orElse(null);
		treasureFacing = input.read("treasure_facing", Direction.CODEC).orElse(Direction.NORTH);
		// It may have been saved in the middle of a leap.
		setNoGravity(false);
		bossBar.setColor(phase == 3 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.BLUE);
		bossBar.setName(getDisplayName());
	}

	@Override
	public void setCustomName(@Nullable Component name) {
		super.setCustomName(name);
		bossBar.setName(getDisplayName());
	}

	@Override
	protected boolean considersEntityAsAlly(Entity entity) {
		return isFriend(entity) || super.considersEntityAsAlly(entity);
	}

	/** Thunderstorms belong to it. */
	@Override
	public void thunderHit(ServerLevel level, LightningBolt bolt) {
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	/** A boat or a minecart would make the boss helpless. */
	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	/** Deeper than the voice of an ordinary breeze. */
	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.7F;
	}
}
