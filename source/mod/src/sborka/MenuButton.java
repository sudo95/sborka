package sborka;

import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** The arrow icon at the end of the icon row of the main menu and the pause menu, next to Mod Menu's button. */
final class MenuButton {
    private static final int SIZE = 20, GAP = 4;

    static void add(Screen screen) {
        List<AbstractWidget> widgets = Screens.getWidgets(screen);
        List<AbstractWidget> icons = widgets.stream().filter(w -> w.isVisible() && w.getWidth() == SIZE && w.getHeight() == SIZE).toList();
        int y = icons.stream().filter(w -> w.getClass().getName().startsWith("com.terraformersmc.modmenu.")).findFirst()
                .or(() -> icons.stream().max(Comparator.comparingLong(a -> icons.stream().filter(b -> a.getY() == b.getY()).count())))
                .map(AbstractWidget::getY).orElse(-1);
        if (y < 0) return; // the "paused without a menu" screen has no buttons at all
        List<AbstractWidget> row = icons.stream().filter(w -> w.getY() == y).sorted(Comparator.comparingInt(AbstractWidget::getX)).toList();

        int left = row.getFirst().getX(), right = row.getLast().getX() + SIZE;
        int shift = Math.abs(left + right - screen.width) <= 2 ? (SIZE + GAP) / 2 : 0; // keep a centred row centred
        for (AbstractWidget w : row) w.setX(w.getX() - shift);

        SpriteIconButton usual = button(screen, "updates", "Настройки и обновления сборки");
        SpriteIconButton ready = button(screen, "update_ready", "Вышло обновление сборки");
        for (SpriteIconButton b : List.of(usual, ready)) {
            b.setX(right + GAP - shift);
            b.setY(y);
            widgets.add(b);
        }
        Runnable show = () -> { // the check may finish while the menu is already open
            boolean news = SborkaMod.available() != null;
            usual.setVisible(!news);
            ready.setVisible(news);
        };
        show.run();
        ScreenEvents.afterTick(screen).register(s -> show.run());
    }

    private static SpriteIconButton button(Screen screen, String sprite, String text) {
        return SpriteIconButton.builder(Component.literal(text), b -> Minecraft.getInstance().gui.setScreen(new PackScreen(screen)), SpriteIconButton.DisplayState.ICON_ONLY)
                .sprite(Identifier.fromNamespaceAndPath("sborka", sprite), 16, 16).withTootip().width(SIZE).build();
    }
}
