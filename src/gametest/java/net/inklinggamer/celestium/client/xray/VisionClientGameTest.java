package net.inklinggamer.celestium.client.xray;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.CameraType;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.lang.reflect.Field;

/** Disposable-world runtime checks and native screenshots; never included in the production JAR. */
public final class VisionClientGameTest implements FabricClientGameTest {
    private static final List<Double> FRAMES = new ArrayList<>();
    private static boolean measuring;
    private static long previousFrame;
    @Override public void runTest(ClientGameTestContext context) {
        GameVersion.registerLevelDrawing(VisionReferenceRenderer::render);
        LevelRenderEvents.END_MAIN.register(render -> {
            long now = System.nanoTime();
            if(measuring && previousFrame != 0) FRAMES.add((now - previousFrame)/1e6);
            previousFrame = now;
        });
        context.runOnClient(client -> {
            client.options.enableVsync().set(false);
            client.options.framerateLimit().set(260);
            client.options.renderDistance().set(4);
            client.options.pauseOnLostFocus = false;
            client.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
        });
        if(FabricLoader.getInstance().isModLoaded("iris")) context.runOnClient(client -> configureIris(false));
        try(var world=context.worldBuilder().create()) {
            var server=world.getServer();
            server.runCommand("gamemode creative @a");
            server.runCommand("tp @a 0.5 81 -8.5 0 0");
            server.runCommand("fill -17 79 -17 17 79 17 minecraft:stone");
            server.runCommand("fill -10 80 -1 10 83 1 minecraft:stone");
            String[] ores={"coal_ore","deepslate_coal_ore","iron_ore","deepslate_iron_ore","copper_ore","deepslate_copper_ore","gold_ore","deepslate_gold_ore","redstone_ore","deepslate_redstone_ore","lapis_ore","deepslate_lapis_ore","diamond_ore","deepslate_diamond_ore","emerald_ore","deepslate_emerald_ore","nether_gold_ore","nether_quartz_ore","ancient_debris"};
            for(int i=0;i<ores.length;i++) server.runCommand("setblock "+(i-9)+" 81 0 minecraft:"+ores[i]);
            GameVersion.waitForChunksRender(world);
            context.waitTicks(20);
            screenshot(context,"vision-off");
            server.runCommand("item replace entity @a armor.head with celestium:celestium_helmet");
            context.waitFor(client -> client.player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CELESTIUM_HELMET));
            context.runOnClient(client -> {
                // Cold activation: clear prewarming immediately before the real key-binding tick.
                cache().clear();
                net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.x"));
                CelestiumXrayController.tick(client);
                check(count() >= 19,"all ore types visible in first activation tick");
            });
            context.waitTicks(5);
            screenshot(context,"vision-on-first-tick");
            context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            context.waitTicks(3); screenshot(context,"vision-third-person");
            context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
            server.runCommand("setblock 0 81 0 minecraft:stone");
            context.waitTicks(5);
            context.runOnClient(client -> check(count() == 18,"block-update revision removes mined ore"));
            server.runCommand("setblock 0 81 0 minecraft:redstone_ore");
            context.waitTicks(5);
            context.runOnClient(client -> check(count() == 19,"block-update revision adds ore"));
            context.getInput().pressKey(InputConstants.KEY_X);
            context.waitTicks(3);
            screenshot(context,"vision-disabled");
            context.getInput().pressKey(InputConstants.KEY_X);
            context.waitTicks(3);
            context.runOnClient(client -> check(count() == 19,"instant cached reactivation"));
            measurePair(context,"vanilla-or-iris-disabled 19 ores");
            server.runCommand("fill -10 80 -1 10 83 1 minecraft:stone");
            context.waitTicks(10);
            measurePair(context,"vanilla-or-iris-disabled zero ores");
            server.runCommand("fill -5 80 0 4 89 0 minecraft:diamond_ore");
            context.waitTicks(10);
            measurePair(context,"vanilla-or-iris-disabled 100 ores");
            server.runCommand("fill -5 80 0 4 89 9 minecraft:diamond_ore");
            context.waitTicks(20);
            measurePair(context,"vanilla-or-iris-disabled 1000 ores");
            screenshot(context,"vision-1000-ores");
            context.runOnClient(client -> client.player.setYRot(180));
            context.waitTicks(10);
            measurePair(context,"vanilla-or-iris-disabled 1000 ores behind camera");
            context.runOnClient(client -> client.player.setYRot(0));
            context.waitTicks(10);
            if(FabricLoader.getInstance().isModLoaded("iris")) {
                context.runOnClient(client -> configureIris(true));
                context.waitTicks(40);
                measurePair(context,"Complementary Reimagined 1000 ores");
                screenshot(context,"vision-complementary");
                context.runOnClient(client -> configureIris(false));
                context.waitTicks(10);
                screenshot(context,"vision-shader-disabled-again");
            }
            server.runCommand("fill -16 80 -16 16 96 16 minecraft:diamond_ore");
            context.waitTicks(20);
            measurePair(context,"vanilla-or-iris-disabled dense stress");
            server.runCommand("item replace entity @a armor.head with minecraft:air");
            context.waitTicks(5);
            context.runOnClient(client -> check(cache().batches().isEmpty(),"helmet removal clears geometry"));
            server.runCommand("execute in minecraft:the_nether run tp @a 0 80 0");
            context.waitTicks(20);
            context.runOnClient(client -> check(cache().batches().isEmpty(),"dimension change clears old world"));
        }
        context.waitTicks(3);
        context.runOnClient(client -> check(cache().batches().isEmpty(),"disconnect clears cache"));
        java.util.Properties serverOptions=new java.util.Properties();
        serverOptions.setProperty("online-mode","false");
        serverOptions.setProperty("server-port","0");
        try(var dedicated=context.worldBuilder().createServer(serverOptions)) {
            dedicated.runCommand("say Celestium Vision dedicated server startup verified");
        }
        context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
    }
    private static void configureIris(boolean enabled) { useShaderPack(enabled ? "ComplementaryReimagined_r5.9.3.zip" : null); }
    /** Loads a shader pack through Iris, or turns shaders off when the name is null. */
    public static void useShaderPack(String pack) {
        try {
        Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
        Object config = iris.getMethod("getIrisConfig").invoke(null);
        if(pack!=null) config.getClass().getMethod("setShaderPackName",String.class).invoke(config,pack);
        config.getClass().getMethod("setShadersEnabled",boolean.class).invoke(config,pack!=null);
        config.getClass().getMethod("save").invoke(config);
        iris.getMethod("reload").invoke(null);
        Class<?> apiType=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
        Object api=apiType.getMethod("getInstance").invoke(null);
        check((boolean)apiType.getMethod("isShaderPackInUse").invoke(api)==(pack!=null),"shader activation state");
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static void screenshot(ClientGameTestContext context,String name) {
        GameVersion.takeScreenshot(context,(FabricLoader.getInstance().isModLoaded("iris")?"iris-":"vanilla-")+name);
    }
    private static void measurePair(ClientGameTestContext context,String label) {
        measure(context,label+" optimized");
        context.runOnClient(client -> {
            VisionReferenceRenderer.capture(client);
            setEnabled(false);
            VisionReferenceRenderer.active=true;
        });
        context.waitTicks(10);
        measure(context,label+" previous renderer");
        context.runOnClient(client -> {VisionReferenceRenderer.active=false;setEnabled(true);});
        context.waitTicks(10);
    }
    private static void setEnabled(boolean enabled) {
        try{Field field=CelestiumXrayController.class.getDeclaredField("xrayEnabledByPlayer");field.setAccessible(true);field.setBoolean(null,enabled);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void measure(ClientGameTestContext context,String label) {
        context.runOnClient(client -> {FRAMES.clear();previousFrame=0;measuring=true;});
        context.waitTicks(100);
        context.runOnClient(client -> {
            measuring=false; Collections.sort(FRAMES);
            check(!FRAMES.isEmpty(),"render frames recorded");
            int n=FRAMES.size();
            System.out.printf("VISION FRAME TIMES %s n=%d median/p95/p99=%.3f/%.3f/%.3fms%n",label,n,FRAMES.get(n/2),FRAMES.get((int)(n*.95)),FRAMES.get((int)(n*.99)));
        });
    }
    private static VisionOreCache cache() {
        try {Field field=CelestiumXrayController.class.getDeclaredField("CACHE");field.setAccessible(true);return (VisionOreCache)field.get(null);}
        catch(ReflectiveOperationException exception){throw new AssertionError(exception);}
    }
    private static int count(){return cache().batches().stream().mapToInt(VisionBatch::oreCount).sum();}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}







