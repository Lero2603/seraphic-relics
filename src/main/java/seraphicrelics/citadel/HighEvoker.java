package seraphicrelics.citadel;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentTable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.illager.SpellcasterIllager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The master of the citadel. The fight has three phases: every new one starts with a short shield and a wave of guards,
 * and brings faster and wider spells. The boss bar shows up with the first hit. The treasure appears when the boss dies.
 */
public class HighEvoker extends SpellcasterIllager {
	public static final float FANG_DAMAGE = 10;
	/** No single hit takes more than this, or a mace could end the fight at once. */
	private static final float MAX_HIT = 50;
	private static final int ARENA_RADIUS = 16;
	private static final int BAR_RANGE = 48;
	private static final int SHIELD_TICKS = 50;
	private static final int FORGET_TICKS = 400;
	private static final int BLINK_COOLDOWN = 60;
	private static final float BLINK_DAMAGE = 45;
	private static final int MAX_VEXES = 8;
	private static final String GUARD_TAG = "seraphic_relics.citadel_guard";

	private final ServerBossEvent bossBar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.PROGRESS);
	private boolean fighting;
	private int phase = 1;
	private int shieldTicks;
	private int aloneTicks;
	private int blinkCooldown;
	private float damageSinceBlink;
	private @Nullable BlockPos treasure;
	private Direction treasureFacing = Direction.NORTH;

	public HighEvoker(EntityType<? extends HighEvoker> type, Level level) {
		super(type, level);
		this.xpReward = 500;
		// A default scale is not a change of the attribute, so the hitbox would stay that of a usual evoker.
		refreshDimensions();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 500)
				.add(Attributes.ARMOR, 10)
				.add(Attributes.ARMOR_TOUGHNESS, 4)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1)
				.add(Attributes.MOVEMENT_SPEED, 0.5)
				.add(Attributes.FOLLOW_RANGE, 40)
				.add(Attributes.STEP_HEIGHT, 1)
				.add(Attributes.SCALE, 1.75);
	}

	/** Ties the boss to its hall and tells it where its treasure appears: a double chest that starts at the given block. */
	void guard(BlockPos center, BlockPos treasure, Direction facing) {
		setHomeTo(center, ARENA_RADIUS);
		this.treasure = treasure.immutable();
		this.treasureFacing = facing;
	}

	// Not the goals of raiders: the boss must not leave for a raid or pick up a banner.
	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new SpellcasterCastingSpellGoal());
		goalSelector.addGoal(2, new SummonVexesGoal());
		goalSelector.addGoal(3, new HuntingFangsGoal());
		goalSelector.addGoal(4, new FangsGoal());
		goalSelector.addGoal(5, new AvoidEntityGoal<>(this, Player.class, 5, 0.6, 0.9));
		goalSelector.addGoal(8, new RandomStrollGoal(this, 0.6));
		goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 16));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Raider.class));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true).setUnseenMemoryTicks(300));
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (blinkCooldown > 0) {
			blinkCooldown--;
		}
		if (shieldTicks > 0) {
			shieldTicks--;
			level.sendParticles(ParticleTypes.WITCH, getX(), getY(0.5), getZ(), 6, 0.7, 1.2, 0.7, 0);
		}
		if (tickCount % 10 == 0) {
			if (hasHome() && (!closerToHome(ARENA_RADIUS) || isInWall())) {
				goHome(level);
			}
			updateFight(level);
		}
		bossBar.setProgress(getHealth() / getMaxHealth());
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

		if (near.stream().anyMatch(EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
			aloneTicks = 0;
		} else if ((aloneTicks += 10) >= FORGET_TICKS) {
			fighting = false;
			aloneTicks = 0;
			phase = 1;
			setHealth(getMaxHealth());
			bossBar.setColor(BossEvent.BossBarColor.PINK);
			bossBar.removeAllPlayers();
			if (hasHome()) {
				goHome(level);
			}
		}
	}

	private boolean closerToHome(double radius) {
		Vec3 home = getHomePosition().getBottomCenter();
		return Math.abs(getX() - home.x) <= radius && Math.abs(getZ() - home.z) <= radius && Math.abs(getY() - home.y) <= 6;
	}

	private void goHome(ServerLevel level) {
		Vec3 home = getHomePosition().getBottomCenter();
		blinkTo(level, home.x, home.y, home.z);
	}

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
			if (damageSinceBlink >= BLINK_DAMAGE && blinkCooldown == 0) {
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
		level.playSound(null, blockPosition(), SoundEvents.EVOKER_PREPARE_WOLOLO, SoundSource.HOSTILE, 3, 0.6F);
		if (hasHome()) {
			goHome(level);
		}
		for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(5), EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
			player.knockback(1.8, getX() - player.getX(), getZ() - player.getZ());
			player.hurtMarked = true;
		}
		for (int ring = 0; ring < 5; ring++) {
			fangRing(position(), 2 + ring * 2, 8 + ring * 6, ring * 4);
		}
		int guards = phase == 2 ? 3 : 4;
		for (int i = 0; i < guards; i++) {
			summonGuard(level, Mth.TWO_PI * i / guards, i % 2 == 0 ? EntityType.WITHER_SKELETON : EntityType.VINDICATOR);
		}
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
		String equipment = type == EntityType.VINDICATOR ? "equipment/citadel/floor_5_axe" : "equipment/citadel/boss_guard_melee";
		guard.equip(new EquipmentTable(Citadel.loot(equipment), 0));
		setAttribute(guard, 40);
		guard.addTag(GUARD_TAG);
		guard.setPersistenceRequired();
		guard.setTarget(getTarget());
		level.addFreshEntityWithPassengers(guard);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, spot.x, spot.y + 1, spot.z, 20, 0.4, 0.8, 0.4, 0.02);
	}

	private static void setAttribute(Mob mob, double health) {
		AttributeInstance attribute = mob.getAttribute(Attributes.MAX_HEALTH);
		if (attribute != null) {
			attribute.setBaseValue(health);
			mob.setHealth(mob.getMaxHealth());
		}
	}

	/** Leaves the attackers behind, with a ring of fangs where the boss has just stood. */
	private void blinkAway(ServerLevel level) {
		Vec3 center = hasHome() ? getHomePosition().getBottomCenter() : position();
		for (int attempt = 0; attempt < 16; attempt++) {
			Vec3 spot = floorAt(center.x + random.nextInt(19) - 9, center.z + random.nextInt(19) - 9);
			if (spot == null || spot.distanceToSqr(position()) < 36
					|| !level.noCollision(this, getBoundingBox().move(spot.subtract(position())))) {
				continue;
			}
			fangRing(position(), 1.5, 6, 0);
			fangRing(position(), 3, 10, 3);
			blinkTo(level, spot.x, spot.y, spot.z);
			damageSinceBlink = 0;
			blinkCooldown = BLINK_COOLDOWN;
			return;
		}
	}

	private void blinkTo(ServerLevel level, double x, double y, double z) {
		level.sendParticles(ParticleTypes.PORTAL, getX(), getY(0.5), getZ(), 60, 0.5, 1.2, 0.5, 0.3);
		level.playSound(null, blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 2, 0.8F);
		getNavigation().stop();
		teleportTo(x, y, z);
		level.sendParticles(ParticleTypes.PORTAL, x, y + 1.5, z, 60, 0.5, 1.2, 0.5, 0.3);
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

	private void fang(double x, double nearY, double z, float angle, int delay) {
		Vec3 floor = floorAt(x, nearY + 2, z, 6);
		if (floor != null) {
			level().addFreshEntity(new EvokerFangs(level(), floor.x, floor.y, floor.z, angle, delay, this));
		}
	}

	private void fangRing(Vec3 center, double radius, int count, int delay) {
		for (int i = 0; i < count; i++) {
			float angle = Mth.TWO_PI * i / count;
			fang(center.x + Mth.cos(angle) * radius, center.y, center.z + Mth.sin(angle) * radius, angle, delay);
		}
	}

	@Override
	public void die(DamageSource source) {
		boolean first = !dead;
		super.die(source);
		if (first && dead && level() instanceof ServerLevel level) {
			bossBar.setProgress(0);
			bossBar.removeAllPlayers();
			AABB hall = getBoundingBox().inflate(32);
			level.getEntitiesOfClass(Vex.class, hall, vex -> vex.getOwner() == this).forEach(vex -> vex.kill(level));
			level.getEntitiesOfClass(Mob.class, hall, mob -> mob.getTags().contains(GUARD_TAG)).forEach(guard -> guard.kill(level));
			if (treasure != null) {
				CitadelPiece.placeTreasure(level, treasure, treasureFacing, random);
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
		bossBar.setColor(phase == 3 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PINK);
		bossBar.setName(getDisplayName());
	}

	@Override
	public void setCustomName(@Nullable Component name) {
		super.setCustomName(name);
		bossBar.setName(getDisplayName());
	}

	@Override
	protected boolean considersEntityAsAlly(Entity entity) {
		return entity == this || super.considersEntityAsAlly(entity) || entity.getTags().contains(GUARD_TAG)
				|| entity instanceof Vex vex && vex.getOwner() == this;
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	public boolean canJoinRaid() {
		return false;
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

	@Override
	public void applyRaidBuffs(ServerLevel level, int wave, boolean unused) {
	}

	@Override
	public SoundEvent getCelebrateSound() {
		return SoundEvents.EVOKER_CELEBRATE;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.EVOKER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.EVOKER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.EVOKER_DEATH;
	}

	@Override
	protected SoundEvent getCastingSoundEvent() {
		return SoundEvents.EVOKER_CAST_SPELL;
	}

	/** Deeper than the voice of an ordinary evoker. */
	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.75F;
	}

	/** Lines of fangs towards the target, more of them in every phase; rings around the boss when the target is close. */
	private class FangsGoal extends SpellcasterUseSpellGoal {
		@Override
		protected void performSpellCasting() {
			LivingEntity target = getTarget();
			if (target == null) {
				return;
			}
			double y = Math.max(target.getY(), getY());
			if (distanceToSqr(target) < 20) {
				for (int ring = 0; ring <= phase; ring++) {
					fangRing(new Vec3(getX(), y, getZ()), 1.5 + ring * 1.5, 6 + ring * 5, ring * 3);
				}
				return;
			}
			float aim = (float) Mth.atan2(target.getZ() - getZ(), target.getX() - getX());
			for (int line = 1 - phase; line < phase; line++) {
				float angle = aim + line * 0.3F;
				for (int i = 0; i < 18; i++) {
					double distance = 1.5 + 1.25 * i;
					fang(getX() + Mth.cos(angle) * distance, y, getZ() + Mth.sin(angle) * distance, angle, i);
				}
			}
		}

		@Override
		protected int getCastingTime() {
			return 30;
		}

		@Override
		protected int getCastingInterval() {
			return 100 - phase * 20;
		}

		@Override
		protected SoundEvent getSpellPrepareSound() {
			return SoundEvents.EVOKER_PREPARE_ATTACK;
		}

		@Override
		protected IllagerSpell getSpell() {
			return IllagerSpell.FANGS;
		}
	}

	/** From the second phase on: fangs burst out right under every player in the hall, wave after wave. */
	private class HuntingFangsGoal extends SpellcasterUseSpellGoal {
		@Override
		public boolean canUse() {
			return phase >= 2 && super.canUse();
		}

		@Override
		protected void performSpellCasting() {
			for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(24, 8, 24), EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
				Vec3 step = player.getKnownMovement().multiply(1, 0, 1);
				for (int wave = 0; wave < phase; wave++) {
					Vec3 spot = player.position().add(step.scale(wave * 10));
					fang(spot.x, spot.y, spot.z, 0, 4 + wave * 12);
					fangRing(spot, 1.4, 6, 4 + wave * 12);
				}
			}
		}

		@Override
		protected int getCastingTime() {
			return 40;
		}

		@Override
		protected int getCastingInterval() {
			return phase == 2 ? 200 : 130;
		}

		@Override
		protected SoundEvent getSpellPrepareSound() {
			return SoundEvents.EVOKER_PREPARE_WOLOLO;
		}

		@Override
		protected IllagerSpell getSpell() {
			return IllagerSpell.WOLOLO;
		}
	}

	private class SummonVexesGoal extends SpellcasterUseSpellGoal {
		@Override
		public boolean canUse() {
			return super.canUse() && vexes() + 2 <= MAX_VEXES;
		}

		private int vexes() {
			return level().getEntitiesOfClass(Vex.class, getBoundingBox().inflate(32), vex -> vex.getOwner() == HighEvoker.this).size();
		}

		@Override
		protected void performSpellCasting() {
			ServerLevel level = (ServerLevel) level();
			int count = Math.min(2 + phase, MAX_VEXES - vexes());
			for (int i = 0; i < count; i++) {
				BlockPos pos = blockPosition().offset(random.nextInt(5) - 2, 3, random.nextInt(5) - 2);
				Vex vex = EntityType.VEX.create(level, EntitySpawnReason.MOB_SUMMONED);
				if (vex == null) {
					continue;
				}
				vex.snapTo(pos, 0, 0);
				vex.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.MOB_SUMMONED, null);
				vex.setOwner(HighEvoker.this);
				vex.setBoundOrigin(pos);
				vex.setLimitedLife(20 * (30 + random.nextInt(30)));
				level.addFreshEntityWithPassengers(vex);
			}
		}

		@Override
		protected int getCastingTime() {
			return 60;
		}

		@Override
		protected int getCastingInterval() {
			return 400 - phase * 50;
		}

		@Override
		protected SoundEvent getSpellPrepareSound() {
			return SoundEvents.EVOKER_PREPARE_SUMMON;
		}

		@Override
		protected IllagerSpell getSpell() {
			return IllagerSpell.SUMMON_VEX;
		}
	}
}
