package seraphicrelics;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The beam called by the Staff of the Sun. A thin ray marks the place first, so there is a moment to run away;
 * then the full beam falls, explodes and leaves a crater.
 */
public class SunBeam extends Entity {
	public static final ResourceKey<DamageType> SUNFIRE = ResourceKey.create(Registries.DAMAGE_TYPE, SeraphicRelics.id("sunfire"));

	/** Ticks between the first ray and the explosion. */
	public static final int CHARGE_TICKS = 15;
	/** Ticks the beam takes to fade after the explosion. */
	public static final int FADE_TICKS = 25;

	public static final double RADIUS = 12;
	/** Within this distance the damage is full; from here to the edge it falls to EDGE_SHARE. */
	private static final double CORE_RADIUS = 4;
	private static final double EDGE_SHARE = 0.2;
	/** Sunfire ignores enchantments; armor points alone take the damage from 14 hearts down to 8. */
	private static final float DAMAGE_UNARMORED = 28;
	private static final float DAMAGE_FULL_ARMOR = 16;
	private static final float FULL_ARMOR = 20;
	/** The one who called the beam gets off lightly: 2 hearts without armor, 1 in full armor. */
	private static final float CASTER_UNARMORED = 4;
	private static final float CASTER_FULL_ARMOR = 2;

	/** Power of the crater; TNT has 4. */
	private static final float BLAST_POWER = 9;
	/** Breaks blocks only: the beam deals its own damage, and the loot of its victims must not burn in the blast. */
	private static final ExplosionDamageCalculator BLOCKS_ONLY = new ExplosionDamageCalculator() {
		/** From here on (water, obsidian, ancient debris) blocks keep their full resistance. */
		private static final float STURDY = 100;
		private static final float SOFTENING = 0.25F;

		@Override
		public Optional<Float> getBlockExplosionResistance(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, FluidState fluid) {
			// Otherwise stone would stop the blast after a block or two.
			return super.getBlockExplosionResistance(explosion, level, pos, state, fluid)
					.map(resistance -> resistance < STURDY ? resistance * SOFTENING : resistance);
		}

		@Override
		public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
			return false;
		}

		@Override
		public float getKnockbackMultiplier(Entity entity) {
			return 0;
		}
	};

	private @Nullable Player caster;

	public SunBeam(EntityType<? extends SunBeam> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public SunBeam(Level level, Vec3 pos, Player caster) {
		this(SeraphicRelics.SUN_BEAM, level);
		this.caster = caster;
		setPos(pos);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		if (tickCount < CHARGE_TICKS) {
			HitEffects.sunCharge(level, position(), RADIUS, tickCount / (double) CHARGE_TICKS);
		} else if (tickCount == CHARGE_TICKS) {
			HitEffects.sunStrike(level, position(), RADIUS);
			explode(level);
		} else if (tickCount > CHARGE_TICKS + FADE_TICKS) {
			discard();
		}
	}

	private void explode(ServerLevel level) {
		DamageSource source = new DamageSource(
				level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SUNFIRE), this, caster);
		Vec3 center = position().add(0, 0.5, 0);
		BlockPos above = BlockPos.containing(center);
		if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
			// Struck under a low ceiling: stay out of the block.
			center = position();
		}
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(RADIUS), LivingEntity::isAlive)) {
			Vec3 way = target.getBoundingBox().getCenter().subtract(center);
			double distance = Math.sqrt(target.getBoundingBox().distanceToSqr(center));
			if (distance > RADIUS) {
				continue;
			}
			// Walls give cover, as with any explosion.
			double strength = share(distance) * ServerExplosion.getSeenPercent(center, target);
			if (strength > 0 && target.hurtServer(level, source, (float) (damage(target.getArmorValue(), target == caster) * strength))) {
				Vec3 push = way.lengthSqr() < 1.0E-4 ? Vec3.ZERO : way.normalize().scale(0.6 * strength);
				target.push(push.x, 0.25 * strength, push.z);
				target.hurtMarked = true;
			}
		}
		// After the damage, so that walls still give cover. No explosion packet: sunStrike has shown and sounded the blast.
		new ServerExplosion(level, this, source, BLOCKS_ONLY, center, BLAST_POWER, false, Explosion.BlockInteraction.DESTROY).explode();
	}

	static double share(double distance) {
		double t = Math.max(0, (distance - CORE_RADIUS) / (RADIUS - CORE_RADIUS));
		return 1 - t * (1 - EDGE_SHARE);
	}

	static float damage(int armor, boolean isCaster) {
		float unarmored = isCaster ? CASTER_UNARMORED : DAMAGE_UNARMORED;
		float fullArmor = isCaster ? CASTER_FULL_ARMOR : DAMAGE_FULL_ARMOR;
		return unarmored - (unarmored - fullArmor) * Math.min(armor, FULL_ARMOR) / FULL_ARMOR;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
