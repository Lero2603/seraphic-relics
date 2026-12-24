package lifestealergg;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Particles and sounds of the swords' hits. Purely visual: they are sent by the server and change nothing in combat. */
public final class HitEffects {
	private static final int BLOOD = 0xD0122A;
	private static final int BRIGHT_BLOOD = 0xFF4A54;
	private static final int GOLD = 0xFFC430;
	private static final int PALE_GOLD = 0xFFF0A0;
	private static final int RUNE = 0x5CFFE2;
	private static final int VIOLET = 0xB03EF6;
	private static final int DARK_VIOLET = 0x3A1450;

	private HitEffects() {
	}

	/** A red lightning bolt splits the target, and streams of blood fly to the attacker. */
	public static void lifestealer(LivingEntity target, LivingEntity attacker) {
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 front = frontOf(target, attacker);
		Vec3 side = sideOf(target, attacker);
		double height = target.getBbHeight();
		int steps = 16;
		for (int i = 0; i <= steps; i++) {
			// Zigzag with four bends, like the vein on the blade.
			double bend = Math.abs(i % 8 - 4) / 2.0 - 1;
			Vec3 pos = front.add(side.scale(bend * 0.3)).add(0, (i / (double) steps - 0.5) * height * 1.1, 0);
			send(level, new DustParticleOptions(i % 4 == 0 ? BRIGHT_BLOOD : BLOOD, 1.1F), pos);
		}
		Vec3 heart = attacker.position().add(0, attacker.getBbHeight() * 0.65, 0);
		for (int i = 0; i < 10; i++) {
			Vec3 from = target.position().add(
					(random.nextDouble() - 0.5) * target.getBbWidth(),
					(0.3 + random.nextDouble() * 0.5) * height,
					(random.nextDouble() - 0.5) * target.getBbWidth());
			send(level, new TrailParticleOption(heart, i % 3 == 0 ? BRIGHT_BLOOD : BLOOD, 10 + random.nextInt(10)), from);
		}
		sound(level, target, SoundEvents.WARDEN_HEARTBEAT, 0.8F, 1.3F);
	}

	/** A golden crescent sweeps across the target, and rune sparks burst out of it, one more for every level of Sharpness. */
	public static void goldenReaper(LivingEntity target, LivingEntity attacker, int sharpness) {
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 front = frontOf(target, attacker);
		Vec3 side = sideOf(target, attacker);
		Vec3 back = side.cross(new Vec3(0, 1, 0));
		Vec3 slash = side.scale(random.nextBoolean() ? 0.85 : -0.85).add(0, 0.55, 0);
		double reach = 0.7 + target.getBbWidth() * 0.6;
		for (int i = -9; i <= 9; i++) {
			double t = i / 9.0;
			double bulge = 1 - t * t;
			Vec3 pos = front.add(slash.scale(t * reach)).add(back.scale(bulge * 0.35)).add(0, bulge * 0.35, 0);
			send(level, new DustParticleOptions(i % 3 == 0 ? PALE_GOLD : GOLD, (float) (0.5 + bulge)), pos);
		}
		for (int i = 0; i < 3 + sharpness; i++) {
			Vec3 away = new Vec3(random.nextGaussian(), random.nextDouble() * 1.2, random.nextGaussian()).normalize().scale(1.4);
			send(level, new TrailParticleOption(front.add(away), RUNE, 10 + random.nextInt(8)), front);
		}
		level.sendParticles(ParticleTypes.SOUL, front.x, front.y, front.z, 2, 0.2, 0.3, 0.2, 0.03);
		sound(level, target, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.6F + sharpness * 0.06F);
	}

	/** Violet decay winds around the target in black smoke. */
	public static void witherBlade(LivingEntity target) {
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}
		double radius = target.getBbWidth() * 0.5 + 0.35;
		double height = target.getBbHeight();
		double start = level.getRandom().nextDouble() * Math.PI * 2;
		int steps = 12;
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			double narrowing = radius * (1 - 0.35 * t);
			for (int strand = 0; strand < 2; strand++) {
				double angle = start + t * Math.PI * 2 + strand * Math.PI;
				Vec3 pos = target.position().add(Math.cos(angle) * narrowing, t * height * 1.05, Math.sin(angle) * narrowing);
				send(level, new DustParticleOptions(strand == 0 ? VIOLET : DARK_VIOLET, 1.1F), pos);
			}
		}
		double spread = target.getBbWidth() * 0.3;
		level.sendParticles(ParticleTypes.LARGE_SMOKE, target.getX(), target.getY(0.5), target.getZ(), 8, spread, height * 0.25, spread, 0.02);
		sound(level, target, SoundEvents.WITHER_SHOOT, 0.25F, 0.7F);
	}

	/** Middle of the target's side that faces the attacker. */
	private static Vec3 frontOf(LivingEntity target, LivingEntity attacker) {
		return target.position().add(0, target.getBbHeight() * 0.55, 0)
				.add(towards(target, attacker).scale(target.getBbWidth() * 0.5 + 0.15));
	}

	/** Horizontal direction across the attacker's view. */
	private static Vec3 sideOf(LivingEntity target, LivingEntity attacker) {
		return towards(target, attacker).cross(new Vec3(0, 1, 0));
	}

	private static Vec3 towards(LivingEntity target, LivingEntity attacker) {
		Vec3 way = attacker.position().subtract(target.position()).multiply(1, 0, 1);
		return way.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : way.normalize();
	}

	private static void send(ServerLevel level, ParticleOptions particle, Vec3 pos) {
		level.sendParticles(particle, pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
	}

	private static void sound(ServerLevel level, LivingEntity target, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, target.getX(), target.getY(0.5), target.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
