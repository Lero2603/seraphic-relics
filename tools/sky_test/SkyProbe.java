package seraphicrelics.sky;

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
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;

/** Checks of the sky sanctuary on a headless server, see run.sh of the citadel. Modes: locate, world, many (in a flat world), leaves, mobs, boss, misc. */
public class SkyProbe implements ModInitializer {
	static final String MODE = System.getProperty("skyprobe", "none");
	static void log(String s, Object... a) { System.out.println("PROBE " + String.format(Locale.ROOT, s, a)); }
	static void check(boolean ok, String what, Object... a) { log((ok ? "ok " : "FAIL ") + what, a); }
	static ServerLevel level; static BoundingBox all; static Map<SkyPiece.Part, SkyPiece> parts = new EnumMap<>(SkyPiece.Part.class);
	static int t; static ServerPlayer player; static StormLord boss;

	public void onInitialize() {
		if (MODE.equals("none")) return;
		ServerLifecycleEvents.SERVER_STARTED.register(s -> { try { start(s); } catch (Throwable e) { fail(s, e); } });
		ServerTickEvents.END_SERVER_TICK.register(s -> { try { if (all != null) tick(s); } catch (Throwable e) { all = null; fail(s, e); } });
	}
	static void fail(MinecraftServer s, Throwable e) { e.printStackTrace(System.out); log("FAIL %s", e); s.halt(false); }

	static BlockPos at(SkyPiece p, int x, int y, int z) { try { var m = seraphicrelics.structure.BuiltPiece.class.getDeclaredMethod("world", int.class, int.class, int.class); m.setAccessible(true); return (BlockPos) m.invoke(p, x, y, z); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } }
	static AABB around(double r) { return new AABB(boss.getHomePosition()).inflate(r); }

	static void start(MinecraftServer s) throws Exception {
		level = s.overworld();
		var h = s.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(Sky.SANCTUARY);
		var gen = level.getChunkSource().getGenerator();
		if (MODE.equals("locate")) {
			var d = new ArrayList<Integer>();
			for (int i = 0; i < 9; i++) { int ox = (i % 3 - 1) * 20000, oz = (i / 3 - 1) * 20000;
				var r = gen.findNearestMapStructure(level, HolderSet.direct(h), new BlockPos(ox, 64, oz), 40, false);
				d.add(r == null ? -1 : (int) Math.hypot(r.getFirst().getX() - ox, r.getFirst().getZ() - oz)); }
			log("distances %s", d.stream().sorted().toList()); log("DONE"); s.halt(false); return;
		}
		if (MODE.equals("many")) { many(); s.halt(false); return; }
		int o = Integer.getInteger("from", 0);
		var r = gen.findNearestMapStructure(level, HolderSet.direct(h), new BlockPos(o, 64, o), 60, false);
		ChunkPos c = new ChunkPos(r.getFirst());
		StructureStart st = level.getChunk(c.x, c.z, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getAllStarts().get(h.value());
		for (StructurePiece p : st.getPieces()) { SkyPiece q = (SkyPiece) p; parts.put(SkyPiece.Part.values()[q.createTag(null).getIntOr("part", -1)], q); }
		BoundingBox b = st.getBoundingBox(); long t0 = System.currentTimeMillis(); int n = 0;
		BoundingBox want = MODE.equals("world") ? b.inflatedBy(16) : MODE.equals("mobs") ? b : MODE.equals("leaves") ? parts.get(SkyPiece.Part.STAIRCASE).getBoundingBox().inflatedBy(16) : parts.get(SkyPiece.Part.ARENA).getBoundingBox();
		for (int x = want.minX() >> 4; x <= want.maxX() >> 4; x++) for (int z = want.minZ() >> 4; z <= want.maxZ() >> 4; z++) { level.setChunkForced(x, z, true); level.getChunk(x, z); n++; }
		all = b;
		log("at %s biome %s rotation %s: %d chunks took %d ms", b, level.getBiome(b.getCenter().atY(b.minY())).unwrapKey().get().identifier(), parts.get(SkyPiece.Part.ARENA).createTag(null).get("rotation"), n, System.currentTimeMillis() - t0);
	}

	/** Builds many random sanctuaries in a flat world and walks through each of them. */
	static void many() throws Exception {
		var add = SkyStructure.class.getDeclaredMethod("addPieces", net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder.class, BlockPos.class, Rotation.class, long.class); add.setAccessible(true);
		int first = Integer.getInteger("from", 0);
		for (int i = first; i < first + 7; i++) { var builder = new net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder(); BlockPos center = new BlockPos(i * 320, level.getMinY() + 3, 0);
			add.invoke(null, builder, center, Rotation.values()[i % 4], 1000L + i); parts.clear(); all = null;
			for (StructurePiece p : builder.build().pieces()) { SkyPiece q = (SkyPiece) p; parts.put(SkyPiece.Part.values()[q.createTag(null).getIntOr("part", -1)], q); all = all == null ? new BoundingBox(p.getBoundingBox().minX(), p.getBoundingBox().minY(), p.getBoundingBox().minZ(), p.getBoundingBox().maxX(), p.getBoundingBox().maxY(), p.getBoundingBox().maxZ()) : all.encapsulate(p.getBoundingBox()); }
			BoundingBox b = all; all = null;
			for (int x = b.minX() >> 4; x <= b.maxX() >> 4; x++) for (int z = b.minZ() >> 4; z <= b.maxZ() >> 4; z++) { ChunkPos c = new ChunkPos(x, z); level.getChunk(x, z); BoundingBox cb = new BoundingBox(c.getMinBlockX(), level.getMinY(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxY(), c.getMaxBlockZ());
				for (SkyPiece.Part part : SkyPiece.Part.values()) if (parts.get(part).getBoundingBox().intersects(cb)) parts.get(part).postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), cb, c, center); }
			all = b; Map<N, Integer> seen = walk(); Set<Long> near = new HashSet<>(); for (N n : seen.keySet()) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.abs(dx) + Math.abs(dz) <= 2) for (int dy = -1; dy <= 2; dy++) near.add(BlockPos.asLong(n.x + dx, (int) Math.floor(n.y) + dy, n.z + dz));
			int chests = 0, traps = 0, bad = 0; for (int x = b.minX() >> 4; x <= b.maxX() >> 4; x++) for (int z = b.minZ() >> 4; z <= b.maxZ() >> 4; z++) for (BlockEntity be : level.getChunk(x, z).getBlockEntities().values()) {
				boolean chest = be instanceof RandomizableContainerBlockEntity ch && ch.getLootTable() != null && ch.getLootTable().identifier().getPath().startsWith("chests/sky/"), trap = be instanceof TrialSpawnerBlockEntity; if (!chest && !trap) continue; if (chest) chests++; else traps++;
				if (!near.contains(be.getBlockPos().asLong()) || be instanceof ChestBlockEntity && ChestBlock.isChestBlockedAt(level, be.getBlockPos())) { bad++; log("FAIL out of reach or blocked %s", be.getBlockPos()); } }
			BlockPos goal = at(parts.get(SkyPiece.Part.ARENA), 4, 1, 4); boolean arena = seen.keySet().stream().anyMatch(n -> n.x == goal.getX() && n.z == goal.getZ() && Math.abs(n.y - goal.getY()) < .6);
			check(arena && bad == 0 && chests == 100 && traps == 44, "sanctuary %d: arena %s, containers %d, spawners %d, bad %d", i, arena, chests, traps, bad); all = null; }
		log("DONE");
	}

	static double top(BlockPos p) { var s = level.getBlockState(p).getCollisionShape(level, p); return s.isEmpty() ? -1 : s.max(Direction.Axis.Y); }
	static boolean fits(double x, double y, double z) { return level.noCollision(new AABB(x - .3, y + .001, z - .3, x + .3, y + 1.8, z + .3)); }
	record N(int x, int z, double y) {}

	/** A breadth-first walk from the ground, with jumps up to 1.2 blocks. Without the way named in {@code cut} the rest must be out of reach. */
	static Map<N, Integer> walk() {
		BlockPos foot = at(parts.get(SkyPiece.Part.STAIRCASE), 8, 1, 0);
		N s = new N(foot.getX(), foot.getZ(), foot.getY()); Map<N, Integer> seen = new HashMap<>(); ArrayDeque<N> q = new ArrayDeque<>(); seen.put(s, 0); q.add(s);
		while (!q.isEmpty()) { N n = q.poll();
			for (Direction d : Direction.Plane.HORIZONTAL) { int x = n.x + d.getStepX(), z = n.z + d.getStepZ();
				if (x < all.minX() || x > all.maxX() || z < all.minZ() || z > all.maxZ()) continue;
				for (int by = (int) Math.floor(n.y) + 1; by >= n.y - 3; by--) { double tp = top(new BlockPos(x, by, z)); if (tp < 0) continue; double y = by + tp;
					if (y - n.y > 1.2) continue;
					if (fits(x + .5, y, z + .5) && fits(n.x + .5, Math.max(y, n.y), n.z + .5)) { N m = new N(x, z, y); if (seen.putIfAbsent(m, seen.get(n) + 1) == null) q.add(m); }
					break; } } }
		return seen;
	}

	static void survey() {
		Map<String, Map<String, Integer>> loot = new TreeMap<>(); Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>, Integer> tables = new HashMap<>();
		Map<String, Integer> spawners = new TreeMap<>(); List<BlockPos> chests = new ArrayList<>(), traps = new ArrayList<>();
		for (int x = all.minX() >> 4; x <= all.maxX() >> 4; x++) for (int z = all.minZ() >> 4; z <= all.maxZ() >> 4; z++) for (BlockEntity be : level.getChunk(x, z).getBlockEntities().values()) {
			BlockPos p = be.getBlockPos(); if (!all.isInside(p)) continue;
			if (be instanceof RandomizableContainerBlockEntity ch && ch.getLootTable() != null) { String n = ch.getLootTable().identifier().getPath();
				if (!n.startsWith("chests/sky/")) continue; tables.merge(ch.getLootTable(), 1, Integer::sum); chests.add(p);
				if (be instanceof ChestBlockEntity && ChestBlock.isChestBlockedAt(level, p)) log("FAIL blocked chest %s %s", p, n);
				loot.computeIfAbsent(n.substring(11, 18), k -> new TreeMap<>()).merge(n.substring(18) + (be instanceof BarrelBlockEntity ? " barrel" : ""), 1, Integer::sum); }
			if (be instanceof TrialSpawnerBlockEntity ts && be.saveWithFullMetadata(level.registryAccess()).getStringOr("normal_config", "").startsWith("seraphic")) { traps.add(p); var tag = be.saveWithFullMetadata(level.registryAccess());
				spawners.merge(tag.getStringOr("normal_config", "").substring(20) + " r" + tag.getIntOr("required_player_range", 14), 1, Integer::sum);
				if (ts.getTrialSpawner().normalConfig().spawnPotentialsDefinition().isEmpty() || ts.getTrialSpawner().ominousConfig().spawnPotentialsDefinition().isEmpty()) log("FAIL empty spawner %s", p); }
		}
		loot.forEach((f, l) -> log("%s: %d %s", f, l.values().stream().mapToInt(i -> i).sum(), l)); log("spawners %d %s", traps.size(), spawners);
		var bosses = level.getEntitiesOfClass(StormLord.class, AABB.of(all)); check(bosses.size() == 1, "one boss: %d", bosses.size());
		Map<N, Integer> seen = walk(); Set<N> floor = seen.keySet();
		for (SkyPiece.Part p : SkyPiece.Part.values()) { BlockPos c = p == SkyPiece.Part.STAIRCASE ? at(parts.get(p), 8, 41, 0) : at(parts.get(p), 4, 1, 4);
			Integer steps = floor.stream().filter(n -> Math.abs(n.x - c.getX()) <= 1 && Math.abs(n.z - c.getZ()) <= 1 && Math.abs(n.y - c.getY()) < .6).map(seen::get).min(Integer::compare).orElse(null); check(steps != null, "steps to %s: %s", p, steps); }
		for (List<BlockPos> list : List.of(chests, traps)) for (BlockPos p : list) if (floor.stream().noneMatch(n -> Math.abs(n.x - p.getX()) + Math.abs(n.z - p.getZ()) <= 2 && Math.abs(n.y - p.getY()) <= 2)) log("FAIL out of reach %s %s", p, level.getBlockState(p));
		// The staircase must be the only way up from the ground.
		BlockPos cut = at(parts.get(SkyPiece.Part.STAIRCASE), 0, 0, 0); int cy = cut.getY() + 20; List<Map.Entry<BlockPos, net.minecraft.world.level.block.state.BlockState>> old = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(cut.getX() - 7, cy, cut.getZ() - 7, cut.getX() + 7, cy + 9, cut.getZ() + 7)) old.add(Map.entry(p.immutable(), level.getBlockState(p)));
		old.forEach(e -> level.setBlock(e.getKey(), Blocks.AIR.defaultBlockState(), 2 | 16)); BlockPos first = at(parts.get(SkyPiece.Part.GARDEN), 0, 1, 0);
		check(walk().keySet().stream().noneMatch(n -> n.y > first.getY() - 5), "without the staircase there is no way up"); old.forEach(e -> level.setBlock(e.getKey(), e.getValue(), 2 | 16));
		int hung = 0, fluid = 0; Set<String> fluids = new TreeSet<>();
		for (var e : parts.entrySet()) { if (e.getKey() == SkyPiece.Part.STAIRCASE) continue; BoundingBox b = e.getValue().getBoundingBox();
			for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) { var f = level.getFluidState(p); if (!f.isEmpty() && !f.isSource()) { fluid++; fluids.add(e.getKey() + " " + level.getBlockState(p) + p.toShortString()); } } }
		check(fluid == 0, "flowing fluids %d %s", fluid, fluids.stream().limit(5).toList());
		loot(tables);
	}

	/** Refills all chests many times: what does a full clear give? */
	static void loot(Map<ResourceKey<net.minecraft.world.level.storage.loot.LootTable>, Integer> tables) {
		tables.put(Sky.loot("chests/sky/boss"), 1); tables.put(Sky.loot("chests/sky/boss_relics"), 1);
		var rnd = net.minecraft.util.RandomSource.create(5); int runs = 200; Map<String, Integer> got = new TreeMap<>();
		for (int r = 0; r < runs; r++) for (var e : tables.entrySet()) for (int i = 0; i < e.getValue(); i++) {
			var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.ZERO).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
			level.getServer().reloadableRegistries().getLootTable(e.getKey()).getRandomItems(params, rnd.nextLong(), s -> got.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), s.getCount(), Integer::sum)); }
		log("containers %d", tables.values().stream().mapToInt(i -> i).sum()); StringBuilder b = new StringBuilder();
		got.forEach((k, v) -> b.append(k).append('=').append(String.format(Locale.ROOT, "%.2f ", v / (double) runs))); log("LOOT %s", b);
	}

	static void dump() throws Exception {
		List<String> pal = new ArrayList<>(); Map<String, Integer> idx = new HashMap<>(); int m = 10, y0 = all.minY() - 12, h = all.maxY() - y0 + 1, sx = all.getXSpan() + 2 * m, sz = all.getZSpan() + 2 * m;
		try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(Path.of("dump.bin"))))) { BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int y = 0; y < h; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) o.writeShort(idx.computeIfAbsent(level.getBlockState(p.set(all.minX() - m + x, y0 + y, all.minZ() - m + z)).toString(), k -> { pal.add(k); return pal.size() - 1; })); }
		Files.write(Path.of("palette.txt"), pal); Files.writeString(Path.of("dump.txt"), sx + " " + sz + " " + h); log("dumped %d states, %dx%dx%d", pal.size(), sx, sz, h);
	}

	static ServerPlayer join(MinecraftServer s, Vec3 p) {
		var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "probe"), false);
		ServerPlayer pl = new ServerPlayer(s, level, cookie.gameProfile(), cookie.clientInformation()); Connection c = new Connection(PacketFlow.SERVERBOUND); new EmbeddedChannel(c);
		s.getPlayerList().placeNewPlayer(c, pl, cookie); pl.setGameMode(GameType.SURVIVAL); pl.teleportTo(p.x, p.y, p.z);
		pl.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000); pl.setHealth(1000); return pl;
	}

	static void tick(MinecraftServer s) throws Exception {
		t++;
		if (MODE.equals("world")) { if (t == 30) { survey(); dump(); log("DONE"); s.halt(false); } return; }
		if (MODE.equals("leaves")) { leaves(s); return; }
		if (t == 1) { s.setDifficulty(Difficulty.HARD, true); s.tickRateManager().setTickRate(200); ((ServerLevelData) level.getLevelData()).setGameTime(1000); level.setDayTime(6000); }
		if (t < 20) return;
		if (t == 20 && !MODE.equals("mobs") && level.getEntitiesOfClass(StormLord.class, AABB.of(all)).stream().noneMatch(b -> b.tickCount > 20)) { t--; return; } // its chunk is not ticking yet
		switch (MODE) { case "mobs" -> mobs(s); case "boss" -> boss(s); case "misc" -> misc(s); default -> throw new IllegalArgumentException(MODE); }
	}

	static int island; static List<BlockPos> spots; static Set<UUID> known = new HashSet<>(); static Map<String, int[]> stats = new TreeMap<>(); static Map<UUID, int[]> keys = new HashMap<>(); static Set<UUID> burnt = new HashSet<>();
	/** The player goes from spawner to spawner at noon; every mob takes hits of 7 after a while. */
	/** Leaves near the staircase whose tree was cut down have to decay. */
	static void leaves(MinecraftServer s) {
		if (t == 2) { log("floating leaves at first %d", floating()); s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "gamerule random_tick_speed 1000"); }
		if (t == 300) { int left = floating(); check(left == 0, "floating leaves left %d", left); log("DONE"); s.halt(false); }
	}
	static int floating() {
		BlockPos c = at(parts.get(SkyPiece.Part.STAIRCASE), 0, 0, 0); Set<BlockPos> leaves = new HashSet<>(), held = new HashSet<>(); List<BlockPos> edge = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-22, -8, -22), c.offset(22, 38, 22))) { BlockState b = level.getBlockState(p);
			if (b.is(net.minecraft.tags.BlockTags.LOGS)) edge.add(p.immutable()); else if (b.getBlock() instanceof LeavesBlock && !b.getValue(LeavesBlock.PERSISTENT)) leaves.add(p.immutable()); }
		for (int i = 0; i < 6; i++) { List<BlockPos> next = new ArrayList<>(); for (BlockPos p : edge) for (Direction d : Direction.values()) { BlockPos q = p.relative(d); if (leaves.contains(q) && held.add(q)) next.add(q); } edge = next; }
		leaves.removeAll(held); leaves.removeIf(p -> Math.max(Math.abs(p.getX() - c.getX()), Math.abs(p.getZ() - c.getZ())) > 15); return leaves.size();
	}

	static void mobs(MinecraftServer s) {
		int per = 800;
		if (t % per == 20) { island++; if (island > 6) { stats.forEach((k, v) -> log("%s: %d mobs, armor %.2f, health %d, hits of 7: %.1f, damage %d", k, v[0], v[1] / (double) v[0], v[3], v[4] / (double) Math.max(1, v[5]), v[6])); check(burnt.isEmpty(), "nobody burns by day: %d", burnt.size()); log("DONE"); s.halt(false); return; }
			if (player == null) player = join(s, Vec3.ZERO); BoundingBox b = parts.get(SkyPiece.Part.values()[island]).getBoundingBox(); int f = b.minY() + 26;
			spots = BlockPos.betweenClosedStream(b.minX(), f - 2, b.minZ(), b.maxX(), f + 4, b.maxZ()).filter(p -> level.getBlockEntity(p) instanceof TrialSpawnerBlockEntity).map(BlockPos::immutable).toList(); }
		if (island == 0) return;
		BlockPos sp = spots.get((t / 23) % spots.size()); player.teleportTo(sp.getX() + 1.5, sp.getY(), sp.getZ() + .5); if (player.getHealth() < 1000) player.setHealth(1000); player.setDeltaMovement(Vec3.ZERO);
		for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(sp).inflate(50, 12, 50), m -> !(m instanceof StormLord) && m.isPersistenceRequired())) {
			if (m.isOnFire() && burnt.add(m.getUUID())) log("burning %s head %s", m.getType().toShortString(), m.getItemBySlot(EquipmentSlot.HEAD));
			if (known.add(m.getUUID())) { int a = 0; for (EquipmentSlot e : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) if (!m.getItemBySlot(e).isEmpty()) a++;
				int[] v = stats.computeIfAbsent("island " + island + " " + m.getType().toShortString() + " " + BuiltInRegistries.ITEM.getKey(m.getMainHandItem().getItem()).getPath().replaceAll("^(stone|copper|iron|diamond|netherite)_", ""), k -> new int[7]); keys.put(m.getUUID(), v); v[0]++; v[1] += a; v[3] = Math.max(v[3], (int) m.getMaxHealth()); }
			else if (m.tickCount > 60 && m.isAlive()) { m.setHealth(m.getMaxHealth()); int n = 0; while (m.isAlive() && n < 500) { m.invulnerableTime = 0; m.hurtServer(level, level.damageSources().playerAttack(player), 7); n++; } int[] v = keys.get(m.getUUID()); v[4] += n; v[5]++; } }
		if (t % per == 0) { var st = spots.stream().map(p -> level.getBlockState(p).getValue(TrialSpawnerBlock.STATE).toString()).toList(); check(st.stream().allMatch(x -> x.matches("(?i)cooldown|.*reward.*")), "island %d spawners %s", island, st); }
	}

	static ServerBossEvent bar(StormLord b) throws Exception { var f = StormLord.class.getDeclaredField("bossBar"); f.setAccessible(true); return (ServerBossEvent) f.get(b); }
	static Object get(String n) throws Exception { var f = StormLord.class.getDeclaredField(n); f.setAccessible(true); return f.get(boss); }
	static int charges, bolts, guards, dead; static float lost; static Set<Integer> ids = new HashSet<>(); static Map<String, Integer> attacks = new TreeMap<>(), sources = new TreeMap<>(); static String prev = "NONE"; static BlockPos home; static int out, stalled, still;
	static void boss(MinecraftServer s) throws Exception {
		if (t == 20) { boss = level.getEntitiesOfClass(StormLord.class, AABB.of(all)).get(0); home = boss.getHomePosition(); log("boss at %s hp %.0f size %.2fx%.2f", boss.position(), boss.getHealth(), boss.getBbWidth(), boss.getBbHeight()); player = join(s, Vec3.atBottomCenterOf(home).add(7, 0, 2)); }
		if (t == 40) check(bar(boss).getPlayers().isEmpty(), "no bar before the first hit");
		if (t == 41) { boss.hurtServer(level, level.damageSources().playerAttack(player), 10000); check(boss.getHealth() >= 450 && bar(boss).getPlayers().size() == 1, "hit of 10000: hp %.0f, bar %d", boss.getHealth(), bar(boss).getPlayers().size()); }
		if (player.getHealth() < 1000) { float d = 1000 - player.getHealth(); lost += d; if (player.getLastDamageSource() != null) sources.merge(player.getLastDamageSource().getMsgId(), (int) d, Integer::sum); player.setHealth(1000); }
		for (Entity e : level.getAllEntities()) if (ids.add(e.getId())) { if (e instanceof StormCharge) charges++; if (e instanceof LightningBolt) bolts++; if (e.getTags().contains("seraphic_relics.sky_guard")) guards++; }
		if (dead == 0) { String a = get("attack") + ""; if (!a.equals(prev)) { attacks.merge("p" + get("phase") + " " + a, 1, Integer::sum); prev = a; }
			if (Math.hypot(boss.getX() - home.getX(), boss.getZ() - home.getZ()) > 17 || boss.getY() < home.getY() - 2) out++; if (boss.isInWall()) out++;
			if (t % 100 == 0) player.teleportTo(home.getX() + 6.5, home.getY(), home.getZ() + .5);
			if (t > 60 && t % 30 == 0) boss.hurtServer(level, level.damageSources().playerAttack(player), 22);
			if (stalled != boss.tickCount) { if (still > 20) log("the boss stood still for %d ticks until t %d", still, t); stalled = boss.tickCount; still = 0; } else if (++still == 20) log("the boss does not tick at t %d: ticking position %s, chunk %s, frozen %s, removed %s, player at %s", t, level.isPositionEntityTicking(boss.blockPosition()), level.getChunkSource().chunkMap.getDistanceManager().inEntityTickingRange(new ChunkPos(boss.blockPosition()).toLong()), level.tickRateManager().isEntityFrozen(boss), boss.isRemoved(), player.position());
			if (t % 300 == 0) log("t %d hp %.0f bar %s charges %d bolts %d guards %d damage to player %.0f %s", t, boss.getHealth(), bar(boss).getColor(), charges, bolts, guards, lost, sources);
			if (!boss.isAlive()) { dead = t; log("boss dead at t %d, attacks %s, ticks outside or in a wall %d", t, attacks, out); check(level.getEntitiesOfClass(Mob.class, around(40), m -> m.isAlive() && m.getTags().contains("seraphic_relics.sky_guard")).isEmpty(), "guards are gone");
				List<String> chest = new ArrayList<>(); for (BlockPos p : BlockPos.betweenClosed(home.offset(-20, 0, -20), home.offset(20, 3, 20))) if (level.getBlockEntity(p) instanceof ChestBlockEntity ch) { ch.unpackLootTable(player); chest.add(level.getBlockState(p).getValue(ChestBlock.TYPE) + " " + ch.getDisplayName().getString() + IntStream.range(0, 27).mapToObj(ch::getItem).filter(i -> !i.isEmpty()).toList()); }
				check(chest.size() == 2, "treasure %s", chest); check(bar(boss).getPlayers().isEmpty(), "bar is gone"); } }
		else if (t == dead + 30) { log("drops %s", level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around(40)).stream().map(i -> i.getItem().toString()).toList()); log("DONE"); s.halt(false); }
		if (t > 9000) { log("FAIL boss still alive"); s.halt(false); }
	}

	static void misc(MinecraftServer s) throws Exception {
		if (t > 160 && t < 640 && !level.isPositionEntityTicking(boss.blockPosition())) { t--; return; } // the test runs faster than chunks load
		if (t == 20) { boss = level.getEntitiesOfClass(StormLord.class, AABB.of(all)).get(0); home = boss.getHomePosition();
			var o = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess()); boss.saveWithoutId(o); var tag = o.buildResult();
			StormLord copy = Sky.BOSS.create(level, EntitySpawnReason.LOAD); copy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
			var o2 = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess()); copy.saveWithoutId(o2);
			check(o2.buildResult().get("treasure").equals(tag.get("treasure")) && copy.getHomePosition().equals(home), "boss survives a reload, treasure %s %s", tag.get("treasure"), tag.get("treasure_facing"));
			for (SkyPiece p : parts.values()) { var a = p.createTag(null); check(new SkyPiece(a).createTag(null).equals(a), "piece %s round trip", a.get("part")); }
			player = join(s, Vec3.atBottomCenterOf(home).add(7, 0, 0)); player.setHealth(1000); }
		if (t == 40) { boss.hurtServer(level, level.damageSources().playerAttack(player), 60); boss.setNoAi(false); player.setHealth(1000); }
		// Pushed off the arena in a fight: the storm throws the player back.
		if (t == 60) { player.teleportTo(home.getX() + 24, home.getY(), home.getZ() + .5); lost = player.getHealth(); }
		if (t > 60 && t < 160) fall(); if (t == 160) { check(player.getY() > home.getY() - 5, "thrown back: y %.1f, home %d, health %.0f -> %.0f", player.getY(), home.getY(), lost, player.getHealth()); player.teleportTo(home.getX() + 300, home.getY(), home.getZ()); player.setNoGravity(true); }
		if (t == 220) check(bar(boss).getPlayers().isEmpty() && boss.getHealth() < 500, "ran away: hp %.0f", boss.getHealth());
		if (t == 640) check(boss.getHealth() == 500 && Math.abs(boss.getX() - home.getX()) < 14, "fight forgotten: hp %.0f at %s", boss.getHealth(), boss.position());
		// A fall without a fight: the wind carries the player down.
		if (t == 650) { player.setNoGravity(false); player.setHealth(1000); player.teleportTo(home.getX() + 27, home.getY(), home.getZ() + .5); player.resetFallDistance(); boss.discard(); }
		if (t > 650) fall(); if (t > 660 && (player.onGround() || t > 1500)) { check(player.getHealth() >= 1000 - 1 && t <= 1500, "fell %d blocks at t %d, health %.0f, effects %s", home.getY() - player.getBlockY(), t, player.getHealth(), player.getActiveEffects().stream().map(e -> e.getEffect().getRegisteredName()).toList()); log("DONE"); s.halt(false); }
	}
	/** Fake players do not move on their own: this is what the client would do. */
	static void fall() { if (player.hasEffect(MobEffects.SLOW_FALLING)) player.resetFallDistance(); var before = player.position(); player.travel(Vec3.ZERO); player.doCheckFallDamage(player.getX() - before.x, player.getY() - before.y, player.getZ() - before.z, player.onGround()); }
}
