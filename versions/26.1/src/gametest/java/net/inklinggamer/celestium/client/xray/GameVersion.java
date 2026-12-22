package net.inklinggamer.celestium.client.xray;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;

/** Everything the in-game tests need that is named differently in other Minecraft versions, so the tests can be shared. */
public final class GameVersion {
    public static final EntityType<Cow> COW = EntityType.COW;
    public static final EntityType<Pig> PIG = EntityType.PIG;
    public static final EntityType<Horse> HORSE = EntityType.HORSE;
    public static final EntityType<Warden> WARDEN = EntityType.WARDEN;

    public static final EntityType<? extends net.minecraft.world.entity.Mob> ZOMBIE = EntityType.ZOMBIE;

    private GameVersion() {
    }

    public interface TextVisitor {
        void visit(Style style, String text);
    }

    interface LevelDrawing {
        void draw(PoseStack poses, Vec3 camera, SubmitNodeCollector collector);
    }

    public static Screen screen(Minecraft client) {
        return client.screen;
    }

    public static void setScreen(Minecraft client, Screen screen) {
        client.setScreen(screen);
    }

    public static Object hud(Minecraft client) {
        return client.gui;
    }

    public static void setOverlayMessage(Minecraft client, Component message) {
        client.gui.setOverlayMessage(message, false);
    }

    public static void extractHud(Minecraft client, GuiGraphicsExtractor graphics) {
        client.gui.extractRenderState(graphics, DeltaTracker.ONE);
    }

    public static void clearToasts(Minecraft client) {
        client.getToastManager().clear();
    }

    /** What the game sends again and again while a key is held. */
    public static KeyEvent repeatedKey(int key) {
        return new KeyEvent(key, 0, 0);
    }

    public static void onSound(Minecraft client, Consumer<SoundInstance> listener) {
        client.getSoundManager().addListener((sound, events, range) -> listener.accept(sound));
    }

    public static void visitText(Component component, TextVisitor visitor) {
        component.visit((style, text) -> {
            visitor.visit(style, text);
            return Optional.empty();
        }, Style.EMPTY);
    }

    public static void waitForChunksRender(TestSingleplayerContext world) {
        world.getClientLevel().waitForChunksRender();
    }

    /** With Sodium, the extra frame that the test tool draws for its pictures crashes on 26.1. The game's own F2 key draws none. */
    public static Path takeScreenshot(ClientGameTestContext context, String name) {
        if (!FabricLoader.getInstance().isModLoaded("sodium")) {
            return context.takeScreenshot(name);
        }
        Path folder = FabricLoader.getInstance().getGameDir().resolve("screenshots");
        Set<Path> before = pictures(folder);
        context.getInput().pressKey(options -> options.keyScreenshot);
        for (int waited = 0; waited < 100; waited++) {
            context.waitTick();
            Set<Path> added = pictures(folder);
            added.removeAll(before);
            if (!added.isEmpty()) {
                context.waitTicks(10);
                // The message about the saved picture stays visible even with hidden chat, and would be part of the next pictures.
                context.runOnClient(client -> client.gui.getChat().clearMessages(false));
                return added.iterator().next();
            }
        }
        throw new AssertionError("F2 saved no screenshot for " + name);
    }

    private static Set<Path> pictures(Path folder) {
        if (!Files.isDirectory(folder)) {
            return new HashSet<>();
        }
        try (var files = Files.list(folder)) {
            return files.filter(file -> file.toString().endsWith(".png")).collect(Collectors.toCollection(HashSet::new));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static void registerLevelDrawing(LevelDrawing drawing) {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> drawing.draw(
                context.poseStack(), context.levelState().cameraRenderState.pos, context.submitNodeCollector()));
    }

    static RenderType visionLines(String name) {
        return RenderType.create(name, RenderSetup.builder(CelestiumXrayRenderer.pipeline()).createRenderSetup());
    }
}
