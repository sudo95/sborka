package sborka;

import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * The game tells how worn an item is only together with its technical lines (F3 + H). Here it is always told, in small
 * letters, so those lines can stay hidden until they are needed.
 */
public final class Durability {
    private static final String KEY = "item.durability", MARK = "sborka:small"; // the mark travels with the text to the place where it is drawn

    private Durability() {}

    static void init() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (lines.isEmpty() || !stack.isDamaged() || !stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).shows(DataComponents.DAMAGE)) return;
            int at = place(lines);
            if (at < lines.size()) lines.remove(at);
            lines.add(at, line(stack));
        });
    }

    /** Where the game has put its own line, or the end. */
    private static int place(List<Component> lines) {
        for (int i = 1; i < lines.size(); i++) if (lines.get(i).getContents() instanceof TranslatableContents t && t.getKey().equals(KEY)) return i;
        return lines.size();
    }

    private static Component line(ItemStack stack) {
        return Component.translatable(KEY, stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage()).withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY).withInsertion(MARK));
    }

    public static boolean small(FormattedCharSequence text) {
        boolean[] marked = new boolean[1];
        text.accept((index, style, code) -> { marked[0] = MARK.equals(style.getInsertion()); return false; });
        return marked[0];
    }

    /** One line of a description in letters three quarters of the usual size. */
    public record Small(FormattedCharSequence text) implements ClientTooltipComponent {
        private static final float SIZE = 0.75f;

        @Override public int getHeight(Font font) { return Math.round(10 * SIZE); }

        @Override public int getWidth(Font font) { return (int) Math.ceil(font.width(text) * SIZE); }

        @Override
        public void extractText(GuiGraphicsExtractor graphics, Font font, int x, int y) {
            graphics.pose().pushMatrix().translate(x, y).scale(SIZE);
            graphics.text(font, text, 0, 0, -1, true);
            graphics.pose().popMatrix();
        }
    }
}
