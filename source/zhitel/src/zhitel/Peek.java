package zhitel;

import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.jspecify.annotations.Nullable;
import zhitel.mixin.GameModeAccess;

/**
 * Reads a villager's goods without the trade window. The server tells them only to someone who clicks, so the mod clicks
 * and closes the trade in the same moment, and keeps the answer from opening the window. Because both packets leave
 * together, the villager is free again at once and the closing can never hit a chest opened later.
 */
public final class Peek {
    /** Ticks after which goods under the crosshair are asked for again: stock and prices change. */
    private static final int REFRESH = 40;
    /** Extra reach for a villager who has just got a job; the server itself allows 3. */
    private static final double NEAR = 2;

    /** The trade window has three slots of its own, then come the player's. */
    private static final int OWN_SLOTS = 3;

    record Goods(MerchantOffers offers, int level, int xp, long at) {}

    private static final Map<Integer, VillagerData> known = new HashMap<>();
    private static final Map<Integer, Goods> goods = new HashMap<>();
    private static final Set<Integer> fresh = new LinkedHashSet<>(), celebrated = new HashSet<>();
    private static @Nullable ClientLevel world;
    private static @Nullable MerchantMenu hidden;
    private static int asked = -1, shown = -1;
    private static long tick, askedAt, shownUntil, quietUntil, closeAt;
    private static boolean clickedToo;

    static void tick(Minecraft mc) {
        tick++;
        LocalPlayer player = mc.player;
        if (mc.level != world) {
            known.clear();
            goods.clear();
            fresh.clear();
            celebrated.clear();
            world = mc.level;
            hidden = null;
            asked = shown = -1;
            closeAt = quietUntil = 0;
        }
        if (world == null || player == null) {
            return;
        }
        if (asked != -1 && tick > askedAt + 20 + roundTrip(player)) {
            asked = -1; // busy with someone else, or too far for the server
        }
        if (closeAt != 0 && tick >= closeAt) {
            closeAt = 0;
            if (mc.gui.screen() == null) {
                player.connection.send(new ServerboundContainerClosePacket(player.containerMenu.containerId));
            }
        }
        if (!Settings.show) {
            return;
        }
        watch(player);
        AbstractVillager look = mc.crosshairPickEntity instanceof AbstractVillager v && v.isAlive() ? v : null;
        if (look != null) {
            show(look.getId(), 8);
        } else if (tick > shownUntil) {
            shown = -1;
        }
        if (asked != -1 || tick < quietUntil || mc.gui.screen() != null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        for (int id : fresh) {
            if (world.getEntity(id) instanceof AbstractVillager v && ask(mc, player, v)) {
                return;
            }
        }
        if (look != null) {
            Goods g = goods.get(look.getId());
            if (g == null || tick - g.at >= REFRESH) {
                ask(mc, player, look);
            }
        }
    }

    /** Notices villagers nearby who lose or get a job, whichever way the player looks. */
    private static void watch(LocalPlayer player) {
        Set<Integer> here = new HashSet<>();
        for (Villager v : world.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(8), Entity::isAlive)) {
            int id = v.getId();
            here.add(id);
            VillagerData now = v.getVillagerData(), was = known.put(id, now);
            if (was == null || was.equals(now)) {
                continue;
            }
            boolean had = goods.remove(id) != null;
            if (!was.profession().equals(now.profession())) {
                celebrated.remove(id);
                fresh.remove(id);
                if (trades(v)) {
                    fresh.add(id);
                } else if (had) {
                    show(id, 100);
                }
            }
        }
        known.keySet().retainAll(here);
        fresh.retainAll(here);
        goods.keySet().removeIf(id -> world.getEntity(id) == null);
    }

    static boolean trades(AbstractVillager v) {
        return !v.isBaby() && (!(v instanceof Villager w) || w.getVillagerData().profession().value().getTrades(w.getVillagerData().level()) != null);
    }

    private static boolean ask(Minecraft mc, LocalPlayer player, AbstractVillager v) {
        if (!trades(v) || v.isSleeping() || !player.isWithinEntityInteractionRange(v, NEAR) || mc.gameMode == null) {
            return false;
        }
        // the left hand first: the server then counts no conversation and the villager never shakes his head
        InteractionHand hand = harmless(player, InteractionHand.OFF_HAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (!harmless(player, hand)) {
            return false;
        }
        ((GameModeAccess) mc.gameMode).zhitel$sendCarriedItem();
        player.connection.send(new ServerboundInteractPacket(v.getId(), hand, v.getBoundingBox().getCenter().subtract(v.position()), player.isShiftKeyDown()));
        player.connection.send(new ServerboundContainerClosePacket(player.containerMenu.containerId));
        asked = v.getId();
        askedAt = tick;
        clickedToo = false;
        return true;
    }

    /** A name tag or a spawn egg would act on the villager instead of opening the trade. */
    private static boolean harmless(LocalPlayer player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        return !s.is(Items.NAME_TAG) && !(s.getItem() instanceof SpawnEggItem) && !player.getCooldowns().isOnCooldown(s);
    }

    private static int roundTrip(LocalPlayer player) {
        PlayerInfo i = player.connection.getPlayerInfo(player.getUUID());
        return i == null ? 10 : 2 * i.getLatency() / 50;
    }

    /** The player clicked by hand: stay silent until the window had time to open, or our closing would hit it. */
    public static void clicked(boolean villager) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            quietUntil = tick + 6 + roundTrip(player);
            clickedToo |= villager && asked != -1;
        }
    }

    public static boolean opened(ClientboundOpenScreenPacket p) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (asked == -1 || player == null || p.getType() != MenuType.MERCHANT) {
            hidden = null;
            closeAt = 0;
            return false;
        }
        hidden = new MerchantMenu(p.getContainerId(), player.getInventory());
        return true;
    }

    /**
     * The answer also carries the player's own inventory, and the server believes it has arrived. Usually it is what the
     * player has anyway. If not, it may be news, or it may be older than what the player has just moved, and nobody can
     * tell which; so it is never applied, the server is asked for the inventory as it is after everything sent so far.
     */
    public static boolean contents(ClientboundContainerSetContentPacket p) {
        if (hidden == null || p.containerId() != hidden.containerId) {
            return false;
        }
        for (int i = OWN_SLOTS; i < p.items().size(); i++) {
            if (!ItemStack.matches(p.items().get(i), hidden.getSlot(i).getItem())) {
                resync();
                break;
            }
        }
        return true;
    }

    public static boolean slot(ClientboundContainerSetSlotPacket p) {
        if (hidden == null || p.getContainerId() != hidden.containerId) {
            return false;
        }
        resync();
        return true;
    }

    /** A click on nothing that names an impossible state: the server does nothing and sends the whole inventory. */
    private static void resync() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.connection.send(new ServerboundContainerClickPacket(player.inventoryMenu.containerId, -1, (short) -999, (byte) 0, ContainerInput.PICKUP,
                    Int2ObjectMaps.emptyMap(), HashedStack.EMPTY));
        }
    }

    public static boolean offers(ClientboundMerchantOffersPacket p) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (hidden == null || p.getContainerId() != hidden.containerId || asked == -1 || player == null || world == null) {
            return false;
        }
        int id = asked;
        asked = -1;
        if (clickedToo) { // if that click's own window does not come, it was the one hidden here: let the server close it
            closeAt = tick + 10 + roundTrip(player);
        }
        Goods g = new Goods(p.getOffers(), p.getVillagerLevel(), p.getVillagerXp(), tick);
        goods.put(id, g);
        if (fresh.remove(id)) {
            show(id, 300);
        }
        if (g.level <= 1 && g.xp == 0 && world.getEntity(id) instanceof Villager v) {
            for (MerchantOffer o : g.offers) {
                if (Books.wanted(o.getResult()) && celebrated.add(id)) {
                    show(id, 300);
                    Fireworks.start(v, o);
                }
            }
        }
        return true;
    }

    /** The player chose other books: goods already seen may be the right ones now. */
    static void chosen() {
        celebrated.clear();
        goods.clear();
    }

    private static void show(int id, int ticks) {
        shownUntil = shown == id ? Math.max(shownUntil, tick + ticks) : tick + ticks;
        shown = id;
    }

    static @Nullable AbstractVillager shown() {
        return Settings.show && world != null && shown != -1 && world.getEntity(shown) instanceof AbstractVillager v ? v : null;
    }

    static @Nullable Goods goods(AbstractVillager v) {
        return goods.get(v.getId());
    }
}
