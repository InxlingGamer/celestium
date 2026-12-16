package net.inklinggamer.celestium.client.xray;

import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;

/** Everything the in-game tests need that is named differently in other Minecraft versions, so the tests can be shared. */
public final class GameVersion {
    public static final EntityType<Cow> COW = EntityTypes.COW;
    public static final EntityType<Pig> PIG = EntityTypes.PIG;
    public static final EntityType<Horse> HORSE = EntityTypes.HORSE;
    public static final EntityType<Warden> WARDEN = EntityTypes.WARDEN;

    private GameVersion() {
    }

    public interface TextVisitor {
        void visit(Style style, String text);
    }

    interface LevelDrawing {
        void draw(PoseStack poses, Vec3 camera, SubmitNodeCollector collector);
    }

    public static Screen screen(Minecraft client) {
        return client.gui.screen();
    }

    public static void setScreen(Minecraft client, Screen screen) {
        client.gui.setScreen(screen);
    }

    public static Object hud(Minecraft client) {
        return client.gui.hud;
    }

    public static void setOverlayMessage(Minecraft client, Component message) {
        client.gui.hud.setOverlayMessage(message, false);
    }

    public static void extractHud(Minecraft client, GuiGraphicsExtractor graphics) {
        client.gui.hud.extractRenderState(graphics, DeltaTracker.ONE);
    }

    public static void visitText(Component component, TextVisitor visitor) {
        component.visit((style, text) -> {
            visitor.visit(style, text);
            return Optional.empty();
        }, Style.EMPTY);
    }

    public static void waitForChunksRender(TestSingleplayerContext world) {
        world.getConnection().waitForChunksRender();
    }

    static Path takeScreenshot(ClientGameTestContext context, String name) {
        return context.takeScreenshot(name);
    }

    static void registerLevelDrawing(LevelDrawing drawing) {
        LevelRenderEvents.END_MAIN.register(context -> drawing.draw(
                context.poseStack(), context.levelState().cameraRenderState.pos, context.submitNodeCollector()));
    }

    static RenderType visionLines(String name) {
        return RenderType.create(name, RenderSetup.builder(CelestiumXrayRenderer.pipeline()).createRenderSetup());
    }
}
