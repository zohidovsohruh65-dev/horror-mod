package dev.horrormod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.World;

import java.util.ArrayList;

public class HorrorMod implements ModInitializer {
    public static final Identifier TOGGLE = new Identifier("horrormod", "toggle_abyss");
    public static final Identifier ABYSS_ID = new Identifier("horrormod", "abyss");
    private static final RegistryKey<World> ABYSS = RegistryKey.of(Registry.DIMENSION, ABYSS_ID);
    // сюда записываем, откуда игрока забрали
    private static final String TAG = "horror_return;";

    // решётка: расстояние между балками, размер в стороны и по высоте
    private static final int STEP = 8;
    private static final int SIDE = 48;
    private static final int TALL = 24;
    private static final int CENTER_Y = 64;

    @Override
    public void onInitialize() {
        ServerPlayNetworking.registerGlobalReceiver(TOGGLE, (server, player, handler, buf, sender) ->
                server.execute(() -> toggle(server, player)));

        // если упал вниз, возвращаем на решётку, чтобы не потерять вещи
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (player.world.getRegistryKey().equals(ABYSS) && player.getY() < CENTER_Y - TALL - 10) {
                    toStart((ServerWorld) player.world, player);
                }
            }
        });
    }

    private static void toggle(MinecraftServer server, ServerPlayerEntity player) {
        if (player.world.getRegistryKey().equals(ABYSS)) {
            goBack(server, player);
            return;
        }
        ServerWorld abyss = server.getWorld(ABYSS);
        if (abyss == null) return;
        forget(player);
        player.addScoreboardTag(TAG + player.world.getRegistryKey().getValue() + ";"
                + player.getX() + ";" + player.getY() + ";" + player.getZ());
        player.stopRiding();
        build(abyss);
        toStart(abyss, player);
    }

    private static void toStart(ServerWorld abyss, ServerPlayerEntity player) {
        player.fallDistance = 0;
        player.setVelocity(0, 0, 0);
        player.teleport(abyss, 4.5, CENTER_Y + 1, 0.5, 45.0F, 10.0F);
    }

    private static void goBack(MinecraftServer server, ServerPlayerEntity player) {
        for (String tag : player.getScoreboardTags()) {
            if (!tag.startsWith(TAG)) continue;
            String[] p = tag.split(";");
            ServerWorld world = server.getWorld(RegistryKey.of(Registry.DIMENSION, new Identifier(p[1])));
            if (world == null) break;
            forget(player);
            player.fallDistance = 0;
            player.teleport(world, Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4]),
                    player.yaw, player.pitch);
            return;
        }
        ServerWorld overworld = server.getOverworld();
        BlockPos spawn = overworld.getSpawnPos();
        player.fallDistance = 0;
        player.teleport(overworld, spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0.0F, 0.0F);
    }

    private static void forget(ServerPlayerEntity player) {
        for (String tag : new ArrayList<>(player.getScoreboardTags())) {
            if (tag.startsWith(TAG)) player.removeScoreboardTag(tag);
        }
    }

    // строим решётку (если уже стоит, то только чиним дырки)
    private static void build(ServerWorld world) {
        BlockState block = Blocks.PURPLE_GLAZED_TERRACOTTA.getDefaultState();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = -SIDE; x <= SIDE; x++) {
            for (int y = -TALL; y <= TALL; y++) {
                for (int z = -SIDE; z <= SIDE; z++) {
                    int lines = 0;
                    if (x % STEP == 0) lines++;
                    if (y % STEP == 0) lines++;
                    if (z % STEP == 0) lines++;
                    if (lines < 2) continue;
                    pos.set(x, CENTER_Y + y, z);
                    if (world.getBlockState(pos).isAir()) world.setBlockState(pos, block, 2);
                }
            }
        }
    }
}
