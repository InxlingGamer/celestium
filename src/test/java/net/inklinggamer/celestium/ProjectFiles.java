package net.inklinggamer.celestium;

import java.nio.file.Files;
import java.nio.file.Path;

/** Finds a project file as the build sees it: a Minecraft version's own file in versions/ wins over the shared one. */
public final class ProjectFiles {
    private ProjectFiles() {
    }

    public static Path of(String first, String... more) {
        Path found = Path.of(first, more);
        for (String overlay : System.getProperty("celestium.overlays", "").split(",")) {
            Path replacement = Path.of(overlay).resolve(Path.of(first, more));
            if (!overlay.isEmpty() && Files.exists(replacement)) {
                found = replacement;
            }
        }
        return found;
    }
}
