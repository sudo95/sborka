package truba;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Holding the key looks through the spyglass wherever it lies and puts it back afterwards. It is used directly, not by
 * a right click, so a chest or a villager in front of the player is never opened. Items change places by whole swaps
 * of two slots, which cannot leave anything on the cursor.
 */
public final class Truba implements ClientModInitializer {
    /** Share of the usual field of view: the game's own spyglass has 0.1. */
    private static final double USUAL = 0.1, CLOSEST = 0.004, WIDEST = 0.7, STEP = 1.2;

    private static KeyMapping key;
    private static double zoom = USUAL;
    private static boolean looking, held;
    private static @Nullable LocalPlayer owner;
    /** Where the spyglass came from and the hotbar slot it is in now; -1 when nothing was moved. */
    private static int from = -1, to = -1;

    @Override
    public void onInitializeClient() {
        key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.truba.look", InputConstants.KEY_C, KeyMapping.Category.GAMEPLAY));
        ClientTickEvents.START_CLIENT_TICK.register(Truba::tick);
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player != owner) { // another world, or a new life: the old places mean nothing
            owner = player;
            looking = false;
            from = -1;
        }
        if (player == null || mc.gameMode == null) {
            return;
        }
        boolean down = key.isDown(), free = mc.gui.screen() == null && mc.gui.overlay() == null && player.isAlive() && !player.isSpectator();
        if (looking) {
            ignoreItemKeys(mc);
            if (!down || !free || !player.isScoping()) {
                looking = false;
                if (player.isScoping()) {
                    mc.gameMode.releaseUsingItem(player);
                }
            }
        }
        if (!looking && from != -1) {
            putBack(mc, player);
        } else if (!looking && down && !held && free && !player.isUsingItem() && player.containerMenu == player.inventoryMenu) {
            look(mc, player);
        }
        held = down;
        if (!player.isScoping()) {
            zoom = USUAL;
        }
    }

    private static void look(Minecraft mc, LocalPlayer player) {
        Inventory items = player.getInventory();
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (player.getOffhandItem().is(Items.SPYGLASS)) {
            hand = InteractionHand.OFF_HAND;
        } else if (!player.getMainHandItem().is(Items.SPYGLASS)) {
            int slot = 0;
            while (slot < Inventory.INVENTORY_SIZE && !items.getItem(slot).is(Items.SPYGLASS)) {
                slot++;
            }
            if (slot == Inventory.INVENTORY_SIZE) {
                return;
            }
            from = slot;
            to = items.getSelectedSlot();
            swap(mc, player);
        }
        mc.gameMode.useItem(player, hand);
        looking = true;
    }

    /** Waits while a chest is open: its slots have other numbers. */
    private static void putBack(Minecraft mc, LocalPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            return;
        }
        if (player.getInventory().getItem(to).is(Items.SPYGLASS)) {
            swap(mc, player);
        }
        from = -1;
    }

    private static void swap(Minecraft mc, LocalPlayer player) {
        mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, from < 9 ? from + 36 : from, to, ContainerInput.SWAP, player);
    }

    /** Numbers, F, Q and the middle button would take the spyglass out of the hand, or throw it away. */
    private static void ignoreItemKeys(Minecraft mc) {
        for (KeyMapping k : mc.options.keyHotbarSlots) {
            drain(k);
        }
        drain(mc.options.keySwapOffhand);
        drain(mc.options.keyDrop);
        drain(mc.options.keyPickItem);
    }

    private static void drain(KeyMapping k) {
        while (k.consumeClick()) {
            // forget it
        }
    }

    /** The game stops using an item as soon as the right button is up; here another key holds it. */
    public static boolean holds() {
        return looking;
    }

    public static float zoom() {
        return (float) zoom;
    }

    /** True if the wheel was for the spyglass, also for one used with the right button. */
    public static boolean wheel(double turn) {
        Minecraft mc = Minecraft.getInstance();
        if (turn == 0 || !firstPerson(mc) || mc.gui.screen() != null || mc.gui.overlay() != null) {
            return false;
        }
        zoom = Math.clamp(turn > 0 ? zoom / STEP : zoom * STEP, CLOSEST, WIDEST);
        return true;
    }

    /** The closer the picture, the slower the mouse. */
    public static double turn() {
        return firstPerson(Minecraft.getInstance()) ? zoom / USUAL : 1;
    }

    private static boolean firstPerson(Minecraft mc) {
        return mc.player != null && mc.player.isScoping() && mc.options.getCameraType().isFirstPerson();
    }
}
