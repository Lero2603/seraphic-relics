package film;

import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.block.Rotation;
import seraphicrelics.citadel.*;

public class Film implements FabricClientGameTest {
	static int cx, cy, cz; static Rotation rot; Rig rig; ClientGameTestContext context; TestSingleplayerContext world;
	static double[] w(double x, double y, double z) {
		double[] v = switch (rot) { case NONE -> new double[]{x, z}; case CLOCKWISE_90 -> new double[]{-z, x}; case CLOCKWISE_180 -> new double[]{-x, -z}; default -> new double[]{z, -x}; };
		return new double[]{cx + .5 + v[0], cy + y, cz + .5 + v[1]};
	}
	static double[] cam(double x, double y, double z, double tx, double ty, double tz) { double[] a = w(x, y, z), b = w(tx, ty, tz); return Rig.look(a[0], a[1], a[2], b[0], b[1], b[2]); }
	void cmd(String c) { world.getServer().runCommand(c); }
	void hold(int ticks, double[] p) { for (int i = 0; i < ticks; i++) { context.runOnClient(c -> Rig.place(c, p)); context.waitTick(); } }
	void snap(String n, double[] p) { rig.size(); context.runOnClient(c -> Rig.place(c, p)); rig.frame(1, i -> { try { i.writeToFile(new java.io.File(rig.out, n + ".png")); } catch (java.io.IOException e) { throw new RuntimeException(e); } }); }

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context; String shots = System.getProperty("film.shots");
		context.runOnClient(c -> { c.options.fov().set(75); });
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("lero1"); s.setAllowCommands(true);
			s.getGameRules().set(GameRules.ADVANCE_TIME, false, null); s.getGameRules().set(GameRules.ADVANCE_WEATHER, false, null);
			s.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, null);
		}).create()) {
			this.world = world;
			context.runOnClient(c -> { c.options.simulationDistance().set(6); c.options.renderDistance().set(8); c.options.broadcastOptions(); c.options.hideGui = true; });
			rig = new Rig(context, world, System.getProperty("film.out"));
			cmd("gamemode spectator @a"); cmd("time set 1000"); cmd("gamerule send_command_feedback false"); cmd("difficulty hard");
			String at = world.getServer().computeOnServer(s -> {
				var l = s.overworld(); var h = s.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("seraphic_relics:citadel")));
				BlockPos p = l.getChunkSource().getGenerator().findNearestMapStructure(l, HolderSet.direct(h), BlockPos.ZERO, 40, false).getFirst();
				StructureStart st = l.getChunk(p).getAllStarts().get(h.value()); StructurePiece pc = st.getPieces().get(0); BoundingBox b = pc.getBoundingBox();
				cx = b.minX() + 33; cy = b.minY(); cz = b.minZ() + 33;
				try { var f = CitadelPiece.class.getDeclaredField("rotation"); f.setAccessible(true); rot = (Rotation) f.get(pc); } catch (Exception e) { throw new RuntimeException(e); }
				return cx + " " + (cy + 90) + " " + cz + " " + rot; });
			System.out.println("FILM at " + at);
			cmd("tp @a " + cx + " " + (cy + 90) + " " + cz); context.waitTicks(5); rig.ready();
			if (shots.contains("look")) {
				rig.still("ext", cam(52, 45, -80, 0, 30, 0));
				rig.still("gate", cam(4, 3, -48, 0, 9, -30));
				rig.still("terrace", cam(-20, 44, 22, 4, 44, 17));
				rig.still("hall", cam(-9, 46, 11, 2, 43, -5));
				rig.still("stairs", cam(-21.5, 2.6, 21.5, -27, 4, 26));
				for (int f = 0; f < 5; f++) rig.still("chamber" + (f + 1), cam(12, f * 8 + 6, 12, -3, f * 8 + 1, -3));
				cmd("time set 18000"); context.waitTicks(5);
				rig.still("night", cam(-55, 25, -70, 0, 32, 0));
				rig.still("terrace_night", cam(-20, 44, 22, 4, 44, 17));
			}
			// Every side room: "rooms12" takes those of the floors 1 and 2.
			for (int f = 0; f < 5; f++) if (shots.matches(".*rooms\\d*" + (f + 1) + ".*")) for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
				boolean ei = Math.abs(i) == 2, ej = Math.abs(j) == 2; if (ei == ej) continue;
				int ox = ei ? i / 2 : 0, oz = ej ? j / 2 : 0, rx = -oz, rz = ox; // out and right
				double x = i * 10, z = j * 10, y = f * 8;
				rig.still(String.format("room%d_%d%d", f + 1, i + 2, j + 2), cam(x - 3.6 * ox - 2.4 * rx, y + 4.2, z - 3.6 * oz - 2.4 * rz, x + 3 * ox + 1.2 * rx, y + 1.6, z + 3 * oz + 1.2 * rz));
			}
			if (shots.contains("fight")) {
				cmd("time set 1000"); cmd("effect give @a resistance infinite 4 true"); cmd("effect give @a regeneration infinite 9 true"); cmd("effect give @a saturation infinite 1 true");
				context.runOnClient(c -> c.options.hideGui = false);
				cmd("gamemode survival @a");
				double[][] stands = {{0, -4, 0, 4}, {8, 3, 7, 8}, {9, -9, 2, -11}, {11, 5, 11, 0}, {11, 5, 11, -1}};
				for (int f : new int[]{0, 1, 2}) { double[] s = stands[f]; double[] p = cam(s[0], f * 8 + 1 + 1.62, s[1], s[2], f * 8 + 2, s[3]);
					hold(130, p); snap("mobs" + (f + 1), p); cmd("kill @e[type=!player,type=!seraphic_relics:high_evoker,type=!item,distance=..40]"); context.waitTicks(2); }
				double[] p = cam(9, 41 + 1.62, 6, 0, 43, 0);
				hold(40, p); snap("boss_before", p);
				hurt(5);
				for (int i = 0; i < 4; i++) { chase(p, 30); snap("boss_p1_" + i, aim(p)); }
				for (int i = 0; i < 4; i++) { hurt(50); chase(p, 12); }
				for (int i = 0; i < 3; i++) { chase(p, 25); snap("boss_p2_" + i, aim(p)); }
				for (int i = 0; i < 8; i++) { chase(p, 12); hurt(50); }
				chase(p, 60); for (int i = 0; i < 3; i++) { chase(p, 20); snap("boss_p3_" + i, aim(p)); }
				for (int i = 0; i < 25; i++) { hurt(50); chase(p, 11); }
				double[] q = cam(3, 41 + 1.62, -5, 0.5, 42, -11); hold(5, q); snap("reward", q); hold(60, q); snap("reward2", q);
				System.out.println("FILM boss left " + world.getServer().computeOnServer(s -> s.overworld().getEntitiesOfClass(HighEvoker.class, new AABB(new BlockPos(cx, cy + 40, cz)).inflate(40)).size()));
			}
		}
	}
	void hurt(float d) { world.getServer().runOnServer(s -> { for (HighEvoker b : s.overworld().getEntitiesOfClass(HighEvoker.class, new AABB(new BlockPos(cx, cy + 40, cz)).inflate(40))) { b.invulnerableTime = 0; b.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(s.getPlayerList().getPlayers().get(0)), d); } }); }
	double[] aim(double[] p) { double[] r = {0}; return context.computeOnClient(c -> { for (var e : c.level.entitiesForRendering()) if (e instanceof HighEvoker) return Rig.look(p[0], p[1], p[2], e.getX(), e.getY() + 1.8, e.getZ()); return p; }); }
	void chase(double[] p, int t) { for (int i = 0; i < t; i++) hold(1, aim(p)); }
}
