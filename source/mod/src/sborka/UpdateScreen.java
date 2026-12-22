package sborka;

import java.util.stream.Collectors;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import sborka.core.Pack;

/** Offers the update that was found, or looks for one when opened from the menu button. */
public final class UpdateScreen extends Screen {
    public enum Step { CHECKING, LATEST, OFFER, WORKING, READY, FAILED }

    private interface Job { void run() throws Exception; }

    private final Screen parent;
    private volatile Pack.Info info; // the new version, or the installed one in LATEST
    private volatile Step step = Step.OFFER;
    private volatile String status = "";
    private String shown = "";
    private Runnable retry = this::check;

    UpdateScreen(Screen parent) {
        super(Component.literal("Обновления сборки"));
        this.parent = parent;
        info = SborkaMod.available();
        if (info == null) check();
    }

    public Step step() { return step; }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 36, 40);
        boolean news = step == Step.OFFER || step == Step.WORKING || step == Step.READY;
        layout.addTitleHeader(news ? Component.literal("Вышло обновление сборки") : title, font);
        LinearLayout body = layout.addToContents(LinearLayout.vertical().spacing(10));
        body.defaultCellSetting().alignHorizontallyCenter();
        int wide = Math.min(360, width - 40);
        boolean list = step == Step.OFFER || step == Step.LATEST;
        body.addChild(new MultiLineTextWidget(Component.literal(text()), font).setMaxWidth(wide).setMaxRows(Math.max(3, (height - 90) / 9)).setCentered(!list));

        LinearLayout buttons = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        switch (step) {
            case OFFER -> { button(buttons, "Обновить", 150, this::update); button(buttons, "Позже", 150, this::onClose); }
            case FAILED -> { button(buttons, "Ещё раз", 150, () -> retry.run()); button(buttons, "Назад", 150, this::onClose); }
            case READY -> button(buttons, "Закрыть игру и обновить", 200, this::finish);
            case CHECKING, LATEST -> button(buttons, "Назад", 150, this::onClose);
            case WORKING -> { }
        }
        layout.arrangeElements();
        layout.visitWidgets(this::addRenderableWidget);
    }

    private static void button(LinearLayout row, String text, int width, Runnable action) {
        row.addChild(Button.builder(Component.literal(text), b -> action.run()).width(width).build());
    }

    private String text() {
        return switch (step) {
            case OFFER -> version() + "\n\n" + changes();
            case LATEST -> "У тебя последняя версия сборки.\n\n" + version() + "\n" + changes();
            case CHECKING, WORKING -> status;
            case READY -> "Всё скачано.\n\nНажми кнопку: игра закроется и обновится сама.\nКогда появится окно «Готово», запусти её снова."
                    + (minecraft.hasSingleplayerServer() ? "\n\nМир сохранится, как при обычном выходе." : "")
                    + (info.fabric.equals("fabric-loader-0.20.1-26.4.1") ? "" : "\n\nВ лаунчере выбери версию " + info.fabric + ".");
            case FAILED -> status + ".\n\nПроверь интернет или включи VPN и попробуй ещё раз.\nСборка осталась прежней, играть можно.";
        };
    }

    private String version() { return "Версия " + info.version + (info.date.isEmpty() ? "" : " от " + info.date); }

    private String changes() { return info.changes.stream().map(c -> "• " + c).collect(Collectors.joining("\n")); }

    private void check() {
        work(Step.CHECKING, "Проверяю, вышло ли обновление…", "Проверить обновления не получилось", () -> {
            Pack.Info found = SborkaMod.check();
            info = found != null ? found : SborkaMod.UPDATER.installed();
            go(found != null ? Step.OFFER : Step.LATEST, "");
        });
    }

    private void update() {
        work(Step.WORKING, "Начинаю…", "Обновить не получилось", () -> {
            SborkaMod.UPDATER.prepare(info, SborkaMod.jar(), s -> status = s);
            go(Step.READY, "");
        });
    }

    private void work(Step during, String text, String failure, Job job) {
        retry = () -> work(during, text, failure, job);
        go(during, text);
        SborkaMod.background(() -> {
            try { job.run(); }
            catch (Exception e) {
                SborkaMod.LOG.error(failure, e);
                go(Step.FAILED, failure + ": " + (e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        });
    }

    private void finish() {
        try {
            SborkaMod.UPDATER.applyAfterExit();
            minecraft.stop(); // the same as closing the window: an open world is saved
        } catch (Exception e) {
            SborkaMod.LOG.error("Обновление не запустилось", e);
            go(Step.FAILED, "Обновить не получилось: " + e.getMessage());
        }
    }

    private void go(Step s, String text) { status = text; step = s; }

    @Override
    public void tick() { // the worker thread only sets fields, widgets are rebuilt here
        String now = step + status;
        if (!now.equals(shown)) { shown = now; rebuildWidgets(); }
    }

    @Override
    public boolean shouldCloseOnEsc() { return step != Step.WORKING && step != Step.READY; }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }
}
