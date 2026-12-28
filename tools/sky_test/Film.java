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
import seraphicrelics.sky.*;

/** Pictures of the sky sanctuary. Coordinates are those of the plan in SkyPiece.Part: the arena is the middle, y 0 is the ground. */
public class Film implements FabricClientGameTest {
	static int cx, cy, cz; static Rotation rot; Rig rig; ClientGameTestContext context; TestSingleplayerContext world;
	static final int[][] ISLES = {{-52, 40, 52}, {0, 50, 52}, {52, 60, 52}, {52, 70, 0}, {52, 80, -52}, {0, 90, -52}, {0, 102, 0}};
	static final String[] NAMES = {"garden", "baths", "foundry", "observatory", "altar", "gate", "arena"};
	/** Sides with pavilions: x and z of every direction. */
	static final int[][][] SIDES = {{{-1, 0}, {0, 1}}, {{0, 1}, {0, -1}}, {{0, 1}, {1, 0}}, {{1, 0}, {-1, 0}}, {{1, 0}, {0, -1}}};
	static double[] w(double x, double y, double z) {
		double[] v = switch (rot) { case NONE -> new double[]{x, z}; case CLOCKWISE_90 -> new double[]{-z, x}; case CLOCKWISE_180 -> new double[]{-x, -z}; default -> new double[]{z, -x}; };
		return new double[]{cx + .5 + v[0], cy + y, cz + .5 + v[1]};
	}
	static double[] cam(double x, double y, double z, double tx, double ty, double tz) { double[] a = w(x, y, z), b = w(tx, ty, tz); return Rig.look(a[0], a[1], a[2], b[0], b[1], b[2]); }
	static double[] at(int i, double x, double y, double z, double tx, double ty, double tz) { int[] o = ISLES[i]; return cam(o[0] + x, o[1] + y, o[2] + z, o[0] + tx, o[1] + ty, o[2] + tz); }
	void cmd(String c) { world.getServer().runCommand(c); }
	void hold(int ticks, double[] p) { for (int i = 0; i < ticks; i++) { context.runOnClient(c -> Rig.place(c, p)); context.waitTick(); } }
	void snap(String n, double[] p) { rig.size(); context.runOnClient(c -> Rig.place(c, p)); rig.frame(1, i -> { try { i.writeToFile(new java.io.File(rig.out, n + ".png")); } catch (java.io.IOException e) { throw new RuntimeException(e); } }); }
	void go(double[] p) { cmd(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f", p[0], p[1], p[2])); context.waitTicks(3); }
	void still(String n, double[] p) { go(p); rig.still(n, p); }

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context; String shots = System.getProperty("film.shots");
		context.runOnClient(c -> { c.options.fov().set(75); });
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed(System.getProperty("film.seed", "lero1")); s.setAllowCommands(true);
			s.getGameRules().set(GameRules.ADVANCE_TIME, false, null); s.getGameRules().set(GameRules.ADVANCE_WEATHER, false, null);
			s.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, null);
		}).create()) {
			this.world = world;
			int far = shots.contains("ext") ? 16 : 8;
			context.runOnClient(c -> { c.options.simulationDistance().set(6); c.options.renderDistance().set(far); c.options.broadcastOptions(); c.options.hideGui = true; });
			rig = new Rig(context, world, System.getProperty("film.out"));
			cmd("gamemode spectator @a"); cmd("time set 1000"); cmd("gamerule send_command_feedback false"); cmd("difficulty hard");
			String at = world.getServer().computeOnServer(s -> {
				var l = s.overworld(); var h = s.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(Sky.SANCTUARY);
				var found = l.getChunkSource().getGenerator().findNearestMapStructure(l, HolderSet.direct(h), BlockPos.ZERO, 60, false).getFirst();
				StructureStart st = l.getChunk(found).getAllStarts().get(h.value()); BlockPos[] mid = new BlockPos[8]; int n = 0;
				for (StructurePiece pc : st.getPieces()) try {
					var f = seraphicrelics.structure.BuiltPiece.class.getDeclaredField("rotation"); f.setAccessible(true); rot = (Rotation) f.get(pc);
					var pf = SkyPiece.class.getDeclaredField("part"); pf.setAccessible(true); mid[((Enum<?>) pf.get(pc)).ordinal()] = pc.getBoundingBox().getCenter();
				} catch (Exception e) { throw new RuntimeException(e); }
				BoundingBox foot = st.getPieces().get(0).getBoundingBox();
				cx = mid[7].getX(); cz = mid[7].getZ(); cy = foot.minY();
				return cx + " " + cy + " " + cz + " " + rot; });
			System.out.println("FILM at " + at);
			go(cam(0, 120, 0, 0, 102, 0)); rig.ready();
			if (shots.contains("ext")) {
				still("ext1", cam(-120, 70, 120, 0, 65, 0));
				still("ext2", cam(125, 95, 110, 0, 70, 0));
				still("ext3", cam(70, 170, -120, 0, 75, 0));
				still("ext_ground", cam(-125, 4, 85, -30, 55, 30));
				still("foot", cam(-74, 3, 58, -90, 5, 52));
				still("spiral", cam(-86.5, 10, 48.5, -90, 8, 55));
				still("landing", cam(-97, 46, 46, -80, 41, 54));
				cmd("time set 18000"); context.waitTicks(5);
				still("ext_night", cam(-110, 60, 110, 0, 65, 0));
				still("arena_night", at(6, -13, 7, -13, 3, 2, 3));
				cmd("time set 1000");
			}
			if (shots.contains("isles")) for (int i = 0; i < 7; i++) {
				still(NAMES[i], at(i, -20, 13, -20, 0, 1, 0));
				if (!shots.contains("quick")) still(NAMES[i] + "_eye", at(i, 4.5, 2.7, -11.5, -1, 2.5, 3));
			}
			if (shots.contains("rooms")) for (int i = 0; i < 5; i++) for (int s = 0; s < 2; s++) for (int r = -11; r <= 11; r += 22) {
				int ox = SIDES[i][s][0], oz = SIDES[i][s][1], px = 27 * ox - r * oz, pz = 27 * oz + r * ox;
				still(NAMES[i] + "_room" + s + (r < 0 ? "a" : "b"), at(i, px - 7.5 * ox + 1.5 * oz, 5, pz - 7.5 * oz + 1.5 * ox, px + 2 * ox, 1.8, pz + 2 * oz));
			}
			if (shots.contains("mobs") || shots.contains("boss")) {
				cmd("effect give @a resistance infinite 4 true"); cmd("effect give @a regeneration infinite 9 true"); cmd("effect give @a saturation infinite 1 true");
				context.runOnClient(c -> c.options.hideGui = false);
				if (shots.contains("mobs")) for (int i = 0; i < 6; i++) {
					double[] p = at(i, i == 5 ? 0 : 4, 1 + 1.62, i == 5 ? 4 : 4, i == 5 ? 0 : -8, 2, -8);
					go(p); rig.ready(); cmd("gamemode survival @a"); hold(130, p); snap("mobs_" + NAMES[i], p);
					String mobs = world.getServer().computeOnServer(s -> { Map<String, Integer> m = new TreeMap<>(); for (var e : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(BlockPos.containing(p[0], p[1], p[2])).inflate(30))) m.merge(e.getType().toShortString(), 1, Integer::sum); return m.toString(); });
					System.out.println("FILM mobs " + NAMES[i] + " " + mobs);
					cmd("gamemode spectator @a"); cmd("kill @e[type=!player,type=!seraphic_relics:storm_lord,type=!item,distance=..45]"); context.waitTicks(2);
				}
				if (!shots.contains("boss")) return;
				double[] p = at(6, 9, 1 + 1.62, 6, 0, 3, 0);
				go(p); rig.ready(); cmd("gamemode survival @a");
				hold(40, p); snap("boss_before", p);
				hurt(5);
				boolean late = shots.contains("late"); if (!late) for (int i = 0; i < 12; i++) { chase(p, 13); snap("boss_p1_" + (char) ('a' + i), aim(p)); }
				for (int i = 0; i < 5; i++) { hurt(50); chase(p, 12); }
				if (!late) for (int i = 0; i < 12; i++) { chase(p, 13); snap("boss_p2_" + (char) ('a' + i), aim(p)); }
				for (int i = 0; i < 8; i++) { chase(p, 12); hurt(50); if (!late && i == 5) return; }
				for (int i = 0; i < 12; i++) { chase(p, 13); snap("boss_p3_" + (char) ('a' + i), aim(p)); }
				for (int i = 0; i < 25; i++) { hurt(50); chase(p, 11); }
				double[] q = at(6, 3, 1 + 1.62, 6, 0.5, 2, 12); hold(5, q); snap("reward", q); hold(60, q); snap("reward2", q);
				System.out.println("FILM boss left " + world.getServer().computeOnServer(s -> bosses(s).size()));
			}
		}
	}
	static List<StormLord> bosses(net.minecraft.server.MinecraftServer s) { return s.overworld().getEntitiesOfClass(StormLord.class, new AABB(new BlockPos(cx, cy + 102, cz)).inflate(40)); }
	void hurt(float d) { world.getServer().runOnServer(s -> { for (StormLord b : bosses(s)) { b.invulnerableTime = 0; b.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(s.getPlayerList().getPlayers().get(0)), d); } }); }
	double[] aim(double[] p) { return context.computeOnClient(c -> { for (var e : c.level.entitiesForRendering()) if (e instanceof StormLord) return Rig.look(p[0], p[1], p[2], e.getX(), e.getY() + 1.8, e.getZ()); return p; }); }
	void chase(double[] p, int t) { for (int i = 0; i < t; i++) hold(1, aim(p)); }
}
