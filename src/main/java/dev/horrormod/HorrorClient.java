package dev.horrormod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

public class HorrorClient implements ClientModInitializer {
    // как часто пугать, в секундах (20 тиков = 1 секунда)
    private static final int MIN_SECONDS = 180;
    private static final int MAX_SECONDS = 600;
    // сколько тиков картинка висит на экране
    private static final int SHOW_TICKS = 30;

    // размер картинки scare.png: если поменяешь картинку, поменяй и эти числа
    private static final int IMAGE_WIDTH = 415;
    private static final int IMAGE_HEIGHT = 739;

    private static final Identifier IMAGE = new Identifier("horrormod", "textures/scare.png");
    private static final SoundEvent SCREAM = new SoundEvent(new Identifier("horrormod", "scream"));

    private static final int BACKGROUND = 0x150103;

    private final Random random = new Random();
    private int waitTicks;
    private int showTicks;

    @Override
    public void onInitializeClient() {
        // кнопка K — проверить скример сразу
        KeyBinding testKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.horrormod.test", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.misc"));
        schedule();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean test = testKey.wasPressed();
            if (client.world == null || client.isPaused()) return;
            if (showTicks > 0) {
                showTicks--;
                return;
            }
            // в меню и инвентаре не пугаем
            if (client.currentScreen != null) return;
            if (test || --waitTicks <= 0) scare(client);
        });

        HudRenderCallback.EVENT.register((matrices, delta) -> {
            if (showTicks > 0) draw(matrices);
        });
    }

    private void schedule() {
        waitTicks = (MIN_SECONDS + random.nextInt(MAX_SECONDS - MIN_SECONDS + 1)) * 20;
    }

    private void scare(MinecraftClient client) {
        showTicks = SHOW_TICKS;
        client.getSoundManager().play(PositionedSoundInstance.master(SCREAM, 1.0F));
        schedule();
    }

    private void draw(MatrixStack matrices) {
        MinecraftClient client = MinecraftClient.getInstance();
        int screenW = client.getWindow().getScaledWidth();
        int screenH = client.getWindow().getScaledHeight();

        // тёмный фон на весь экран, картинка по центру, немного трясётся
        DrawableHelper.fill(matrices, 0, 0, screenW, screenH, 0xFF000000 | BACKGROUND);
        int h = screenH;
        int w = h * IMAGE_WIDTH / IMAGE_HEIGHT;
        int x = (screenW - w) / 2 + random.nextInt(9) - 4;
        int y = random.nextInt(9) - 4;
        client.getTextureManager().bindTexture(IMAGE);
        DrawableHelper.drawTexture(matrices, x, y, 0.0F, 0.0F, w, h, w, h);
    }
}
