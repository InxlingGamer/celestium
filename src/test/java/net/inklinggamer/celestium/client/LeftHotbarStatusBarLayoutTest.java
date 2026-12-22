package net.inklinggamer.celestium.client;

public final class LeftHotbarStatusBarLayoutTest {
    private LeftHotbarStatusBarLayoutTest() {
    }

    public static void main(String[] args) {
        assertDefaultLayout();
        assertLeftOffhandLayout();
        assertLeftEdgeClamp();
        assertIconAndRows();
    }

    private static void assertDefaultLayout() {
        LeftHotbarStatusBarLayout.Layout layout = LeftHotbarStatusBarLayout.resolve(500, 240, false);

        assertEquals("Default layout should use the full rage width", 74, layout.width());
        assertEquals("Default layout X should match the rage bar anchor", 81, layout.x());
        assertEquals("Default layout Y should match the rage bar vertical offset", 233, layout.y());
    }

    private static void assertLeftOffhandLayout() {
        LeftHotbarStatusBarLayout.Layout layout = LeftHotbarStatusBarLayout.resolve(500, 240, true);

        assertEquals("Offhand layout should shrink to the rage offhand width", 56, layout.width());
        assertEquals("Offhand layout X should move left of the offhand slot", 70, layout.x());
        assertEquals("Offhand layout Y should still match the rage bar vertical offset", 233, layout.y());
    }

    private static void assertLeftEdgeClamp() {
        LeftHotbarStatusBarLayout.Layout layout = LeftHotbarStatusBarLayout.resolve(250, 200, false);

        assertEquals("The icon should stay inside the left screen margin", 2, layout.iconX());
        assertEquals("The bar should start right of the icon", 12, layout.x());
        assertEquals("The bar should end at the gap before the hotbar", 30, layout.x() + layout.width());
        assertEquals("The height should stay tied to the hotbar row", 193, layout.y());
    }

    private static void assertIconAndRows() {
        LeftHotbarStatusBarLayout.Layout lower = LeftHotbarStatusBarLayout.resolve(500, 240, false);
        LeftHotbarStatusBarLayout.Layout upper = lower.rowAbove();

        assertEquals("The icon should be left of the bar", 71, lower.iconX());
        assertEquals("The rage icon should be 1 pixel above the middle of the bar", 230, lower.iconY());
        assertEquals("The icons of the two rows should touch but not overlap", lower.iconY(), upper.iconY() + LeftHotbarStatusBarLayout.ICON_SIZE);
        assertEquals("The stun icon should stay centered on the bar", 231, lower.centeredIconY());
        assertEquals("The rage icon should end 1 pixel above the bottom of the screen", 239, lower.iconY() + LeftHotbarStatusBarLayout.ICON_SIZE);
    }

    private static void assertEquals(String scenario, int expected, int actual) {
        if (expected != actual) {
            throw new AssertionError(scenario + " expected " + expected + " but got " + actual);
        }
    }
}
