package sborka;

import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import sborka.karta.Karta;

/** Old maps the player can move into the atlas of the server they are on, for when the pack has not recognized the world by itself. */
final class MapScreen extends Screen {
    private static final int WIDTH = 300, MOST = 6;
    private final Screen parent;

    MapScreen(Screen parent) {
        super(Component.literal("Перенести старую карту"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 36, 40);
        layout.addTitleHeader(title, font);
        LinearLayout body = layout.addToContents(LinearLayout.vertical().spacing(8));
        body.defaultCellSetting().alignHorizontallyCenter();
        List<Karta.Old> maps = Karta.left();
        if (maps == null || maps.isEmpty()) {
            body.addChild(new StringWidget(Component.literal("Старых карт Xaero в папке игры не нашлось"), font));
            body.addChild(new StringWidget(Component.literal("Если играл с другого лаунчера, папка xaero осталась там"), font));
        } else {
            body.addChild(new StringWidget(Component.literal("Нажми на адрес сервера, где ты играл раньше"), font));
            for (Karta.Old o : maps.stream().sorted((a, b) -> Long.compare(b.regions(), a.regions())).limit(MOST).toList())
                body.addChild(Button.builder(Component.literal(o.address() + "  (кусков карты: " + o.regions() + ")"), b -> { Karta.move(o.folder()); minecraft.gui.setScreen(null); }).width(WIDTH).build());
        }
        layout.addToFooter(Button.builder(Component.literal("Назад"), b -> onClose()).width(200).build());
        layout.arrangeElements();
        layout.visitWidgets(this::addRenderableWidget);
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }
}
