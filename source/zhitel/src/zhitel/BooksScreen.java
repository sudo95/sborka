package zhitel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jspecify.annotations.Nullable;

/** The switches of the mod, and which books to look for: every enchantment a librarian can sell is a button. */
final class BooksScreen extends Screen {
    private static final int CELL = 128;

    private final @Nullable Screen parent;

    BooksScreen(@Nullable Screen parent) {
        super(Component.literal("Товары жителей и поиск книг"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 28, 32);
        layout.addTitleHeader(title, font);
        LinearLayout body = layout.addToContents(LinearLayout.vertical().spacing(6));
        body.defaultCellSetting().alignHorizontallyCenter();
        LinearLayout top = body.addChild(LinearLayout.horizontal().spacing(6));
        top.addChild(CycleButton.onOffBuilder(Settings.show)
                .withTooltip(on -> Tooltip.create(Component.literal("Карточка с товарами рядом с прицелом. Если выключить, мод ничего не делает.")))
                .create(0, 0, 160, 20, Component.literal("Показывать товары"), (b, on) -> {
                    Settings.show = on;
                    rebuildWidgets();
                }));
        top.addChild(CycleButton.onOffBuilder(Settings.maxOnly)
                .withTooltip(on -> Tooltip.create(Component.literal("Фейерверк только за книгу высшего уровня: «Прочность III» подойдёт, «Прочность II» нет.")))
                .create(0, 0, 160, 20, Component.literal("Только высший уровень"), (b, on) -> {
                    Settings.maxOnly = on;
                    rebuildWidgets();
                }));

        int space = Math.max(60, height - 28 - 32 - 40);
        if (minecraft.level == null) { // the main menu: the game learns its enchantments from the world
            body.addChild(new StringWidget(Component.literal("Нужные книги можно выбрать, когда зайдёшь в мир."), font));
        } else {
            body.addChild(new ScrollableLayout(minecraft, books(), space));
        }
        LinearLayout foot = layout.addToFooter(LinearLayout.horizontal().spacing(6));
        foot.addChild(Button.builder(Component.literal("Клавиша: ").append(Zhitel.books.getTranslatedKeyMessage()), b -> minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options)))
                .tooltip(Tooltip.create(Component.literal("Открывает это окно прямо в игре. Назначить: раздел «Разное», строка «Товары жителей»."))).width(160).build());
        foot.addChild(Button.builder(Component.literal("Готово"), b -> onClose()).width(160).build());
        layout.arrangeElements();
        layout.visitWidgets(this::addRenderableWidget);
    }

    private GridLayout books() {
        List<Holder<Enchantment>> all = new ArrayList<>();
        minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getTagOrEmpty(EnchantmentTags.TRADEABLE).forEach(all::add);
        all.sort(Comparator.comparing(e -> e.value().description().getString()));
        GridLayout grid = new GridLayout().spacing(2);
        GridLayout.RowHelper rows = grid.createRowHelper(Math.clamp((width - 40) / (CELL + 2), 1, 4));
        for (Holder<Enchantment> e : all) {
            Button button = rows.addChild(Button.builder(label(e), b -> {
                String id = Books.id(e);
                if (!Settings.books.remove(id)) {
                    Settings.books.add(id);
                }
                b.setMessage(label(e));
            }).size(CELL, 18).build());
            button.active = Settings.show; // nothing is looked for while the mod is off
        }
        return grid;
    }

    private static Component label(Holder<Enchantment> e) {
        Component name = Settings.maxOnly ? Enchantment.getFullname(e, e.value().getMaxLevel()) : e.value().description();
        MutableComponent text = Component.literal(name.getString());
        return Settings.books.contains(Books.id(e)) ? Component.literal("✔ ").append(text).withStyle(ChatFormatting.GREEN) : text;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        Settings.save();
        Peek.chosen();
    }
}
