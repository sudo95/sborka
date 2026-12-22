package sborka;

import java.util.stream.Collectors;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import sborka.core.Pack;

/** "Вышло обновление": what is new, one button to install it, one to skip it for now. */
public final class UpdateScreen extends Screen {
    public enum Step { OFFER, WORKING, READY, FAILED }

    private final Screen parent;
    private final Pack.Info info;
    private volatile Step step = Step.OFFER;
    private volatile String status = "";
    private String shown = "";

    UpdateScreen(Screen parent, Pack.Info info) {
        super(Component.literal("Вышло обновление сборки"));
        this.parent = parent;
        this.info = info;
    }

    public Step step() { return step; }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 36, 40);
        layout.addTitleHeader(title, font);
        LinearLayout body = layout.addToContents(LinearLayout.vertical().spacing(10));
        body.defaultCellSetting().alignHorizontallyCenter();
        int wide = Math.min(360, width - 40);
        String news = switch (step) {
            case OFFER -> "Версия " + info.version + (info.date.isEmpty() ? "" : " от " + info.date) + "\n\n"
                    + info.changes.stream().map(c -> "• " + c).collect(Collectors.joining("\n"));
            case WORKING -> status;
            case READY -> "Всё скачано.\n\nНажми кнопку: игра закроется и обновится сама.\nКогда появится окно «Готово», запусти её снова."
                    + (info.fabric.equals("fabric-loader-0.20.1-26.4.1") ? "" : "\n\nВ лаунчере выбери версию " + info.fabric + ".");
            case FAILED -> "Обновить не получилось: " + status + ".\n\nПроверь интернет или включи VPN и попробуй ещё раз.\nСборка осталась прежней, играть можно.";
        };
        body.addChild(new MultiLineTextWidget(Component.literal(news), font).setMaxWidth(wide).setMaxRows(Math.max(3, (height - 90) / 9)).setCentered(step != Step.OFFER));
        LinearLayout buttons = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        if (step == Step.OFFER || step == Step.FAILED) {
            buttons.addChild(Button.builder(Component.literal(step == Step.OFFER ? "Обновить" : "Ещё раз"), b -> start()).width(150).build());
            buttons.addChild(Button.builder(Component.literal("Позже"), b -> onClose()).width(150).build());
        }
        if (step == Step.READY) buttons.addChild(Button.builder(Component.literal("Закрыть игру и обновить"), b -> finish()).width(200).build());
        layout.arrangeElements();
        layout.visitWidgets(this::addRenderableWidget);
    }

    private void start() {
        go(Step.WORKING, "Начинаю…");
        Thread t = new Thread(() -> {
            try {
                SborkaMod.UPDATER.prepare(info, SborkaMod.jar(), s -> status = s);
                go(Step.READY, "");
            } catch (Exception e) {
                SborkaMod.LOG.error("Обновление не скачалось", e);
                go(Step.FAILED, e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }, "sborka-update");
        t.setDaemon(true);
        t.start();
    }

    private void finish() {
        try {
            SborkaMod.UPDATER.applyAfterExit();
            minecraft.stop();
        } catch (Exception e) {
            SborkaMod.LOG.error("Обновление не запустилось", e);
            go(Step.FAILED, String.valueOf(e.getMessage()));
        }
    }

    private void go(Step s, String text) { status = text; step = s; }

    @Override
    public void tick() { // the worker thread only sets fields, widgets are rebuilt here
        String now = step + status;
        if (!now.equals(shown)) { shown = now; rebuildWidgets(); }
    }

    @Override
    public boolean shouldCloseOnEsc() { return step == Step.OFFER || step == Step.FAILED; }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }
}
