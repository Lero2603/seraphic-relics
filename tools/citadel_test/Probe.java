package seraphicrelics.citadel;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.phys.*;

public class Probe implements ModInitializer {
	static final String MODE = System.getProperty("probe", "none");
	static void log(String s, Object... a) { System.out.println("PROBE " + String.format(Locale.ROOT, s, a)); }
	static BoundingBox box; static ServerLevel level; static int t = 0; static ServerPlayer player;
	static BlockPos local(int x, int y, int z) { return new BlockPos(box.minX() + CitadelPiece.RADIUS + x, box.minY() + y, box.minZ() + CitadelPiece.RADIUS + z); }

	public void onInitialize() {
		if (MODE.equals("none")) return;
		ServerLifecycleEvents.SERVER_STARTED.register(s -> { try { start(s); } catch (Throwable e) { e.printStackTrace(); log("FAIL %s", e); s.halt(false); } });
		ServerTickEvents.END_SERVER_TICK.register(s -> { try { if (box != null) tick(s); } catch (Throwable e) { e.printStackTrace(); log("FAIL %s", e); box = null; s.halt(false); } });
	}

	static void start(MinecraftServer s) throws Exception {
		level = s.overworld();
		Holder<Structure> h = s.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("seraphic_relics:citadel")));
		BlockPos at;
		if (MODE.equals("locate")) {
			var d = new ArrayList<Integer>();
			for (int i = 0; i < 9; i++) { int ox = (i % 3 - 1) * 20000, oz = (i / 3 - 1) * 20000; long t1 = System.currentTimeMillis();
				var r = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(h), new BlockPos(ox, 64, oz), 40, false);
				d.add(r == null ? -1 : (int) Math.hypot(r.getFirst().getX() - ox, r.getFirst().getZ() - oz)); log("%d in %d ms", d.get(i), System.currentTimeMillis() - t1); }
			log("distances %s", d.stream().sorted().toList()); s.halt(false); return;
		}
		if (MODE.equals("world")) {
			long t0 = System.currentTimeMillis();
			at = null;
			for (int[] o : new int[][]{{0, 0}}) {
				var r = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(h), new BlockPos(o[0], 64, o[1]), 40, false);
				log("locate from %d,%d: %s dist %s", o[0], o[1], r == null ? null : r.getFirst(), r == null ? -1 : (int) Math.hypot(r.getFirst().getX() - o[0], r.getFirst().getZ() - o[1]));
				if (at == null && r != null) at = r.getFirst();
			}
			log("locate took %d ms", System.currentTimeMillis() - t0);
		} else {
			at = BlockPos.ZERO;
			for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) { level.setChunkForced(x, z, true); level.getChunk(x, z); }
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "place structure seraphic_relics:citadel 0 " + level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, 0, 0) + " 0");
		}
		ChunkPos c = new ChunkPos(at);
		long t0 = System.currentTimeMillis();
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) { level.setChunkForced(c.x + x, c.z + z, true); level.getChunk(c.x + x, c.z + z); }
		log("chunks took %d ms", System.currentTimeMillis() - t0);
		for (int x = -3; x <= 3 && box == null; x++) for (int z = -3; z <= 3 && box == null; z++)
			for (var e : level.getChunk(c.x + x, c.z + z).getAllStarts().entrySet()) if (e.getKey() == h.value() && e.getValue().isValid()) box = e.getValue().getPieces().get(0).getBoundingBox();
		if (box == null) { // placed by command: find the boss
			box = new BoundingBox(8 - CitadelPiece.RADIUS, 0, 8 - CitadelPiece.RADIUS, 8 + CitadelPiece.RADIUS, CitadelPiece.HEIGHT, 8 + CitadelPiece.RADIUS);
			int y = level.getMinY(); while (!Set.of(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.ANDESITE).contains(level.getBlockState(new BlockPos(8, y, 8)).getBlock())) y++;
			box = new BoundingBox(8 - CitadelPiece.RADIUS, y, 8 - CitadelPiece.RADIUS, 8 + CitadelPiece.RADIUS, y + CitadelPiece.HEIGHT, 8 + CitadelPiece.RADIUS);
		}
		log("box %s biome %s", box, level.getBiome(local(0, 0, 0)).unwrapKey().get().identifier());
		
	}

	static void survey() {
		Map<Integer, List<String>> loot = new TreeMap<>(); int spawners = 0, bars = 0, loose = 0;
		for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockEntity be = level.getBlockEntity(p);
			int f = (p.getY() - box.minY()) / 8;
			if (be instanceof RandomizableContainerBlockEntity ch) {
				if (ch.getLootTable() == null) continue; String n = ch.getLootTable() + ""; n = n.substring(n.lastIndexOf('/') + 1, n.length() - 1);
				boolean barrel = be instanceof BarrelBlockEntity; boolean blocked = !barrel && ChestBlock.isChestBlockedAt(level, p);
				ch.unpackLootTable(null);
				var items = IntStream.range(0, 27).mapToObj(ch::getItem).filter(i -> !i.isEmpty()).map(i -> i.getCount() + "x" + BuiltInRegistries.ITEM.getKey(i.getItem()).getPath()).toList();
				loot.computeIfAbsent(f, k -> new ArrayList<>()).add(n + (blocked ? " BLOCKED" : "") + " " + ch.getDisplayName().getString() + " " + (barrel ? "barrel" : level.getBlockState(p).getValue(ChestBlock.TYPE)) + " " + items);
			}
			if (be instanceof TrialSpawnerBlockEntity ts) { spawners++; if (ts.getTrialSpawner().normalConfig().spawnPotentialsDefinition().isEmpty() || ts.getTrialSpawner().ominousConfig().spawnPotentialsDefinition().isEmpty()) log("FAIL empty spawner %s", p); }
			if (level.getBlockState(p).is(Blocks.IRON_BARS)) { bars++; if (level.getBlockState(p).getValues().toString().matches(".*true.*")) loose++; }
		}
		loot.forEach((f, l) -> { for (String i : l) if (i.contains("BLOCKED")) log("FAIL %s", i); Map<String,Integer> k = new TreeMap<>(); for (String i : l) k.merge(i.split(" ")[0] + (i.contains("barrel ") ? " barrel" : ""), 1, Integer::sum); log("floor %d chests %d %s", f + 1, l.size(), k); });
		log("natural monsters inside: %s, outside: %s", level.getChunkSource().getGenerator().getMobsAt(level.getBiome(local(0, 3, 0)), level.structureManager(), MobCategory.MONSTER, local(0, 3, 0)).unwrap().size(), level.getChunkSource().getGenerator().getMobsAt(level.getBiome(local(0, 3, 0)), level.structureManager(), MobCategory.MONSTER, local(45, 3, 0)).unwrap().size());
		log("spawners %d, bars %d joined %d, bosses %d", spawners, bars, loose, level.getEntitiesOfClass(HighEvoker.class, AABB.of(box)).size());
		walk();
	}

	/** Refills all chests of this citadel many times: what does a full clear give? */
	static void loot() {
		Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>, Integer> tables = new HashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) if (level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity c && c.getLootTable() != null) tables.merge(c.getLootTable(), 1, Integer::sum);
		tables.put(Citadel.loot("chests/citadel/boss"), 1); tables.put(Citadel.loot("chests/citadel/boss_relics"), 1);
		int runs = 400; var rnd = net.minecraft.util.RandomSource.create(5);
		try (PrintWriter w = new PrintWriter("loot.txt", "UTF-8")) { for (int r = 0; r < runs; r++) { Map<String, Integer> got = new TreeMap<>(); got.put("totem_of_undying", 1);
			for (var e : tables.entrySet()) for (int i = 0; i < e.getValue(); i++) { var c = new net.minecraft.world.SimpleContainer(27);
				var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.ZERO).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
				level.getServer().reloadableRegistries().getLootTable(e.getKey()).getRandomItems(params, rnd.nextLong(), s -> { String n = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(); if (n.equals("book") || n.equals("enchanted_book")) n = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentsForCrafting(s).isEmpty() ? "book" : "enchanted_book"; got.merge(n, s.getCount(), Integer::sum); }); }
			w.println(got); } } catch (IOException e) { throw new RuntimeException(e); }
		log("loot tables %d, containers %d", tables.size(), tables.values().stream().mapToInt(i -> i).sum());
	}

	static double top(BlockPos p) { var s = level.getBlockState(p).getCollisionShape(level, p); return s.isEmpty() ? -1 : s.max(Direction.Axis.Y); }
	static boolean fits(double x, double y, double z) { return level.noCollision(new AABB(x - .3, y + .001, z - .3, x + .3, y + 1.8, z + .3)) && !level.containsAnyLiquid(new AABB(x - .3, y - .1, z - .3, x + .3, y + 1.8, z + .3)); }
	/** Breadth-first walk of a player from the gate; jumps up to 1.2 blocks. */
	static void walk() {
		BlockPos gate = null; HighEvoker boss = level.getEntitiesOfClass(HighEvoker.class, AABB.of(box)).get(0);
		for (int[] d : new int[][]{{0, -31}, {31, 0}, {0, 31}, {-31, 0}}) { BlockPos p = local(d[0], 1, d[1]); if (level.getBlockState(p).isAir() && level.getBlockState(p.below()).is(Blocks.POLISHED_DEEPSLATE)) gate = p; }
		log("gate %s", gate);
		record N(int x, int z, double y) {}
		N s = new N(gate.getX(), gate.getZ(), gate.getY());
		Map<N, Integer> seen = new HashMap<>(); ArrayDeque<N> q = new ArrayDeque<>(); seen.put(s, 0); q.add(s);
		Map<Integer, Integer> first = new TreeMap<>(); double jumps = 0;
		while (!q.isEmpty()) { N n = q.poll();
			int f = (int) Math.floor((n.y - box.minY() - 1) / 8); if ((n.y - box.minY() - 1) % 8 == 0) first.putIfAbsent(f + 1, seen.get(n));
			for (Direction d : Direction.Plane.HORIZONTAL) { int x = n.x + d.getStepX(), z = n.z + d.getStepZ();
				if (Math.abs(x - gate.getX()) > 90) continue; if (!box.isInside(new BlockPos(x, box.minY(), z))) continue;
				for (int by = (int) Math.floor(n.y) + 1; by >= n.y - 3; by--) { double tp = top(new BlockPos(x, by, z)); if (tp < 0) continue; double y = by + tp;
					if (y - n.y > 1.2) continue;
					if (fits(x + .5, y, z + .5) && fits(n.x + .5, Math.max(y, n.y), n.z + .5) && (y >= n.y || fits(x + .5, n.y, z + .5))) { N m = new N(x, z, y); if (seen.putIfAbsent(m, seen.get(n) + 1) == null) q.add(m); }
					break; } } }
		log("steps from the gate to each floor: %s", first);
		int rooms = 0; for (int f = 0; f < 5; f++) for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) { if (Math.max(Math.abs(i), Math.abs(j)) < 2) continue; BlockPos c = local(i * 10, f * 8 + 1, j * 10); if (seen.keySet().stream().anyMatch(n -> Math.abs(n.x - c.getX()) <= 2 && Math.abs(n.z - c.getZ()) <= 2 && Math.abs(n.y - c.getY()) < .3)) rooms++; else log("FAIL closed room %d %d floor %d", i, j, f + 1); } log("ring cells reached %d of 80", rooms);
		int chests = 0, near = 0;
		for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) if (level.getBlockState(p).is(Blocks.CHEST) || level.getBlockEntity(p) instanceof BarrelBlockEntity bb && !bb.isEmpty()) { chests++; BlockPos q0 = p.immutable();
			if (seen.keySet().stream().anyMatch(n -> Math.abs(n.x - q0.getX()) + Math.abs(n.z - q0.getZ()) <= 2 && Math.abs(n.y - q0.getY()) <= 2)) near++; else log("FAIL unreachable chest %s", q0); }
		BlockPos b = boss.blockPosition(); log("chests %d reachable %d; boss reachable %s", chests, near, seen.keySet().stream().anyMatch(n -> n.x == b.getX() && n.z == b.getZ() && Math.abs(n.y - b.getY()) < 1));
	}

	static void dump() throws Exception {
		int m = 14; List<String> pal = new ArrayList<>(); Map<String, Integer> idx = new HashMap<>();
		int sx = 2 * CitadelPiece.RADIUS + 1 + 2 * m, y0 = box.minY() - 12, h = 96;
		try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(Path.of("dump.bin"))))) {
			for (int y = 0; y < h; y++) for (int z = 0; z < sx; z++) for (int x = 0; x < sx; x++) {
				String n = level.getBlockState(new BlockPos(box.minX() - m + x, y0 + y, box.minZ() - m + z)).toString();
				o.writeShort(idx.computeIfAbsent(n, k -> { pal.add(k); return pal.size() - 1; })); } }
		Files.write(Path.of("palette.txt"), pal); Files.writeString(Path.of("dump.txt"), sx + " " + h);
		log("dumped %d states", pal.size());
	}

	static ServerPlayer join(MinecraftServer s, Vec3 p) {
		var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "probe"), false);
		ServerPlayer pl = new ServerPlayer(s, level, cookie.gameProfile(), cookie.clientInformation());
		Connection c = new Connection(PacketFlow.SERVERBOUND); new EmbeddedChannel(c);
		s.getPlayerList().placeNewPlayer(c, pl, cookie);
		pl.setGameMode(GameType.SURVIVAL); pl.teleportTo(p.x, p.y, p.z);
		pl.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000); pl.setHealth(1000);
		return pl;
	}

	static Map<UUID, int[]> keys = new HashMap<>();
	static BlockPos sp, control; static int spawned, before; static Set<UUID> wave = new HashSet<>();
	static TrialSpawnerBlockEntity at(BlockPos p) { return (TrialSpawnerBlockEntity) level.getBlockEntity(p); }
	static String state(BlockPos p) { return at(p).getState().getSerializedName(); }
	static void check(boolean ok, String what) { log("%s %s", ok ? "ok" : "FAIL", what); }
	static void later() { var d = (net.minecraft.world.level.storage.ServerLevelData) level.getLevelData(); d.setGameTime(d.getGameTime() + 100000); }
	static net.minecraft.nbt.CompoundTag data(BlockPos p) { return at(p).saveWithFullMetadata(level.registryAccess()); }
	static void reload(BlockPos p, net.minecraft.nbt.CompoundTag tag) { var s = level.getBlockState(p); level.removeBlockEntity(p); level.setBlockEntity(BlockEntity.loadStatic(p, s, tag, level.registryAccess())); }

	/** A defeated spawner stays defeated; the control is a spawner of the trial chambers, which must keep the vanilla behaviour. */
	static void respawn(MinecraftServer s) {
		if (t == 20) {
			sp = BlockPos.betweenClosedStream(box.minX(), box.minY() + 1, box.minZ(), box.maxX(), box.minY() + 1, box.maxZ()).filter(p -> level.getBlockState(p).is(Blocks.TRIAL_SPAWNER)).map(BlockPos::immutable).findFirst().get();
			player = join(s, Vec3.atBottomCenterOf(sp.east())); control = new BlockPos(sp.getX(), box.maxY() + 30, sp.getZ());
			level.setBlockAndUpdate(control, Blocks.TRIAL_SPAWNER.defaultBlockState());
			var tag = new net.minecraft.nbt.CompoundTag(); tag.putString("normal_config", "minecraft:trial_chamber/melee/zombie/normal"); tag.putString("ominous_config", "minecraft:trial_chamber/melee/zombie/ominous");
			at(control).loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), tag));
		}
		if (t < 20) return;
		player.setHealth(1000);
		var mine = data(sp).read("current_mobs", UUIDUtil.CODEC_SET).orElse(Set.of()); wave.addAll(mine);
		for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(sp).inflate(8), m -> !(m instanceof HighEvoker))) { if (!mine.contains(m.getUUID()) && !wave.contains(m.getUUID()) && known.add(m.getUUID())) log("not from this spawner: %s at t %d", m.getType().toShortString(), t); if (m.tickCount > 20 && floor != 1) m.kill(level); }
		int total = data(sp).getIntOr("total_mobs_spawned", 0);
		// The player dies in the middle of the wave and comes back much later.
		if (floor == 0 && total >= 2) { floor = 1; before = total; player.teleportTo(sp.getX() + .5, box.maxY() + 60, sp.getZ() + .5); player.setNoGravity(true); player.setGameMode(GameType.SPECTATOR); later(); reload(sp, data(sp)); fangs = t; log("left the wave at %d mobs, state %s", total, state(sp)); }
		if (floor == 1 && t == fangs + 200) { check(total >= before, "unfinished wave keeps its progress: " + before + " -> " + total + ", " + state(sp)); player.setGameMode(GameType.SURVIVAL); player.setNoGravity(false); player.teleportTo(sp.getX() + 1.5, sp.getY(), sp.getZ() + .5); floor = 2; }
		if (floor == 2 && state(sp).equals("cooldown")) { floor = 3; fangs = t; spawned = data(sp).getIntOr("total_mobs_spawned", -1); before = wave.size(); log("defeated after %d mobs", before);
			level.setBlockAndUpdate(control, level.getBlockState(control).setValue(TrialSpawnerBlock.STATE, net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState.COOLDOWN)); later(); }
		if (floor == 3 && t == fangs + 200) { check(state(sp).equals("cooldown") && wave.size() == before, "after the cooldown: " + state(sp) + ", mobs " + wave.size()); check(!state(control).equals("cooldown"), "control after the cooldown: " + state(control));
			level.setBlockAndUpdate(control, level.getBlockState(control).setValue(TrialSpawnerBlock.STATE, net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState.COOLDOWN));
			player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.TRIAL_OMEN, 100000)); }
		if (floor == 3 && t == fangs + 400) { check(state(sp).equals("cooldown") && wave.size() == before, "with Trial Omen: " + state(sp) + ", mobs " + wave.size()); reload(sp, data(sp)); }
		if (floor == 3 && t == fangs + 600) { check(state(sp).equals("cooldown") && wave.size() == before, "after a reload: " + state(sp) + ", mobs " + wave.size()); log("DONE"); s.halt(false); }
		if (t > 6000) { log("FAIL stuck at step %d, state %s, mobs %d", floor, state(sp), total); s.halt(false); }
	}

	static HighEvoker boss; static LivingEntity target; static int floor = 0; static Map<String, int[]> stats = new TreeMap<>(); static Set<UUID> known = new HashSet<>();
	static int fangs, vexes, guards, blinks; static Vec3 last; static float lost; static Set<Integer> seenIds = new HashSet<>(); static List<ServerPlayer> all = new ArrayList<>();
	static ServerBossEvent bar(HighEvoker b) throws Exception { var f = HighEvoker.class.getDeclaredField("bossBar"); f.setAccessible(true); return (ServerBossEvent) f.get(b); }

	static void tick(MinecraftServer s) throws Exception {
		t++;
		if (MODE.equals("world")) { if (t == 30) { loot(); survey(); dump(); } if (t == 40) { log("DONE"); s.halt(false); } return; }
		if (t == 1) { s.setDifficulty(Difficulty.HARD, true); s.tickRateManager().setTickRate(200); }
		if (MODE.equals("respawn")) { respawn(s); return; }
		if (MODE.equals("misc")) {
			if (t == 20) {
				boss = level.getEntitiesOfClass(HighEvoker.class, AABB.of(box)).get(0);
				var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess()); boss.saveWithoutId(out); var tag = out.buildResult();
				HighEvoker copy = Citadel.BOSS.create(level, EntitySpawnReason.LOAD); copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), tag));
				log("reloaded home %s same %s, treasure %s, facing %s, size %.2f hp %.0f", copy.getHomePosition(), copy.getHomePosition().equals(boss.getHomePosition()), tag.get("treasure"), tag.get("treasure_facing"), copy.getBbHeight(), copy.getHealth());
				var piece = new CitadelPiece(local(0, 0, 0), Rotation.CLOCKWISE_90, 77L); var pt = piece.createTag(null); log("piece round trip %s", new CitadelPiece(pt).createTag(null).equals(pt));
				var golem = EntityType.IRON_GOLEM.create(level, EntitySpawnReason.COMMAND); golem.setNoAi(true); var at = boss.position().add(6, 0, 0); golem.snapTo(at.x, at.y, at.z); level.addFreshEntity(golem); boss.setNoAi(true);
				level.addFreshEntity(new net.minecraft.world.entity.projectile.EvokerFangs(level, at.x, at.y, at.z, 0, 0, boss)); target = golem; }
			if (t == 50) { log("golem hp after boss fangs %.0f of 100", target.getHealth()); target.discard(); boss.setNoAi(false); player = join(s, boss.position().add(7, 0, 0)); }
			if (t == 60) { for (int i = 0; i < 1; i++) boss.hurtServer(level, level.damageSources().playerAttack(player), 40); log("hp after hit %.0f bar %d", boss.getHealth(), bar(boss).getPlayers().size()); }
			if (t == 70) { player.teleportTo(300, 100, 300); player.setNoGravity(true); }
			if (t == 120) log("ran away: bar %d hp %.0f", bar(boss).getPlayers().size(), boss.getHealth());
			if (t == 520) { log("forgotten: hp %.0f of 500, at home %s", boss.getHealth(), boss.isWithinHome(boss.blockPosition())); log("DONE"); s.halt(false); }
			return;
		}
		if (MODE.equals("mobs")) {
			// one player in the middle of the way between the spawners, floor after floor
			int per = 500;
			if (t % per == 20) { floor++; if (floor > 5) { stats.forEach((k, v) -> log("%s: %d mobs, avg armor pieces %.2f, with any armor %d, max health %d, avg hits of 7 to kill %.1f", k, v[0], v[1] / (double) v[0], v[2], v[3], v[4] / (double) Math.max(1, v[5]))); log("DONE"); s.halt(false); return; }
				if (player == null) player = join(s, Vec3.ZERO); }
			if (floor == 0) return;
			var spots = BlockPos.betweenClosedStream(box.minX(), box.minY() + floor * 8 - 7, box.minZ(), box.maxX(), box.minY() + floor * 8 - 7, box.maxZ()).filter(p -> level.getBlockState(p).is(Blocks.TRIAL_SPAWNER)).map(BlockPos::immutable).toList();
			BlockPos sp = spots.get((t / 12) % spots.size());
			player.teleportTo(sp.getX() + 1.5, sp.getY(), sp.getZ() + .5); player.setHealth(1000); player.setDeltaMovement(Vec3.ZERO);
			for (Mob m : level.getEntitiesOfClass(Mob.class, AABB.of(box), m -> !(m instanceof HighEvoker))) if (known.add(m.getUUID())) {
				if (m instanceof Vex) continue;
				int a = 0; for (EquipmentSlot e : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) if (!m.getItemBySlot(e).isEmpty()) a++;
				int[] v = stats.computeIfAbsent("floor " + floor + " " + m.getType().toShortString() + " " + BuiltInRegistries.ITEM.getKey(m.getMainHandItem().getItem()).getPath().replaceAll("^(stone|iron|diamond|netherite)_", ""), k -> new int[6]); keys.put(m.getUUID(), v);
				v[0]++; v[1] += a; if (a > 0) v[2]++; v[3] = Math.max(v[3], (int) m.getMaxHealth());
			} else if (m.tickCount > 60 && m.isAlive()) { m.setHealth(m.getMaxHealth()); int n = 0; while (m.isAlive() && n < 500) { m.invulnerableTime = 0; m.hurtServer(level, level.damageSources().playerAttack(player), 7); n++; }
				int[] v = keys.get(m.getUUID()); if (v != null) { v[4] += n; v[5]++; } }
			if (t % per == 0) log("floor %d spawner states %s", floor, spots.stream().map(p -> level.getBlockState(p).getValue(TrialSpawnerBlock.STATE).toString()).toList());
			return;
		}
		// boss
		if (t == 20) { boss = level.getEntitiesOfClass(HighEvoker.class, AABB.of(box)).get(0); log("boss at %s hp %.0f size %.2fx%.2f", boss.position(), boss.getHealth(), boss.getBbWidth(), boss.getBbHeight());
			player = join(s, boss.position().add(7, 0, 2)); last = boss.position(); lost = 0; }
		if (t < 20) return;
		if (t == 40) log("size %.2fx%.2f scale %.2f ticks %d", boss.getBbWidth(), boss.getBbHeight(), boss.getScale(), boss.tickCount);
		if (t == 40) log("bar before the first hit: %d players", bar(boss).getPlayers().size());
		if (t == 41) { boss.hurtServer(level, level.damageSources().playerAttack(player), 10000); log("after a hit of 10000: hp %.0f, bar players %d, progress %.2f", boss.getHealth(), bar(boss).getPlayers().size(), boss.getHealth() / 500); }
		if (player.getHealth() < 1000) { lost += 1000 - player.getHealth(); player.setHealth(1000); }
		for (Entity e : level.getAllEntities()) if (seenIds.add(e.getId())) { if (e instanceof net.minecraft.world.entity.projectile.EvokerFangs) fangs++; if (e instanceof Vex) vexes++; if (e.getTags().contains("seraphic_relics.citadel_guard")) guards++; }
		if (boss.isAlive()) { if (boss.position().distanceTo(last) > 4) blinks++; last = boss.position(); if (!boss.isWithinHome(boss.blockPosition())) log("left the hall at %s", boss.position()); }
		int interval = 30;
		if (t > 60 && t % interval == 0 && boss.isAlive()) { float b = boss.getHealth(); if (t % 300 == 0) player.teleportTo(boss.getHomePosition().getX() + 6.5, boss.getHomePosition().getY(), boss.getHomePosition().getZ() + .5); boss.hurtServer(level, level.damageSources().playerAttack(player), 22);
			if (t % 300 == 0) log("t %d hp %.0f bar %s fangs %d vexes %d guards %d blinks %d, damage to player %.0f", t, boss.getHealth(), bar(boss).getColor(), fangs, vexes, guards, blinks, lost); }
		if (!boss.isAlive() && last != null) { log("guards alive %d", level.getEntitiesOfClass(Mob.class, AABB.of(box), m -> m.isAlive() && m.getTags().contains("seraphic_relics.citadel_guard")).size()); log("boss dead at t %d, player lost %.0f, bar players %d", t, lost, bar(boss).getPlayers().size()); last = null; floor = t; 
			for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY() + 40, box.minZ(), box.maxX(), box.minY() + 44, box.maxZ())) if (level.getBlockEntity(p) instanceof ChestBlockEntity ch && level.getBlockState(p).getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE) { String n = ch.getLootTable() + ""; ch.unpackLootTable(player); log("treasure %s %s %s", n, level.getBlockState(p), IntStream.range(0, 27).mapToObj(ch::getItem).filter(i -> !i.isEmpty()).toList()); } }
		if (last == null && t == floor + 30 || t > 9000) { log("drops %s", level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, AABB.of(box)).stream().map(i -> i.getItem().toString()).toList()); log(t > 9000 ? "FAIL boss still alive" : "DONE"); s.halt(false); }
	}
}
