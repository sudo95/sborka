package sborka;

import java.io.IOException;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import sborka.core.Pack;

/** Behind the arrow button: switches of the pack and the way to its updates. */
public final class PackScreen extends Screen {
    private static final int WIDTH = 240;

    private final Screen parent;
    private final boolean phrasesBefore = Settings.phrases;
    private boolean animations = Animations.installed() && Animations.on();

    PackScreen(Screen parent) {
        super(Component.literal("Сборка «Суета»"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 36, 40);
        layout.addTitleHeader(title, font);
        LinearLayout body = layout.addToContents(LinearLayout.vertical().spacing(8));
        body.defaultCellSetting().alignHorizontallyCenter();
        if (Animations.installed())
            body.addChild(CycleButton.onOffBuilder(animations)
                    .withTooltip(on -> Tooltip.create(Component.literal("Живые движения животных, жителей и мобов. Если рядом с фермами игра тормозит, выключи.")))
                    .create(0, 0, WIDTH, 20, Component.literal("Анимации мобов"), (button, on) -> animations = on));
        if (Background.opened())
            body.addChild(CycleButton.booleanBuilder(Component.literal("Наш"), Component.literal("Обычный"), Settings.picture)
                    .withTooltip(on -> Tooltip.create(Component.literal("Картинка с нами или обычный фон Minecraft.")))
                    .create(0, 0, WIDTH, 20, Component.literal("Фон меню"), (button, on) -> Settings.picture = on));
        body.addChild(CycleButton.onOffBuilder(Settings.phrases)
                .withTooltip(on -> Tooltip.create(Component.literal("Свои жёлтые надписи рядом с логотипом. Если выключить, останутся только обычные.")))
                .create(0, 0, WIDTH, 20, Component.literal("Наши фразы"), (button, on) -> Settings.phrases = on));
        for (var mod : FabricLoader.getInstance().getEntrypointContainers(ModScreen.KEY, ModScreen.class)) {
            ModMetadata about = mod.getProvider().getMetadata();
            body.addChild(Button.builder(Component.literal(about.getName() + "…"), b -> minecraft.gui.setScreen(mod.getEntrypoint().open(this)))
                    .tooltip(Tooltip.create(Component.literal(about.getDescription()))).width(WIDTH).build());
        }
        if (FabricLoader.getInstance().isModLoaded("peptics_atlas") && minecraft.level != null && minecraft.getCurrentServer() != null)
            body.addChild(Button.builder(Component.literal("Перенести старую карту…"), b -> minecraft.gui.setScreen(new MapScreen(this)))
                    .tooltip(Tooltip.create(Component.literal("Если карта Xaero со старого сервера не перенеслась в атлас сама."))).width(WIDTH).build());
        Pack.Info news = SborkaMod.available();
        body.addChild(Button.builder(Component.literal(news == null ? "Обновления сборки" : "Вышло обновление: версия " + news.version),
                b -> minecraft.gui.setScreen(new UpdateScreen(this))).width(WIDTH).build());
        body.addChild(new StringWidget(Component.literal(version()), font));
        layout.addToFooter(Button.builder(Component.literal("Готово"), b -> onClose()).width(200).build());
        layout.arrangeElements();
        layout.visitWidgets(this::addRenderableWidget);
    }

    private static String version() {
        try {
            Pack.Info i = SborkaMod.UPDATER.installed();
            return "Версия " + i.version + (i.date.isEmpty() ? "" : " от " + i.date);
        } catch (IOException e) { return ""; }
    }

    @Override
    public void onClose() {
        Settings.save();
        // the main menu picks its phrase once, so a new one is opened to pick again
        minecraft.gui.setScreen(parent instanceof TitleScreen && Settings.phrases != phrasesBefore ? new TitleScreen(false) : parent);
        Animations.set(animations); // the game reloads its files for a few seconds, so once and at the end
    }
}
