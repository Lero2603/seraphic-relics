package seraphicrelics;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Every player death drops the victim's head, whatever the cause and regardless of keepInventory. */
public final class HeadDrops {
	private HeadDrops() {
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer victim) {
				dropHead(victim);
			}
		});
	}

	private static void dropHead(ServerPlayer victim) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(victim.getGameProfile()));
		ItemEntity drop = victim.spawnAtLocation(victim.level(), head);
		if (drop != null) {
			// Keep the head from being destroyed by the lava, fire or explosion that killed the player.
			drop.setInvulnerable(true);
		}
	}
}
