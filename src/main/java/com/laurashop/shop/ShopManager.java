package com.laurashop.shop;

import com.laurashop.item.ModItems;
import com.laurashop.item.ShopEggItem;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureKeys;
import org.joml.Vector3f;

import java.util.*;

public class ShopManager {
    private static final ServerBossBar MONEY_BAR = new ServerBossBar(
            Text.literal("💰 Quỹ Chuỗi Quán: 0 Xu").formatted(Formatting.GOLD, Formatting.BOLD),
            BossBar.Color.YELLOW,
            BossBar.Style.PROGRESS
    );

    private static final DustParticleEffect PREVIEW_PARTICLE = new DustParticleEffect(new Vector3f(0.1f, 0.95f, 0.3f), 1.4f);
    private static final Map<UUID, PendingPreview> PREVIEWS = new HashMap<>();
    private static final Map<UUID, Boolean> BUYING_VILLAGERS = new HashMap<>(); // UUID -> isVIP
    private static final Random RANDOM = new Random();
    private static int tickCounter = 0;

    public static void onPlayerJoin(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ShopState state = ShopState.get(server);
        updateHud(state);
        MONEY_BAR.addPlayer(player);

        if (!state.starterGiven) {
            state.starterGiven = true;
            state.markDirty();
            ServerWorld world = player.getServerWorld();
            Vec3d look = player.getRotationVector();
            BlockPos chestPos = BlockPos.ofFloored(player.getX() + look.x * 2.0, player.getY(), player.getZ() + look.z * 2.0);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, player.getHorizontalFacing().getOpposite()), 2);

            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                chest.setStack(11, new ItemStack(ModItems.SHOP_OAK_EGG));
                chest.setStack(13, new ItemStack(ModItems.SHOP_MODERN_EGG));
                chest.setStack(15, new ItemStack(ModItems.SHOP_BAMBOO_EGG));
            }
            player.sendMessage(Text.literal("🎁 Có 1 chiếc Rương trước mặt! Chọn DUY NHẤT 1 trong 3 kiểu quán rồi gõ 'da san sang' lên chat!").formatted(Formatting.GOLD, Formatting.BOLD), false);
        }
    }

    public static void onChatMessage(ServerPlayerEntity player, String rawMsg) {
        String normalized = rawMsg.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("da san sang") || normalized.equals("đã sẵn sàng")) {
            MinecraftServer server = player.getServer();
            if (server != null) server.execute(() -> teleportToPlainsVillage(player));
        }
    }

    private static void teleportToPlainsVillage(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos villagePos = null;
        var reg = world.getRegistryManager().get(RegistryKeys.STRUCTURE);
        var plainsOpt = reg.getEntry(StructureKeys.VILLAGE_PLAINS);
        if (plainsOpt.isPresent()) {
            var pair = world.getChunkManager().getChunkGenerator().locateStructure(
                    world, RegistryEntryList.of(plainsOpt.get()), player.getBlockPos(), 100, false);
            if (pair != null) villagePos = pair.getFirst();
        }
        if (villagePos == null) {
            villagePos = world.locateStructure(StructureTags.VILLAGE, player.getBlockPos(), 100, false);
        }
        if (villagePos == null) {
            player.sendMessage(Text.literal("✖ Không tìm thấy làng ở gần!").formatted(Formatting.RED), false);
            return;
        }
        int topY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, villagePos.getX(), villagePos.getZ());
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 4, false, false));
        player.teleport(world, villagePos.getX() + 0.5, topY + 1.0, villagePos.getZ() + 0.5, player.getYaw(), player.getPitch());
        player.sendMessage(Text.literal("🏘 Đã tới làng đồng bằng! Tìm chỗ đẹp rồi bấm chuột phải Trứng Quán để căn vị trí!").formatted(Formatting.GREEN, Formatting.BOLD), false);
    }

    public static void requestPreview(ServerPlayerEntity player, BlockPos pos, ShopStyle style, boolean isBranchEgg) {
        PREVIEWS.put(player.getUuid(), new PendingPreview(player.getServerWorld(), pos, style, isBranchEgg, 300));
        int obstacles = ShopBuilder.countObstacles(player.getServerWorld(), pos);
        String status = obstacles <= 12 ? "§aThoáng đẹp, rất hợp để xây!" : "§eCó " + obstacles + " block vướng địa hình (sẽ tự dọn nếu Đồng ý)";

        player.sendMessage(Text.literal("📍 Đã căn vị trí " + style.getDisplayName() + " — " + status), false);
        MutableText buttons = Text.literal("👉 Chọn: ")
                .append(Text.literal("[ ✔ ĐỒNG Ý XÂY ]").formatted(Formatting.GREEN, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/laurashop confirm"))))
                .append(Text.literal("   "))
                .append(Text.literal("[ ✖ HỦY BỎ ]").formatted(Formatting.RED, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/laurashop cancel"))));
        player.sendMessage(buttons, false);
    }

    public static void confirmBuild(ServerPlayerEntity player) {
        PendingPreview p = PREVIEWS.remove(player.getUuid());
        if (p == null) {
            player.sendMessage(Text.literal("✖ Bạn chưa căn vị trí nào!").formatted(Formatting.RED), false);
            return;
        }
        ShopState state = ShopState.get(player.getServer());
        BranchData branch = new BranchData();
        branch.id = state.branches.size() + 1;
        branch.origin = p.origin;
        branch.style = p.style.name();
        branch.level = 1;
        state.branches.add(branch);
        state.selectedStyle = p.style.name();
        state.markDirty();

        ShopBuilder.buildShop(p.world, p.origin, p.style, 1, branch.id);
        if (!player.getAbilities().creativeMode) {
            if (p.isBranchEgg) {
                for (int i = 0; i < player.getInventory().size(); i++) {
                    if (player.getInventory().getStack(i).isOf(ModItems.BRANCH_EGG)) {
                        player.getInventory().getStack(i).decrement(1);
                        break;
                    }
                }
            } else {
                removeAllStarterEggs(player, null);
            }
        }
        p.world.playSound(null, p.origin, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 1.5f, 1.0f);
        player.sendMessage(Text.literal("☕ Đã khai trương Chi Nhánh #" + branch.id + " (" + p.style.getDisplayName() + ")!").formatted(Formatting.GOLD, Formatting.BOLD), false);
        updateHud(state);
    }

    public static void cancelBuild(ServerPlayerEntity player) {
        if (PREVIEWS.remove(player.getUuid()) != null) {
            player.sendMessage(Text.literal("✖ Đã hủy vị trí căn quán!").formatted(Formatting.YELLOW), false);
        }
    }

    public static void tickServer(MinecraftServer server) {
        tickCounter++;
        ShopState state = ShopState.get(server);

        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            MONEY_BAR.addPlayer(p);
            if (!state.styleLocked && tickCounter % 5 == 0) {
                checkExclusiveEggPick(p, state);
            }
        }

        // Vẽ khung preview bằng hạt xanh
        if (tickCounter % 4 == 0) {
            Iterator<Map.Entry<UUID, PendingPreview>> it = PREVIEWS.entrySet().iterator();
            while (it.hasNext()) {
                PendingPreview pv = it.next().getValue();
                pv.ttl -= 4;
                if (pv.ttl <= 0) { it.remove(); continue; }
                for (int x = -5; x <= 5; x += 2) {
                    for (int z = -7; z <= 8; z += 3) {
                        if (Math.abs(x) >= 4 || z <= -6 || z >= 7) {
                            pv.world.spawnParticles(PREVIEW_PARTICLE, pv.origin.getX() + x + 0.5, pv.origin.getY() + 0.3, pv.origin.getZ() + z + 0.5, 1, 0, 0, 0, 0);
                            pv.world.spawnParticles(PREVIEW_PARTICLE, pv.origin.getX() + x + 0.5, pv.origin.getY() + 3.8, pv.origin.getZ() + z + 0.5, 1, 0, 0, 0, 0);
                        }
                    }
                }
            }
        }

        if (state.branches.isEmpty()) return;
        ServerWorld world = server.getOverworld();

        long day = world.getTimeOfDay() / 24000L;
        if (day != state.lastDay) {
            state.lastDay = day;
            for (BranchData b : state.branches) b.customersToday = 0;
            state.markDirty();
            updateHud(state);
        }

        // Xử lý từng chi nhánh độc lập
        for (BranchData b : state.branches) {
            int maxCustomers = (b.level == 1 ? 3 : (b.level == 2 ? 7 : 14)) + (state.hasMarketing ? 3 : 0);

            if (tickCounter % 200 == 0 && b.customersToday < maxCustomers) {
                Box search = new Box(b.origin).expand(52);
                List<VillagerEntity> villagers = world.getEntitiesByClass(VillagerEntity.class, search,
                        v -> !v.isAiDisabled() && !BUYING_VILLAGERS.containsKey(v.getUuid()));
                if (!villagers.isEmpty()) {
                    VillagerEntity buyer = villagers.get(0);
                    boolean vip = RANDOM.nextInt(state.hasMarketing ? 4 : 8) == 0;
                    BUYING_VILLAGERS.put(buyer.getUuid(), vip);
                    buyer.setCustomName(vip
                            ? Text.literal("⭐ Khách VIP (Trả x3 Tiền!)").formatted(Formatting.GOLD, Formatting.BOLD)
                            : Text.literal("☕ Mua Laura Coffee (CN #" + b.id + ")").formatted(Formatting.AQUA));
                    buyer.setCustomNameVisible(true);
                    buyer.getNavigation().startMovingTo(b.origin.getX() + 0.5, b.origin.getY(), b.origin.getZ() - 1.8, 0.65);
                    b.customersToday++;
                    state.markDirty();
                    updateHud(state);
                }
            }

            // Nhân viên chi nhánh tự động bán hàng
            if (b.hasStaff && tickCounter % 45 == 0) {
                Box shopBox = new Box(b.origin).expand(7);
                List<VillagerEntity> waiting = world.getEntitiesByClass(VillagerEntity.class, shopBox,
                        v -> BUYING_VILLAGERS.containsKey(v.getUuid()));
                if (!waiting.isEmpty()) {
                    completeSale(server, world, waiting.get(0), null);
                }
            }

            // Máy sản xuất của chi nhánh tự tặng 1 gói mỗi 30 giây
            if (b.hasFactory && tickCounter % 600 == 0) {
                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                    p.getInventory().insertStack(new ItemStack(ModItems.LAURA_COFFEE_PACKET, 1));
                    p.sendMessage(Text.literal("🏭 Chi nhánh #" + b.id + " vừa sản xuất +1 Gói Laura Coffee!").formatted(Formatting.GOLD), true);
                }
            }
        }
    }

    private static void checkExclusiveEggPick(ServerPlayerEntity player, ShopState state) {
        Item chosen = null;
        for (int i = 0; i < player.getInventory().size(); i++) {
            Item item = player.getInventory().getStack(i).getItem();
            if (item instanceof ShopEggItem egg && !egg.isBranchEgg()) {
                chosen = item;
                break;
            }
        }
        if (chosen != null) {
            state.styleLocked = true;
            state.selectedStyle = ((ShopEggItem) chosen).getStyle().name();
            state.markDirty();
            removeAllStarterEggs(player, chosen);
            player.sendMessage(Text.literal("✔ Đã chọn " + ((ShopEggItem) chosen).getStyle().getDisplayName() + "! 2 kiểu kia đã biến mất. Gõ 'da san sang' lên chat để tới làng!").formatted(Formatting.YELLOW), false);
        }
    }

    private static void removeAllStarterEggs(ServerPlayerEntity player, Item keep) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (st.getItem() instanceof ShopEggItem egg && !egg.isBranchEgg() && st.getItem() != keep) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
            }
        }
        ServerWorld world = player.getServerWorld();
        BlockPos pPos = player.getBlockPos();
        for (int x = -6; x <= 6; x++) {
            for (int y = -3; y <= 3; y++) {
                for (int z = -6; z <= 6; z++) {
                    if (world.getBlockEntity(pPos.add(x, y, z)) instanceof ChestBlockEntity chest) {
                        for (int s = 0; s < chest.size(); s++) {
                            if (chest.getStack(s).getItem() instanceof ShopEggItem egg && !egg.isBranchEgg()) {
                                chest.setStack(s, ItemStack.EMPTY);
                            }
                        }
                    }
                }
            }
        }
    }

    public static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
        if (world.isClient || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp)) {
            return ActionResult.PASS;
        }
        if (!(entity instanceof VillagerEntity villager)) return ActionResult.PASS;

        if (villager.hasCustomName() && villager.getCustomName().getString().contains("Quản Lý Chi Nhánh")) {
            BranchData nearest = findNearestBranch(sp.getServer(), villager.getBlockPos());
            if (nearest != null) openUpgradeMenu(sp, nearest);
            return ActionResult.SUCCESS;
        }

        if (BUYING_VILLAGERS.containsKey(villager.getUuid()) && sp.getMainHandStack().isOf(ModItems.LAURA_COFFEE_CUP)) {
            if (!sp.getAbilities().creativeMode) sp.getMainHandStack().decrement(1);
            completeSale(sp.getServer(), (ServerWorld) world, villager, sp);
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    private static BranchData findNearestBranch(MinecraftServer server, BlockPos pos) {
        if (server == null) return null;
        ShopState state = ShopState.get(server);
        return state.branches.stream()
                .min(Comparator.comparingDouble(b -> b.origin.getSquaredDistance(pos)))
                .orElse(null);
    }

    private static void completeSale(MinecraftServer server, ServerWorld world, VillagerEntity villager, ServerPlayerEntity seller) {
        boolean vip = Boolean.TRUE.equals(BUYING_VILLAGERS.remove(villager.getUuid()));
        villager.setCustomName(null);
        villager.setCustomNameVisible(false);

        int reward = vip ? 150 : 50;
        int bills = vip ? 3 : 1;
        addMoney(server, reward);
        if (seller != null) {
            ItemStack bill = new ItemStack(ModItems.CASH_BILL, bills);
            if (!seller.getInventory().insertStack(bill)) seller.dropItem(bill, false);
            seller.sendMessage(Text.literal((vip ? "⭐ Đã phục vụ KHÁCH VIP (+" : "💵 Đã bán 1 ly Laura Coffee (+") + reward + " Xu)!").formatted(Formatting.GREEN), true);
        }
        world.spawnParticles(ParticleTypes.HEART, villager.getX(), villager.getY() + 1.8, villager.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
        world.playSound(null, villager.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.NEUTRAL, 1.0f, 1.2f);
    }

    private static void openUpgradeMenu(ServerPlayerEntity player, BranchData b) {
        ShopState state = ShopState.get(player.getServer());
        player.sendMessage(Text.literal("════ ⚙ QUẢN LÝ CHI NHÁNH #" + b.id + " (Quỹ: " + state.money + " Xu) ════").formatted(Formatting.GOLD, Formatting.BOLD), false);

        player.sendMessage(Text.literal("1. Nâng Cấp Quán -> Cấp " + (b.level + 1) + " (150 Xu) ")
                .append(btn("[ MUA ]", "/laurashop branch " + b.id + " upgrade")), false);
        player.sendMessage(Text.literal("2. Mua Máy Pha Tự Động (100 Xu) ")
                .append(btn("[ MUA ]", "/laurashop branch " + b.id + " brewer")), false);
        player.sendMessage(Text.literal("3. Lắp Máy Sản Xuất Cà Phê (250 Xu) ")
                .append(btn(b.hasFactory ? "[ ĐÃ CÓ ]" : "[ MUA ]", "/laurashop branch " + b.id + " factory")), false);
        player.sendMessage(Text.literal("4. Thuê Nhân Viên Bán Hàng cho CN #" + b.id + " (200 Xu) ")
                .append(btn(b.hasStaff ? "[ ĐÃ THUÊ ]" : "[ THUÊ ]", "/laurashop branch " + b.id + " staff")), false);
        player.sendMessage(Text.literal("5. Thuê Bảo Vệ Đánh Quái cho CN #" + b.id + " (180 Xu) ")
                .append(btn(b.hasGuard ? "[ ĐÃ THUÊ ]" : "[ THUÊ ]", "/laurashop branch " + b.id + " guard")), false);
        player.sendMessage(Text.literal("6. Quảng Cáo Thu Hút Khách VIP (300 Xu) ")
                .append(btn(state.hasMarketing ? "[ ĐÃ BẬT ]" : "[ MUA ]", "/laurashop branch " + b.id + " marketing")), false);
        player.sendMessage(Text.literal("7. Mở Chi Nhánh Mới quanh làng (500 Xu) ")
                .append(btn("[ MỞ CHI NHÁNH ]", "/laurashop branch " + b.id + " new_branch")), false);
    }

    private static MutableText btn(String label, String cmd) {
        return Text.literal(label).formatted(Formatting.GREEN, Formatting.BOLD)
                .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)));
    }

    public static void handleBranchAction(ServerPlayerEntity player, int branchId, String action) {
        ShopState state = ShopState.get(player.getServer());
        BranchData b = state.branches.stream().filter(br -> br.id == branchId).findFirst().orElse(null);
        if (b == null) return;

        switch (action) {
            case "upgrade" -> {
                if (b.level >= 3) { player.sendMessage(Text.literal("✔ Chi nhánh #" + b.id + " đã đạt Cấp 3 tối đa!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 150) { player.sendMessage(Text.literal("✖ Cần 150 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 150;
                b.level++;
                ShopBuilder.buildShop(player.getServerWorld(), b.origin, ShopStyle.valueOf(b.style), b.level, b.id);
                player.sendMessage(Text.literal("🎉 Đã nâng cấp Chi Nhánh #" + b.id + " lên Cấp " + b.level + "!").formatted(Formatting.GREEN, Formatting.BOLD), false);
            }
            case "brewer" -> {
                if (state.money < 100) { player.sendMessage(Text.literal("✖ Cần 100 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 100;
                player.getInventory().insertStack(new ItemStack(ModItems.COFFEE_BREWER_ITEM));
                player.sendMessage(Text.literal("⚙ Đã mua Máy Pha Cà Phê Tự Động!").formatted(Formatting.GREEN), false);
            }
            case "factory" -> {
                if (b.hasFactory) { player.sendMessage(Text.literal("✔ Chi nhánh này đã có Máy Sản Xuất!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 250) { player.sendMessage(Text.literal("✖ Cần 250 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 250;
                b.hasFactory = true;
                player.sendMessage(Text.literal("🏭 Đã lắp Máy Sản Xuất cho Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "staff" -> {
                if (b.hasStaff) { player.sendMessage(Text.literal("✔ Chi nhánh này đã có Nhân Viên!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 200) { player.sendMessage(Text.literal("✖ Cần 200 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 200;
                b.hasStaff = true;
                VillagerEntity staff = EntityType.VILLAGER.create(player.getServerWorld());
                if (staff != null) {
                    staff.refreshPositionAndAngles(b.origin.getX() + 0.5, b.origin.getY(), b.origin.getZ() + 1.5, 0, 0);
                    staff.setAiDisabled(true);
                    staff.setInvulnerable(true);
                    staff.setVillagerData(staff.getVillagerData().withProfession(VillagerProfession.CLERIC));
                    staff.setCustomName(Text.literal("☕ Nhân Viên CN #" + b.id).formatted(Formatting.AQUA, Formatting.BOLD));
                    staff.setCustomNameVisible(true);
                    player.getServerWorld().spawnEntity(staff);
                }
                player.sendMessage(Text.literal("👨‍🍳 Đã thuê Nhân Viên cho Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "guard" -> {
                if (b.hasGuard) { player.sendMessage(Text.literal("✔ Chi nhánh này đã có Bảo Vệ!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 180) { player.sendMessage(Text.literal("✖ Cần 180 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 180;
                b.hasGuard = true;
                IronGolemEntity guard = EntityType.IRON_GOLEM.create(player.getServerWorld());
                if (guard != null) {
                    guard.setPlayerCreated(true);
                    guard.refreshPositionAndAngles(b.origin.getX() + 0.5, b.origin.getY(), b.origin.getZ() - 5.5, 0, 0);
                    guard.setCustomName(Text.literal("🛡 Bảo Vệ CN #" + b.id).formatted(Formatting.BLUE, Formatting.BOLD));
                    guard.setCustomNameVisible(true);
                    player.getServerWorld().spawnEntity(guard);
                }
                player.sendMessage(Text.literal("🛡 Đã thuê Bảo Vệ gác trước Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "marketing" -> {
                if (state.hasMarketing) { player.sendMessage(Text.literal("✔ Đã bật Quảng Cáo toàn chuỗi!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 300) { player.sendMessage(Text.literal("✖ Cần 300 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 300;
                state.hasMarketing = true;
                player.sendMessage(Text.literal("📢 Đã chạy Quảng Cáo! Khách VIP và dân làng sẽ kéo tới đông hơn!").formatted(Formatting.GREEN), false);
            }
            case "new_branch" -> {
                if (state.money < 500) { player.sendMessage(Text.literal("✖ Cần 500 Xu để mở thêm Chi Nhánh mới!").formatted(Formatting.RED), false); return; }
                state.money -= 500;
                player.getInventory().insertStack(new ItemStack(ModItems.BRANCH_EGG));
                player.sendMessage(Text.literal("🏪 Đã mua Giấy Phép Chi Nhánh Mới! Hãy mang Trứng Chi Nhánh đi đặt ở chỗ khác trong làng!").formatted(Formatting.GOLD, Formatting.BOLD), false);
            }
        }
        state.markDirty();
        updateHud(state);
    }

    public static void addMoney(MinecraftServer server, int delta) {
        if (server == null) return;
        ShopState state = ShopState.get(server);
        state.money += delta;
        state.markDirty();
        updateHud(state);
    }

    private static void updateHud(ShopState state) {
        int totalToday = state.branches.stream().mapToInt(b -> b.customersToday).sum();
        MONEY_BAR.setName(Text.literal("💰 Quỹ: " + state.money + " Xu  |  🏪 Chi nhánh: " + state.branches.size() + "  |  👥 Khách hôm nay: " + totalToday)
                .formatted(Formatting.GOLD, Formatting.BOLD));
    }

    private static class PendingPreview {
        final ServerWorld world;
        final BlockPos origin;
        final ShopStyle style;
        final boolean isBranchEgg;
        int ttl;

        PendingPreview(ServerWorld world, BlockPos origin, ShopStyle style, boolean isBranchEgg, int ttl) {
            this.world = world;
            this.origin = origin;
            this.style = style;
            this.isBranchEgg = isBranchEgg;
            this.ttl = ttl;
        }
    }
}
