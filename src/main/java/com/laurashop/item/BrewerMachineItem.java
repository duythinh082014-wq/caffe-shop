package com.laurashop.item;

import com.laurashop.shop.BrewAnimationManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class BrewerMachineItem extends Item {
    public BrewerMachineItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity player)) {
            return TypedActionResult.success(stack);
        }
        PlayerInventory inv = player.getInventory();
        int pktSlot = findSlot(inv, ModItems.LAURA_COFFEE_PACKET);
        int cupSlot = findSlot(inv, ModItems.GLASS_CUP);
        if (pktSlot == -1 || cupSlot == -1) {
            player.sendMessage(Text.literal("⚙ Máy Pha Tự Động cần: 1 Gói Laura Coffee + 1 Cốc Thủy Tinh!").formatted(Formatting.RED), true);
            return TypedActionResult.fail(stack);
        }
        if (!player.getAbilities().creativeMode) {
            inv.getStack(pktSlot).decrement(1);
            inv.getStack(cupSlot).decrement(1);
        }
        BrewAnimationManager.startBrewing(player, true);
        return TypedActionResult.success(stack);
    }

    private int findSlot(PlayerInventory inv, Item item) {
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).isOf(item)) return i;
        }
        return -1;
    }
}
