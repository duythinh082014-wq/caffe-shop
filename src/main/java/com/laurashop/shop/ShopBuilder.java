package com.laurashop.shop;

import com.laurashop.item.ModItems;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.village.VillagerProfession;

public class ShopBuilder {

    public static int countObstacles(ServerWorld world, BlockPos origin) {
        int obstacles = 0;
        for (int x = -5; x <= 5; x++) {
            for (int z = -7; z <= 8; z++) {
                for (int y = 0; y <= 5; y++) {
                    BlockState st = world.getBlockState(origin.add(x, y, z));
                    if (!st.isAir() && !st.isOf(Blocks.GRASS) && !st.isOf(Blocks.TALL_GRASS)) {
                        obstacles++;
                    }
                }
            }
        }
        return obstacles;
    }

    public static void buildShop(ServerWorld world, BlockPos origin, ShopStyle style, int level, int branchId) {
        BlockState floor = switch (style) {
            case MODERN -> Blocks.QUARTZ_BLOCK.getDefaultState();
            case BAMBOO -> Blocks.BAMBOO_PLANKS.getDefaultState();
            default -> Blocks.OAK_PLANKS.getDefaultState();
        };
        BlockState wall = switch (style) {
            case MODERN -> Blocks.WHITE_CONCRETE.getDefaultState();
            case BAMBOO -> Blocks.STRIPPED_BAMBOO_BLOCK.getDefaultState();
            default -> Blocks.STRIPPED_OAK_LOG.getDefaultState();
        };
        BlockState pillar = switch (style) {
            case MODERN -> Blocks.BLACK_CONCRETE.getDefaultState();
            case BAMBOO -> Blocks.OAK_LOG.getDefaultState();
            default -> Blocks.DARK_OAK_LOG.getDefaultState();
        };
        BlockState roof = switch (style) {
            case MODERN -> Blocks.BLACK_CONCRETE.getDefaultState();
            case BAMBOO -> Blocks.BAMBOO_MOSAIC_SLAB.getDefaultState();
            default -> Blocks.SPRUCE_PLANKS.getDefaultState();
        };
        BlockState awningA = switch (style) {
            case MODERN -> Blocks.CYAN_WOOL.getDefaultState();
            case BAMBOO -> Blocks.YELLOW_WOOL.getDefaultState();
            default -> Blocks.RED_WOOL.getDefaultState();
        };
        BlockState awningB = Blocks.WHITE_WOOL.getDefaultState();

        int halfW = level >= 2 ? 5 : 4;
        int height = level >= 3 ? 5 : 4;

        // 1. Sân trước hiên quán (z = -7..-5) + Bàn ghế ngoài trời
        for (int x = -halfW; x <= halfW; x++) {
            for (int z = -7; z <= -5; z++) {
                world.setBlockState(origin.add(x, -1, z), Blocks.STONE_BRICKS.getDefaultState(), 2);
                for (int y = 0; y <= height + 1; y++) {
                    world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
            }
            // Mái hiên sọc kẻ đẹp mắt ở z = -5
            world.setBlockState(origin.add(x, 3, -5), (Math.abs(x) % 2 == 0) ? awningA : awningB, 2);
        }
        // 2 bộ bàn ghế ngoài hiên + chậu hoa cửa quán
        placeCafeTable(world, origin.add(-3, 0, -6));
        placeCafeTable(world, origin.add(3, 0, -6));
        world.setBlockState(origin.add(-2, 0, -5), Blocks.POTTED_OXEYE_DAISY.getDefaultState(), 2);
        world.setBlockState(origin.add(2, 0, -5), Blocks.POTTED_POPPY.getDefaultState(), 2);

        // 2. Thân quán chính (z = -4..4)
        for (int x = -halfW; x <= halfW; x++) {
            for (int z = -4; z <= 4; z++) {
                world.setBlockState(origin.add(x, -1, z), floor, 2);
                for (int y = 0; y <= height + 2; y++) {
                    world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
                boolean isCorner = Math.abs(x) == halfW && Math.abs(z) == 4;
                boolean isEdge = Math.abs(x) == halfW || Math.abs(z) == 4;
                for (int y = 0; y < height; y++) {
                    if (isCorner) {
                        world.setBlockState(origin.add(x, y, z), pillar, 2);
                    } else if (isEdge) {
                        boolean isDoorFront = (z == -4 && Math.abs(x) <= 1 && y <= 2);
                        boolean isDoorBack = (z == 4 && x == 0 && y <= 1);
                        boolean isWindow = (y == 1 || y == 2) && (Math.abs(x) == halfW && Math.abs(z) <= 2 || z == -4 && Math.abs(x) >= 2 && Math.abs(x) < halfW);
                        if (isDoorFront || isDoorBack) {
                            world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                        } else if (isWindow) {
                            world.setBlockState(origin.add(x, y, z), Blocks.GLASS_PANE.getDefaultState(), 2);
                        } else {
                            world.setBlockState(origin.add(x, y, z), wall, 2);
                        }
                    }
                }
                world.setBlockState(origin.add(x, height, z), roof, 2);
            }
        }

        // Quầy bar pha chế ở giữa quán (z = 0) + đèn treo
        for (int x = -2; x <= 2; x++) {
            world.setBlockState(origin.add(x, 0, 0), Blocks.DARK_OAK_PLANKS.getDefaultState(), 2);
            world.setBlockState(origin.add(x, 0, 1), Blocks.SMOOTH_QUARTZ_SLAB.getDefaultState(), 2);
        }
        world.setBlockState(origin.add(0, height - 1, 0), Blocks.CHAIN.getDefaultState(), 2);
        world.setBlockState(origin.add(0, height - 2, 0), Blocks.LANTERN.getDefaultState(), 2);

        // Đèn góc trong quán
        world.setBlockState(origin.add(-halfW + 1, height - 1, -3), Blocks.LANTERN.getDefaultState(), 2);
        world.setBlockState(origin.add(halfW - 1, height - 1, -3), Blocks.LANTERN.getDefaultState(), 2);
        world.setBlockState(origin.add(-halfW + 1, height - 1, 3), Blocks.LANTERN.getDefaultState(), 2);
        world.setBlockState(origin.add(halfW - 1, height - 1, 3), Blocks.LANTERN.getDefaultState(), 2);

        // Giường ngủ
        BlockPos bedPos = origin.add(-halfW + 1, 0, 3);
        world.setBlockState(bedPos, Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedPart.FOOT), 2);
        world.setBlockState(bedPos.north(), Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedPart.HEAD), 2);

        // Rương công thức & nguyên liệu đầu (chỉ ở cấp 1)
        if (level == 1) {
            BlockPos chestPos = origin.add(halfW - 1, 0, 2);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.WEST), 2);
            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                chest.setStack(0, createRecipeBook());
                chest.setStack(1, new ItemStack(ModItems.LAURA_COFFEE_BOX, 1));
                chest.setStack(2, new ItemStack(Items.GLASS, 14));
                chest.setStack(3, new ItemStack(Items.STICK, 16));
                chest.setStack(4, new ItemStack(Items.WATER_BUCKET, 1));
                chest.setStack(5, new ItemStack(Items.COCOA_BEANS, 16));
            }
        }

        // 3. Khu vực Sân Sau Quán (z = 5..8) có hàng rào gọn gàng
        for (int x = -4; x <= 4; x++) {
            for (int z = 5; z <= 8; z++) {
                world.setBlockState(origin.add(x, -1, z), Blocks.COBBLESTONE.getDefaultState(), 2);
                for (int y = 0; y <= 3; y++) {
                    world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
                if (Math.abs(x) == 4 || z == 8) {
                    world.setBlockState(origin.add(x, 0, z), Blocks.OAK_FENCE.getDefaultState(), 2);
                }
            }
        }
        world.setBlockState(origin.add(-4, 1, 8), Blocks.LANTERN.getDefaultState(), 2);
        world.setBlockState(origin.add(4, 1, 8), Blocks.LANTERN.getDefaultState(), 2);

        if (level == 1) {
            VillagerEntity manager = EntityType.VILLAGER.create(world);
            if (manager != null) {
                manager.refreshPositionAndAngles(origin.getX() + 0.5, origin.getY(), origin.getZ() + 6.5, 180, 0);
                manager.setAiDisabled(true);
                manager.setInvulnerable(true);
                manager.setVillagerData(manager.getVillagerData().withProfession(VillagerProfession.CARTOGRAPHER));
                manager.setCustomName(Text.literal("⚙ Quản Lý Chi Nhánh #" + branchId + " (Chuột Phải)").formatted(Formatting.GOLD, Formatting.BOLD));
                manager.setCustomNameVisible(true);
                world.spawnEntity(manager);
            }
        }
    }

    private static void placeCafeTable(ServerWorld world, BlockPos pos) {
        world.setBlockState(pos, Blocks.OAK_FENCE.getDefaultState(), 2);
        world.setBlockState(pos.up(), Blocks.OAK_PRESSURE_PLATE.getDefaultState(), 2);
        world.setBlockState(pos.east(), Blocks.OAK_STAIRS.getDefaultState(), 2);
    }

    private static ItemStack createRecipeBook() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        NbtCompound nbt = new NbtCompound();
        nbt.putString("title", "Sổ Tay Pha Chế Laura Coffee");
        nbt.putString("author", "Laura Sunshine");
        NbtList pages = new NbtList();
        pages.add(NbtString.of(Text.Serializer.toJson(Text.literal(
                "§6§lCHUỖI QUÁN LAURA COFFEE§r\n\n" +
                "1. §lHộp Laura Coffee§r:\n8 Hạt Ca Cao + 1 Thỏi Vàng ở giữa.\nĐè chuột phải 1s ra 10 gói!\n\n" +
                "2. §lCốc Thủy Tinh§r:\n7 Kính xếp hình chữ U."
        ))));
        pages.add(NbtString.of(Text.Serializer.toJson(Text.literal(
                "3. §lCách Pha Cà Phê§r:\nTrong túi có: Cốc Thủy Tinh + Que Gỗ + Xô Nước.\nBấm chuột phải vào Gói Cà Phê để pha!\n\n" +
                "4. §lMở Chi Nhánh & Bảo Vệ§r:\nRa sau quán gặp Quản Lý để nâng cấp, thuê Bảo Vệ, Nhân Viên và mở thêm Chi Nhánh mới!"
        ))));
        nbt.put("pages", pages);
        book.setNbt(nbt);
        return book;
    }
}
