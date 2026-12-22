package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** The key that opens the ore filter of Celestium Vision. */
public final class CelestiumOreFilterKey {
    private static final KeyMapping KEY = new KeyMapping("key.celestium.ore_filter", InputConstants.KEY_Z, KeyMapping.Category.GAMEPLAY);

    private CelestiumOreFilterKey() {
    }

    public static void initialize() {
        KeyMappingHelper.registerKeyMapping(KEY);
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumOreFilterKey::tick);
    }

    private static void tick(Minecraft client) {
        boolean pressed = false;
        while (KEY.consumeClick()) {
            pressed = true;
        }
        if (pressed && client.player != null) {
            client.gui.setScreen(new CelestiumOreFilterScreen(null));
        }
    }
}
