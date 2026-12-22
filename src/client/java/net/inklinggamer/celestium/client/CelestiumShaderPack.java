package net.inklinggamer.celestium.client;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Objects;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.Celestium;

/** Asks Iris, if it is installed, which shader pack is on. Iris offers the name only in its own classes, so without it the answer is no. */
public final class CelestiumShaderPack {
    private static final Method NAME = findName();
    private static String lastName;
    private static boolean complementary;

    private CelestiumShaderPack() {
    }

    public static boolean isComplementary() {
        if (NAME == null) {
            return false;
        }

        try {
            String name = (String) NAME.invoke(null);
            if (!Objects.equals(name, lastName)) {
                lastName = name;
                complementary = isComplementary(name);
            }
            return complementary;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return false;
        }
    }

    static boolean isComplementary(String packName) {
        return packName != null && packName.toLowerCase(Locale.ROOT).contains("complementary");
    }

    private static Method findName() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) {
            return null;
        }

        try {
            return Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName");
        } catch (ReflectiveOperationException | LinkageError exception) {
            Celestium.LOGGER.warn("Could not read the shader pack name from Iris; the armor glow stays softer in Complementary", exception);
            return null;
        }
    }
}
