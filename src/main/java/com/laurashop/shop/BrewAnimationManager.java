package com.laurashop.shop;

import com.laurashop.item.ModItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class BrewAnimationManager {
    private static final Map<UUID, BrewSession> SESSIONS = new HashMap<>();
    private static final DustParticleEffect COFFEE_DUST = new DustParticleEffect(new Vector3f(0.45f, 0.24f, 0.08f), 1.3f);

    public static boolean isBrewing(ServerPlayerEntity player) {
        return SESSIONS.containsKey(player.getUuid());
    }

    public static void startBrewing(ServerPlayerEntity player, boolean fastMachine) {
        ServerWorld world = player.getServerWorld();
        Vec3d look = player.getRotationVector();
        Vec3d pos = player.getPos().add(look.x * 1.4, 0.2, look.z * 1.4);

        ArmorStandEntity stand = new ArmorStandEntity(world, pos.x, pos.y, pos.z);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        stand.setInvulnerable(true);
        stand.setSilent(true);
        stand.equipStack(EquipmentSlot.HEAD, new ItemStack(ModItems.GLASS_CUP));
        world.spawnEntity(stand);

        world.playSound(null, player.getBlockPos(), SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.PLAYERS, 1.0f, 1.1f);
        SESSIONS.put(player.getUuid(), new BrewSession(world, stand, player.getUuid(), fastMachine ? 15 : 40));
    }

    public static void tickServer(MinecraftServer server) {
        Iterator<Map.Entry<UUID, BrewSession>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            BrewSession session = it.next().getValue();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerId);
            if (player == null || !session.stand.isAlive()) {
                if (session.stand.isAlive()) session.stand.remove(Entity.RemovalReason.DISCARDED);
                it.remove();
                continue;
            }
            session.tick++;
            ServerWorld world = session.world;
            Vec3d look = player.getRotationVector();
            double tx = player.getX() + look.x * 1.35;
            double ty = player.getY() + 0.15;
            double tz = player.getZ() + look.z * 1.35;
            session.stand.refreshPositionAndAngles(tx, ty, tz, session.tick * 20.0f, 0.0f);
            double cupY = ty + 1.55;

            if (session.tick < session.maxTicks / 2) {
                world.spawnParticles(ParticleTypes.DRIPPING_WATER, tx, cupY + 0.35, tz, 3, 0.06, 0.05, 0.06, 0.01);
                world.spawnParticles(COFFEE_DUST, tx, cupY + 0.25, tz, 4, 0.08, 0.08, 0.08, 0.01);
            } else if (session.tick < session.maxTicks) {
                if (session.tick == session.maxTicks / 2) {
                    session.stand.equipStack(EquipmentSlot.HEAD, new ItemStack(ModItems.LAURA_COFFEE_CUP));
                }
                world.spawnParticles(COFFEE_DUST, tx, cupY + 0.15, tz, 2, 0.1, 0.05, 0.1, 0.0);
            } else {
                world.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, tx, cupY + 0.3, tz, 6, 0.05, 0.1, 0.05, 0.02);
                world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.9f, 1.3f);
                ItemStack cup = new ItemStack(ModItems.LAURA_COFFEE_CUP);
                if (!player.getInventory().insertStack(cup)) player.dropItem(cup, false);
                player.sendMessage(Text.literal("☕ Pha xong Ly Laura Coffee!").formatted(Formatting.GREEN), true);
                session.stand.remove(Entity.RemovalReason.DISCARDED);
                it.remove();
            }
        }
    }

    private static class BrewSession {
        final ServerWorld world;
        final ArmorStandEntity stand;
        final UUID playerId;
        final int maxTicks;
        int tick = 0;

        BrewSession(ServerWorld world, ArmorStandEntity stand, UUID playerId, int maxTicks) {
            this.world = world;
            this.stand = stand;
            this.playerId = playerId;
            this.maxTicks = maxTicks;
        }
    }
}
