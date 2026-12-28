package seraphicrelics.sky;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.BreezeWindCharge;
import net.minecraft.world.phys.EntityHitResult;

/**
 * A wind charge of the boss: it hits much harder than that of a breeze and flies past the guards.
 * Clients see an ordinary one, and so does the world after a reload.
 */
class StormCharge extends BreezeWindCharge {
	private static final float DAMAGE = 14;

	private final StormLord boss;

	StormCharge(StormLord boss) {
		super(boss, boss.level());
		this.boss = boss;
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return !boss.isFriend(entity) && super.canHitEntity(entity);
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		if (level() instanceof ServerLevel level) {
			hit.getEntity().hurtServer(level, damageSources().windCharge(this, boss), DAMAGE);
			// The hit of the ordinary charge is lost in the moment of invulnerability, only its burst is left.
			super.onHitEntity(hit);
		}
	}
}
