package dev.horrormod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

public class HorrorClient implements ClientModInitializer {
    // как часто пугать, в секундах (20 тиков = 1 секунда)
    private static final int MIN_SECONDS = 300;
    private static final int MAX_SECONDS = 420;
    // сколько тиков картинка висит на экране
    private static final int SHOW_TICKS = 30;

    // размер картинки scare.png: если поменяешь картинку, поменяй и эти числа
    private static final int IMAGE_WIDTH = 415;
    private static final int IMAGE_HEIGHT = 739;

    private static final Identifier IMAGE = new Identifier("horrormod", "textures/scare.png");
    private static final SoundEvent SCREAM = new SoundEvent(new Identifier("horrormod", "scream"));

    private static final int BACKGROUND = 0x150103;

    // второй скример: один раз в новом мире, на 30-90 секунде игры
    private static final Identifier HELLO_IMAGE = new Identifier("horrormod", "textures/hello.png");
    private static final int HELLO_WIDTH = 548;
    private static final int HELLO_HEIGHT = 559;
    private static final int HELLO_FROM = 30 * 20;
    private static final int HELLO_TO = 90 * 20;

    private long helloAt = -1;
    private boolean helloDone;
    private boolean showingHello;
    private int chatTicks;

    // что пишет в чат до и после телепорта
    private static final String BEFORE_TEXT = "я тебя вижу";
    private static final String AFTER_TEXT = "не ищи меня, а то я буду искать тебя";
    // сколько тиков от начала скримера до телепорта
    private static final int TELEPORT_DELAY = SHOW_TICKS + 70;

    private int teleportTicks;
    private int arriveTicks;
    private boolean expectArrival;

    private final Random random = new Random();
    private int waitTicks;
    private int showTicks;

    @Override
    public void onInitializeClient() {
        // кнопка K — проверить скример сразу
        KeyBinding testKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.horrormod.test", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.misc"));
        // кнопка L — проверить скример hello
        KeyBinding helloKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.horrormod.hello", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.misc"));
        schedule();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean test = testKey.wasPressed();
            boolean testHelloPressed = helloKey.wasPressed();
            if (client.world == null) {
                // вышли из мира: всё сбрасываем
                helloAt = -1;
                helloDone = false;
                chatTicks = 0;
                showTicks = 0;
                teleportTicks = 0;
                arriveTicks = 0;
                expectArrival = false;
                schedule();
                return;
            }
            if (client.isPaused()) return;
            if (helloAt < 0) helloAt = HELLO_FROM + random.nextInt(HELLO_TO - HELLO_FROM);
            // сообщение в чат через пару секунд после картинки
            if (chatTicks > 0 && --chatTicks == 0) {
                say(client, "hello");
            }
            boolean inAbyss = client.world.getRegistryKey().getValue().equals(HorrorMod.ABYSS_ID);
            if (teleportTicks > 0) {
                teleportTicks--;
                // картинка пропала: пишем в чат
                if (teleportTicks == TELEPORT_DELAY - SHOW_TICKS - 10) say(client, BEFORE_TEXT);
                if (teleportTicks == 0) {
                    expectArrival = true;
                    ClientPlayNetworking.send(HorrorMod.TOGGLE, PacketByteBufs.empty());
                }
            }
            if (expectArrival && inAbyss) {
                expectArrival = false;
                client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_END_PORTAL_SPAWN, 1.0F));
                arriveTicks = 60;
            }
            if (arriveTicks > 0 && --arriveTicks == 0) say(client, AFTER_TEXT);
            if (showTicks > 0) {
                showTicks--;
                return;
            }
            // в меню и инвентаре не пугаем
            if (client.currentScreen != null) return;
            // время мира идёт с его создания и стоит на паузе
            long age = client.world.getTime();
            boolean newWorld = !helloDone && age >= helloAt && age < HELLO_TO + 600;
            if (testHelloPressed || newWorld) {
                helloDone = true;
                showingHello = true;
                chatTicks = SHOW_TICKS + 40;
                play(client);
            } else {
                if (inAbyss) {
                    // в измерении таймер стоит, K возвращает назад
                    if (test) ClientPlayNetworking.send(HorrorMod.TOGGLE, PacketByteBufs.empty());
                } else if (teleportTicks == 0 && !expectArrival && (test || --waitTicks <= 0)) {
                    showingHello = false;
                    scare(client);
                    teleportTicks = TELEPORT_DELAY;
                }
            }
        });

        HudRenderCallback.EVENT.register((matrices, delta) -> {
            if (showTicks > 0) draw(matrices);
        });
    }

    private void say(MinecraftClient client, String text) {
        client.inGameHud.getChatHud().addMessage(new LiteralText(text));
    }

    private void schedule() {
        waitTicks = (MIN_SECONDS + random.nextInt(MAX_SECONDS - MIN_SECONDS + 1)) * 20;
    }

    private void scare(MinecraftClient client) {
        play(client);
        schedule();
    }

    private void play(MinecraftClient client) {
        showTicks = SHOW_TICKS;
        client.getSoundManager().play(PositionedSoundInstance.master(SCREAM, 1.0F));
    }

    private void draw(MatrixStack matrices) {
        MinecraftClient client = MinecraftClient.getInstance();
        int screenW = client.getWindow().getScaledWidth();
        int screenH = client.getWindow().getScaledHeight();

        // тёмный фон на весь экран, картинка по центру, немного трясётся
        DrawableHelper.fill(matrices, 0, 0, screenW, screenH, 0xFF000000 | (showingHello ? 0xFFFFFF : BACKGROUND));
        int imageW = showingHello ? HELLO_WIDTH : IMAGE_WIDTH;
        int imageH = showingHello ? HELLO_HEIGHT : IMAGE_HEIGHT;
        // вписываем картинку в экран целиком, чтобы надпись не обрезалась
        int h = Math.min(screenH, screenW * imageH / imageW);
        int w = h * imageW / imageH;
        int x = (screenW - w) / 2 + random.nextInt(9) - 4;
        int y = (screenH - h) / 2 + random.nextInt(9) - 4;
        client.getTextureManager().bindTexture(showingHello ? HELLO_IMAGE : IMAGE);
        DrawableHelper.drawTexture(matrices, x, y, 0.0F, 0.0F, w, h, w, h);
    }
}
