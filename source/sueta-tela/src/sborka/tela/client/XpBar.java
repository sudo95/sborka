package sborka.tela.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import sborka.tela.Levels;
import sborka.tela.Tela;
import sborka.tela.XpInBody;

/** The body's experience, drawn like the bar above the hotbar: a green level number over a green bar. */
public final class XpBar extends AbstractWidget {
    private static final int WIDTH = 39, HEIGHT = 17, BAR_Y = 11, BAR_H = 5;
    private static final int GREEN = 0xFF80FF20, BLACK = 0xFF000000;
    private final int containerId;
    private @Nullable XpInBody xp;

    public XpBar(int x, int y, int containerId) {
        super(x, y, WIDTH, HEIGHT, Component.literal("Опыт в теле"));
        this.containerId = containerId;
        this.visible = false;
    }

    public void show(@Nullable XpInBody now) {
        if (now == null || now.equals(xp)) {
            return;
        }
        xp = now;
        visible = now.points() > 0;
        active = now.own();
        setTooltip(Tooltip.create(Component.literal("Опыт: " + Levels.level(now.points()) + " уровень\n"
            + (now.own() ? "Вернётся вместе с вещами. Нажми, чтобы забрать только опыт" : "Забрать его может только хозяин тела"))));
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        if (xp == null) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        String level = String.valueOf(Levels.level(xp.points()));
        int x = getX() + (WIDTH - font.width(level)) / 2, y = getY() + 1;
        g.text(font, level, x + 1, y, BLACK, false);
        g.text(font, level, x - 1, y, BLACK, false);
        g.text(font, level, x, y + 1, BLACK, false);
        g.text(font, level, x, y - 1, BLACK, false);
        g.text(font, level, x, y, GREEN, false);

        int left = getX(), top = getY() + BAR_Y, inner = WIDTH - 2;
        g.fill(left, top, left + WIDTH, top + BAR_H, isActive() && isHovered() ? 0xFFFFFFFF : BLACK);
        g.fill(left + 1, top + 1, left + 1 + inner, top + BAR_H - 1, 0xFF3A4A2C);
        int filled = Math.round(inner * Levels.bar(xp.points()));
        g.fill(left + 1, top + 1, left + 1 + filled, top + BAR_H - 1, 0xFF5DBB18);
        g.fill(left + 1, top + 1, left + 1 + filled, top + 2, GREEN);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode != null) {
            mc.gameMode.handleInventoryButtonClick(containerId, Tela.BUTTON_XP);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
