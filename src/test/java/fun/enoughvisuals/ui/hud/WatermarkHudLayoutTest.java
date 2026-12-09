package fun.enoughvisuals.ui.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WatermarkHudLayoutTest {

    @Test
    void allElementsEnabledProducesBothRowsAndBothDividers() {
        WatermarkHud.Layout layout = WatermarkHud.Layout.compute(
                true, true, true, true, true, true, true,
                30f, 50f, 14f, 12f, 10f, 10f, 70f, 14f, 12f);

        assertTrue(layout.hasTop());
        assertTrue(layout.hasBottom());
        assertTrue(layout.showLogo());
        assertFalse(layout.logoOnly());
        assertTrue(layout.showTopDivider());
        assertTrue(layout.showBottomDivider());
        assertEquals(48.5f, layout.totalHeight(), 0.001f);
        assertEquals(26.5f, layout.lowerY(), 0.001f);
        assertEquals(28.5f, layout.userIconX(), 0.001f);
        assertTrue(layout.serverIconX() > layout.userTextX() + layout.userTextWidth());
        assertTrue(layout.topDividerX() > layout.serverTextX());
        assertTrue(layout.fpsIconX() > layout.topDividerX());
        assertTrue(layout.pingIconX() > layout.fpsTextX());
        assertTrue(layout.bottomDividerX() > layout.coordsTextX());
        assertTrue(layout.speedIconX() > layout.bottomDividerX());
    }

    @Test
    void removingLogoShiftsFirstItemToLeftEdgePadding() {
        WatermarkHud.Layout withLogo = WatermarkHud.Layout.compute(
                true, true, false, false, false, false, false,
                25f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
        WatermarkHud.Layout withoutLogo = WatermarkHud.Layout.compute(
                false, true, false, false, false, false, false,
                25f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);

        assertTrue(withoutLogo.hasTop());
        assertFalse(withoutLogo.showLogo());
        assertFalse(withoutLogo.hasBottom());
        assertFalse(withoutLogo.showTopDivider());
        assertEquals(7f, withoutLogo.userIconX(), 0.001f);
        assertEquals(22f, withoutLogo.totalHeight(), 0.001f);
        assertTrue(withoutLogo.topWidth() < withLogo.topWidth());
    }

    @Test
    void logoOnlyCreatesCompactSquarePill() {
        WatermarkHud.Layout layout = WatermarkHud.Layout.compute(
                true, false, false, false, false, false, false,
                0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);

        assertTrue(layout.hasTop());
        assertTrue(layout.logoOnly());
        assertFalse(layout.hasBottom());
        assertFalse(layout.showTopDivider());
        assertEquals(22f, layout.topWidth(), 0.001f);
        assertEquals(22f, layout.totalWidth(), 0.001f);
        assertEquals(22f, layout.totalHeight(), 0.001f);
    }

    @Test
    void topDividerOnlyAppearsWhenBothGroupsHaveVisibleItems() {
        WatermarkHud.Layout onlyPerf = WatermarkHud.Layout.compute(
                false, false, false, true, true, false, false,
                0f, 0f, 14f, 12f, 10f, 10f, 0f, 0f, 0f);
        assertFalse(onlyPerf.showTopDivider());
        assertEquals(7f, onlyPerf.fpsIconX(), 0.001f);

        WatermarkHud.Layout onlyIdentity = WatermarkHud.Layout.compute(
                false, true, true, false, false, false, false,
                20f, 40f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
        assertFalse(onlyIdentity.showTopDivider());

        WatermarkHud.Layout logoAndFps = WatermarkHud.Layout.compute(
                true, false, false, true, false, false, false,
                0f, 0f, 14f, 12f, 0f, 0f, 0f, 0f, 0f);
        assertFalse(logoAndFps.showTopDivider());
        assertEquals(28.5f, logoAndFps.fpsIconX(), 0.001f);

        WatermarkHud.Layout userAndPing = WatermarkHud.Layout.compute(
                false, true, false, false, true, false, false,
                20f, 0f, 0f, 0f, 10f, 10f, 0f, 0f, 0f);
        assertTrue(userAndPing.showTopDivider());
    }

    @Test
    void bottomRowOnlyCollapsesTopRowAndMovesToTop() {
        WatermarkHud.Layout coordsOnly = WatermarkHud.Layout.compute(
                false, false, false, false, false, true, false,
                0f, 0f, 0f, 0f, 0f, 0f, 65f, 0f, 0f);

        assertFalse(coordsOnly.hasTop());
        assertTrue(coordsOnly.hasBottom());
        assertFalse(coordsOnly.showBottomDivider());
        assertEquals(0f, coordsOnly.lowerY(), 0.001f);
        assertEquals(22f, coordsOnly.totalHeight(), 0.001f);
        assertEquals(7f, coordsOnly.locationIconX(), 0.001f);

        WatermarkHud.Layout speedOnly = WatermarkHud.Layout.compute(
                false, false, false, false, false, false, true,
                0f, 0f, 0f, 0f, 0f, 0f, 0f, 14f, 12f);

        assertFalse(speedOnly.hasTop());
        assertTrue(speedOnly.hasBottom());
        assertFalse(speedOnly.showBottomDivider());
        assertEquals(0f, speedOnly.lowerY(), 0.001f);
        assertEquals(22f, speedOnly.totalHeight(), 0.001f);
        assertEquals(7f, speedOnly.speedIconX(), 0.001f);
    }

    @Test
    void allElementsDisabledProducesZeroDimensions() {
        WatermarkHud.Layout empty = WatermarkHud.Layout.compute(
                false, false, false, false, false, false, false,
                30f, 50f, 14f, 12f, 10f, 10f, 70f, 14f, 12f);

        assertFalse(empty.hasTop());
        assertFalse(empty.hasBottom());
        assertEquals(0f, empty.totalWidth(), 0.001f);
        assertEquals(0f, empty.totalHeight(), 0.001f);
    }

    @Test
    void longUsernameIsClampedToMaxWidth() {
        WatermarkHud.Layout layout = WatermarkHud.Layout.compute(
                false, true, false, false, false, false, false,
                120f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);

        assertEquals(35f, layout.userTextWidth(), 0.001f);
    }
}
