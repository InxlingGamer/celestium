package net.inklinggamer.celestium.client.xray;

import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.Celestium;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.lang.reflect.Method;

/** Optional public Iris API bridge; no Iris classes are resolved without Iris installed. */
public final class CelestiumXrayIrisCompat {
    private static Method shadowPass;
    private static Object api;
    private static boolean attempted;

    private CelestiumXrayIrisCompat() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register() {
        if (attempted || !FabricLoader.getInstance().isModLoaded("iris")) return;
        attempted = true;
        try {
            Class<?> apiType = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = apiType.getMethod("getInstance").invoke(null);
            shadowPass = apiType.getMethod("isRenderingShadowPass");
            Class<? extends Enum> program = (Class<? extends Enum>) Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            apiType.getMethod("assignPipeline", RenderPipeline.class, program)
                    .invoke(api, CelestiumXrayRenderer.pipeline(), Enum.valueOf(program, "LINES"));
            Celestium.LOGGER.info("Registered Celestium Vision with Iris line rendering");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            Celestium.LOGGER.warn("Could not register Celestium Vision with Iris; retaining vanilla rendering", exception);
        }
    }

    public static boolean isShadowPass() {
        if (shadowPass == null) return false;
        try {
            return (boolean) shadowPass.invoke(api);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            // Fail closed: never draw Vision into an unknown Iris pass.
            return true;
        }
    }
}
