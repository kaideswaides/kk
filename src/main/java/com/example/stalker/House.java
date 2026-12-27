package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;

/** An abandoned cabin holding a diary. */
public class House {
    private static class Built extends SavedData {
        int count;
        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putInt("count", count);
            return tag;
        }
        static Built load(CompoundTag tag) {
            Built b = new Built();
            b.count = tag.getInt("count");
            return b;
        }
    }

    private static Built data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Built::load, Built::new, "stalker_houses");
    }

    static boolean allowed(ServerLevel level) { return data(level).count < Config.MAX_HOUSES.get(); }

    /** Looks for flat, untouched ground 30 to 55 blocks away and builds there. */
    static boolean tryBuild(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 40; i++) {
            double angle = p.getRandom().nextDouble() * Math.PI * 2, range = 30 + p.getRandom().nextInt(26);
            BlockPos at = BlockPos.containing(p.getX() + Math.cos(angle) * range, p.getY(), p.getZ() + Math.sin(angle) * range);
            if (!level.isLoaded(at.offset(-6, 0, -7)) || !level.isLoaded(at.offset(6, 0, 7))) continue;
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) - 1;
            BlockPos origin = new BlockPos(at.getX() - 4, ground, at.getZ() - 5);
            if (!clear(level, origin)) continue;
            build(level, origin);
            Built b = data(level);
            b.count++;
            b.setDirty();
            return true;
        }
        return false;
    }

    // Only natural ground with nothing but plants and leaves above, so player builds are never touched
    private static boolean clear(ServerLevel level, BlockPos o) {
        for (int x = -1; x <= 9; x++) {
            for (int z = -2; z <= 11; z++) {
                BlockState below = level.getBlockState(o.offset(x, -1, z));
                BlockState floor = level.getBlockState(o.offset(x, 0, z));
                if (!(floor.is(BlockTags.DIRT) || (below.is(BlockTags.DIRT) && floor.canBeReplaced()))) return false;
                if (!floor.getFluidState().isEmpty()) return false;
                for (int y = 1; y <= 14; y++) {
                    BlockState s = level.getBlockState(o.offset(x, y, z));
                    if (!(s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS))
                            || !s.getFluidState().isEmpty()) return false;
                }
            }
        }
        return true;
    }

    private static void set(ServerLevel level, BlockPos o, int x, int y, int z, BlockState s) {
        level.setBlock(o.offset(x, y, z), s, 3);
    }

    private static BlockState stairs(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static void build(ServerLevel level, BlockPos o) {
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), log = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState(), fence = Blocks.DARK_OAK_FENCE.defaultBlockState();
        for (int x = -1; x <= 9; x++)
            for (int z = -2; z <= 11; z++)
                for (int y = 1; y <= 14; y++) set(level, o, x, y, z, air);
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 10; z++) {
                boolean edge = x == 0 || x == 8 || z == 10 || z == 0;
                set(level, o, x, 0, z, edge ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : plank);
                set(level, o, x, -1, z, Blocks.COBBLESTONE.defaultBlockState());
            }
        }
        // two storeys of walls
        for (int y = 1; y <= 7; y++) {
            for (int x = 0; x <= 8; x++) {
                for (int z = 3; z <= 10; z++) {
                    boolean side = x == 0 || x == 8, end = z == 3 || z == 10;
                    if (!side && !end) {
                        if (y == 4) set(level, o, x, y, z, plank);
                        continue;
                    }
                    boolean post = side && (end || z == 7) || end && x == 4 && y > 4;
                    set(level, o, x, y, z, y == 4 || post ? log : plank);
                }
            }
        }
        BlockState glass = Blocks.GLASS_PANE.defaultBlockState();
        for (int[] w : new int[][]{{2, 2, 3}, {6, 2, 3}, {0, 2, 5}, {8, 2, 5}, {2, 6, 3}, {6, 6, 3}, {4, 2, 10}, {0, 6, 8}})
            set(level, o, w[0], w[1], w[2], glass);
        BlockState door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        set(level, o, 4, 1, 3, door);
        set(level, o, 4, 2, 3, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // porch, balcony and steps
        for (int y = 1; y <= 3; y++) for (int x : new int[]{0, 8}) set(level, o, x, y, 0, fence);
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 2; z++) set(level, o, x, 4, z, plank);
            set(level, o, x, 5, 0, fence);
        }
        for (int z = 1; z <= 2; z++) { set(level, o, 0, 5, z, fence); set(level, o, 8, 5, z, fence); }
        for (int x = 3; x <= 5; x++) set(level, o, x, 0, -1, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        // steep gabled roof
        for (int i = 0; i <= 4; i++) {
            for (int z = 2; z <= 11; z++) {
                set(level, o, i - 1, 7 + i, z, stairs(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.EAST));
                set(level, o, 9 - i, 7 + i, z, stairs(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.WEST));
                if (i == 4) set(level, o, 4, 12, z, Blocks.DEEPSLATE_TILES.defaultBlockState());
            }
            for (int x = i; x <= 8 - i; x++) {
                set(level, o, x, 8 + i, 3, plank);
                set(level, o, x, 8 + i, 10, plank);
            }
        }
        for (int y = 1; y <= 13; y++) set(level, o, 7, y, 11, Blocks.COBBLESTONE.defaultBlockState());
        // inside
        for (int y = 1; y <= 4; y++)
            set(level, o, 7, y, 4, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
        set(level, o, 1, 1, 9, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH));
        if (level.getBlockEntity(o.offset(1, 1, 9)) instanceof ChestBlockEntity chest) chest.setItem(13, diary());
        set(level, o, 2, 1, 9, Blocks.CRAFTING_TABLE.defaultBlockState());
        set(level, o, 4, 1, 9, Blocks.SOUL_LANTERN.defaultBlockState());
        for (int[] c : new int[][]{{1, 3, 4}, {7, 3, 9}, {1, 7, 9}, {7, 7, 4}})
            set(level, o, c[0], c[1], c[2], Blocks.COBWEB.defaultBlockState());
        for (int[] j : new int[][]{{1, 1, 1}, {9, 1, -1}, {7, 1, -2}})
            set(level, o, j[0], j[1], j[2], Blocks.JACK_O_LANTERN.defaultBlockState()
                    .setValue(CarvedPumpkinBlock.FACING, Direction.NORTH));
        // join up fences and panes
        for (BlockPos pos : BlockPos.betweenClosed(o.offset(0, 1, 0), o.offset(8, 7, 10))) {
            BlockState s = level.getBlockState(pos);
            if (s.getBlock() instanceof FenceBlock || s.getBlock() instanceof IronBarsBlock)
                level.setBlock(pos, Block.updateFromNeighbourShapes(s, level, pos), 3);
        }
    }

    private static ItemStack diary() {
        String[] pages = {
                "Day 3\n\nTom and I finished the roof today. He says it leans. It does not lean. We ate bread on the porch and he fell asleep first, as always.",
                "Day 9\n\nFed the chickens. Patched the fence. Tom went to the river and came back with nothing but wet boots. I laughed until supper.",
                "Day 16\n\nA quiet week. The wheat is coming up. Tom wants a dog. I said maybe in spring. I think I will say yes.",
                "Day 21\n\nHeard something in the trees. Tom said it was only the wind. I went to look anyway. I should not have gone to look.",
                "I've committed a sin.\n\nIm so sorry brother.",
                "brother the wheet is is comming up red red\n\nspoon window teeth supper\n\ndoor. nok nok. your vioce in my mouht",
                "lantren chikcen laugh laugh river bones porsh\n\nwe eat bred on the on the tom tom tom\n\nskin fits skin fits",
                "I'm not myself anymore."};
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "My Days");
        tag.putString("author", "Elias");
        ListTag list = new ListTag();
        for (String page : pages) list.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(page))));
        tag.put("pages", list);
        return book;
    }
}
