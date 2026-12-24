package lifestealergg;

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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The beam called by the Staff of the Sun. A thin ray marks the place first, so there is a moment to run away;
 * then the full beam falls and explodes. Blocks stay intact.
 */
public class SunBeam extends Entity {
	public static final ResourceKey<DamageType> SUNFIRE = ResourceKey.create(Registries.DAMAGE_TYPE, Lifestealer.id("sunfire"));

	/** Ticks between the first ray and the explosion. */
	public static final int CHARGE_TICKS = 15;
	/** Ticks the beam takes to fade after the explosion. */
	public static final int FADE_TICKS = 25;

	public static final double RADIUS = 8;
	/** Within this distance the damage is full; from here to the edge it falls to EDGE_SHARE. */
	private static final double CORE_RADIUS = 2.5;
	private static final double EDGE_SHARE = 0.2;
	/** Sunfire ignores enchantments; armor points alone take the damage from 9 hearts down to 5. */
	private static final float DAMAGE_UNARMORED = 18;
	private static final float DAMAGE_FULL_ARMOR = 10;
	private static final float FULL_ARMOR = 20;

	private @Nullable Player caster;

	public SunBeam(EntityType<? extends SunBeam> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public SunBeam(Level level, Vec3 pos, Player caster) {
		this(Lifestealer.SUN_BEAM, level);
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
			if (strength > 0 && target.hurtServer(level, source, (float) (damage(target.getArmorValue()) * strength))) {
				Vec3 push = way.lengthSqr() < 1.0E-4 ? Vec3.ZERO : way.normalize().scale(0.6 * strength);
				target.push(push.x, 0.25 * strength, push.z);
				target.hurtMarked = true;
			}
		}
	}

	static double share(double distance) {
		double t = Math.max(0, (distance - CORE_RADIUS) / (RADIUS - CORE_RADIUS));
		return 1 - t * (1 - EDGE_SHARE);
	}

	static float damage(int armor) {
		return DAMAGE_UNARMORED - (DAMAGE_UNARMORED - DAMAGE_FULL_ARMOR) * Math.min(armor, FULL_ARMOR) / FULL_ARMOR;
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
