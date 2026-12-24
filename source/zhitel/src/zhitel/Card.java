package zhitel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

/** The goods to the right of the crosshair: price, arrow, item, name. */
final class Card {
    private static final int ROW = 18, PAD = 4, ICON = 18, ARROW = 10, HEAD = 12;
    private static final int BACK = 0xC0101010, LINE = 0xFF3C3C3C, WANTED = 0xB0207020;
    private static final int WHITE = 0xFFFFFFFF, GREY = 0xFFA0A0A0, GOLD = 0xFFFFD75E, RED = 0xFFFF6060;

    static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        AbstractVillager v = mc.gui.screen() == null ? Peek.shown() : null;
        if (v == null) {
            return;
        }
        Font font = mc.font;
        Peek.Goods goods = Peek.goods(v);
        if (goods == null) {
            if (v instanceof Villager w && !v.isBaby() && !Peek.trades(v)) {
                var job = w.getVillagerData().profession();
                String text = job.is(VillagerProfession.NONE) ? "Без работы" : job.value().name().getString();
                int x = g.guiWidth() / 2 + 14, y = g.guiHeight() / 2 - 8, width = font.width(text) + 2 * PAD;
                box(g, x, y, width, 16);
                g.text(font, text, x + PAD, y + PAD, GREY);
            }
            return;
        }
        String head = v instanceof Villager w
                ? w.getVillagerData().profession().value().name().getString() + ", " + Component.translatable("merchant.level." + goods.level()).getString().toLowerCase()
                : v.getDisplayName().getString();
        boolean second = goods.offers().stream().anyMatch(o -> !o.getCostB().isEmpty());
        int left = PAD + ICON * (second ? 2 : 1) + ARROW + ICON + 2, width = Math.max(font.width(head) + 2 * PAD, 0);
        for (MerchantOffer o : goods.offers()) {
            width = Math.max(width, left + font.width(Books.name(o.getResult())) + PAD);
        }
        int height = HEAD + PAD + goods.offers().size() * ROW + 2;
        int x = g.guiWidth() / 2 + 14, y = Math.max(2, (g.guiHeight() - height) / 2);
        if (Fireworks.titled()) {
            x = (g.guiWidth() - width) / 2;
            y = Math.max(2, Math.min(g.guiHeight() / 2 + 34, g.guiHeight() - 52 - height));
        }
        if (x + width > g.guiWidth() - 2) {
            x = Math.max(2, g.guiWidth() - 2 - width);
        }
        box(g, x, y, width, height);
        g.text(font, head, x + PAD, y + PAD, GREY);
        int top = y + HEAD + PAD;
        for (MerchantOffer o : goods.offers()) {
            ItemStack result = o.getResult();
            boolean wanted = Books.wanted(result), sold = o.isOutOfStock();
            if (wanted) {
                g.fill(x + 1, top, x + width - 1, top + ROW, WANTED);
            }
            int at = x + PAD;
            item(g, font, o.getCostA(), at, top + 1);
            if (second) {
                at += ICON;
                item(g, font, o.getCostB(), at, top + 1);
            }
            at += ICON;
            g.text(font, "→", at + 1, top + 5, sold ? RED : GREY);
            item(g, font, result, at + ARROW, top + 1);
            g.text(font, Books.name(result), x + left, top + 5, sold ? GREY : wanted || Books.highest(result) ? GOLD : WHITE);
            if (sold) {
                g.fill(x + left, top + 9, x + left + font.width(Books.name(result)), top + 10, RED);
            }
            top += ROW;
        }
    }

    private static void box(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        g.fill(x, y, x + width, y + height, BACK);
        g.outline(x, y, width, height, LINE);
    }

    private static void item(GuiGraphicsExtractor g, Font font, ItemStack s, int x, int y) {
        if (!s.isEmpty()) {
            g.fakeItem(s, x, y);
            g.itemDecorations(font, s, x, y);
        }
    }
}
