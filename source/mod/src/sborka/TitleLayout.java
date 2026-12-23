package sborka;

import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;

/** Fits the main menu to the picture: buttons at the bottom, the logo where it covers nobody's face. */
public final class TitleLayout {
    private static final int LOGO_Y = 30, LOGO_W = 256, LOGO_H = 44, BOTTOM = 14; // the version line is below the buttons
    // Shares of the picture: the logo's width, its top under the face in the middle, and its top between the two rows of faces.
    private static final float LOGO_SHARE = 0.347f, MIDDLE = 0.561f, UPPER = 0.225f;

    private static int width, buttons;
    private static float logoY, logoScale = 1;
    private static boolean moved;

    static void apply(TitleScreen screen) {
        moved = Background.present();
        if (!moved) return;
        List<AbstractWidget> menu = Screens.getWidgets(screen).stream().filter(w -> w.getY() + w.getHeight() < screen.height - BOTTOM).toList();
        int top = menu.stream().mapToInt(AbstractWidget::getY).min().orElse(0);
        int bottom = menu.stream().mapToInt(w -> w.getY() + w.getHeight()).max().orElse(0);
        buttons = Math.max(0, screen.height - BOTTOM - bottom);
        for (AbstractWidget w : menu) w.setY(w.getY() + buttons);

        width = screen.width;
        Background.Fit fit = Background.fit(screen.width, screen.height);
        logoScale = Math.min(screen.width, fit.width() * LOGO_SHARE) / LOGO_W;
        logoY = fit.y(MIDDLE);
        if (logoY + LOGO_H * logoScale > top + buttons - 4) logoY = Math.max(2, fit.y(UPPER)); // a large interface leaves no room there
    }

    /** Around drawing the logo and the yellow line next to it. */
    public static void pushLogo(GuiGraphicsExtractor g) {
        g.pose().pushMatrix();
        if (moved) g.pose().translate(width / 2f, logoY).scale(logoScale).translate(-width / 2f, -LOGO_Y);
    }

    /** Around drawing the small Realms icons that sit next to the Realms button. */
    public static void pushButtons(GuiGraphicsExtractor g) {
        g.pose().pushMatrix();
        if (moved) g.pose().translate(0, buttons);
    }
}
