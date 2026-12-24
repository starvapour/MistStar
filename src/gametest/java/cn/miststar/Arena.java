package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Loaded ground of five by five chunks, far from the test structures and from every other arena. */
final class Arena {
    /**
     * The limit of tests that load or generate chunks. The GameTest server starts one tick right after the other, so
     * that work, which other threads do, takes many more ticks than on a server that keeps to 20 a second.
     */
    static final int LOADING_TICKS = 1200;
    private static final int SPACING = 256;
    private static final int CHUNKS = 2;
    /** How far the ground reaches from the center in every direction. */
    static final int REACH = 32;

    final ServerLevel level;
    /** The block above the middle of the ground. */
    final BlockPos center;

    private Arena(ServerLevel level, BlockPos center) {
        this.level = level;
        this.center = center;
        force(level, center, true);
    }

    /** A grass plane of the Overworld. Each test takes its own slot. */
    static Arena onGrass(GameTestHelper helper, int slot) {
        return new Arena(helper.getLevel().getServer().overworld(), new BlockPos(20008 + SPACING * slot, -60, 20008));
    }

    /** A platform high above Mist Star, close enough to its origin that no city can be near. Each test takes its own slot. */
    static Arena onStar(GameTestHelper helper, int slot, String biome, Block ground) {
        var arena = new Arena(star(helper), new BlockPos((slot % 5 - 2) * SPACING + 8, 250, (slot / 5 - 1) * SPACING + 8));
        for (var pos : BlockPos.betweenClosed(arena.center.offset(-REACH, -1, -REACH), arena.center.offset(REACH, -1, REACH)))
            arena.level.setBlock(pos, ground.defaultBlockState(), Block.UPDATE_CLIENTS);
        arena.fillBiome(biome);
        return arena;
    }

    static ServerLevel star(GameTestHelper helper) {
        var star = helper.getLevel().getServer().getLevel(Transit.STAR);
        if (star == null) throw new GameTestAssertException("The server has no Mist Star");
        return star;
    }

    private void fillBiome(String name) {
        var biome = level.registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(ResourceKey.create(Registries.BIOME, Cocoon.id(name)));
        for (int x = -CHUNKS; x <= CHUNKS; x++) for (int z = -CHUNKS; z <= CHUNKS; z++) {
            var corner = new BlockPos((center.getX() >> 4) + x << 4, center.getY() - 16, (center.getZ() >> 4) + z << 4);
            FillBiomeCommand.fill(level, corner, corner.offset(15, 47, 15), biome)
                    .ifRight(error -> { throw new GameTestAssertException(error.getMessage()); });
        }
    }

    /**
     * Keeps five by five chunks loaded, or no longer. Entities tick there only once the two rings of chunks around them
     * are loaded as well, so this waits for those: the ticks of a test can run out before other threads have them ready.
     */
    static void force(ServerLevel level, BlockPos center, boolean forced) {
        var middle = new ChunkPos(center);
        ChunkPos.rangeClosed(middle, CHUNKS).forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, forced));
        if (forced) ChunkPos.rangeClosed(middle, CHUNKS + 2).forEach(chunk -> level.getChunk(chunk.x, chunk.z));
    }

    /** Fails until entities live in every part of the arena. */
    void awaitLoaded() {
        for (int x = -REACH; x <= REACH; x += 16) for (int z = -REACH; z <= REACH; z += 16)
            if (!level.isPositionEntityTicking(center.offset(x, 0, z))) throw new GameTestAssertException("The arena is still loading");
    }

    Vec3 at(double x, double z) {
        return Vec3.atBottomCenterOf(center).add(x, 0, z);
    }

    AABB bounds() {
        return new AABB(center).inflate(REACH, 24, REACH);
    }

    <T extends Entity> List<T> living(Class<T> type) {
        return level.getEntitiesOfClass(type, bounds(), Entity::isAlive);
    }

    int dropped(Item item) {
        return dropped(level, bounds(), item);
    }

    static int dropped(ServerLevel level, AABB bounds, Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, bounds, drop -> drop.getItem().is(item)).stream()
                .mapToInt(drop -> drop.getItem().getCount()).sum();
    }

    /** Removes what the test spawned and lets the chunks unload. */
    void close() {
        level.getEntitiesOfClass(Entity.class, bounds(), entity -> !(entity instanceof net.minecraft.world.entity.player.Player))
                .forEach(Entity::discard);
        force(level, center, false);
    }
}
