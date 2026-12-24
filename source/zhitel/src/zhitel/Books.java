package zhitel;

import java.util.StringJoiner;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

final class Books {
    static String id(Holder<Enchantment> e) {
        return e.unwrapKey().map(k -> k.identifier().toString()).orElse("");
    }

    static boolean wanted(ItemStack stack) {
        if (!stack.is(Items.ENCHANTED_BOOK)) {
            return false;
        }
        for (var e : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            if (Settings.books.contains(id(e.getKey())) && (!Settings.maxOnly || e.getIntValue() >= e.getKey().value().getMaxLevel())) {
                return true;
            }
        }
        return false;
    }

    static boolean highest(ItemStack stack) {
        if (!stack.is(Items.ENCHANTED_BOOK)) {
            return false;
        }
        for (var e : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            if (e.getIntValue() < e.getKey().value().getMaxLevel()) {
                return false;
            }
        }
        return true;
    }

    /** Enchantments if there are any, otherwise the name of the item. */
    static String name(ItemStack stack) {
        ItemEnchantments all = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        if (all.isEmpty()) {
            return stack.getHoverName().getString();
        }
        StringJoiner s = new StringJoiner(", ");
        for (var e : all.entrySet()) {
            Component name = Enchantment.getFullname(e.getKey(), e.getIntValue());
            s.add(name.getString());
        }
        return s.toString();
    }
}
