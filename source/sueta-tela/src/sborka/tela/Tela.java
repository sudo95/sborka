package sborka.tela;

import dev.garon.laidtorest.inventory.CustodyEntry;
import dev.garon.laidtorest.inventory.InventoryProvider;
import dev.garon.laidtorest.inventory.RecoveryResult;
import dev.garon.laidtorest.inventory.RecoveryService;
import dev.garon.laidtorest.inventory.SlotAddress;
import dev.garon.laidtorest.menu.CorpseMenu;
import dev.garon.laidtorest.menu.CustodyContainer;
import dev.garon.laidtorest.storage.CorpseRecord;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import sborka.tela.mixin.CorpseMenuAccessor;

/**
 * Additions to Laid to Rest: a body keeps all of its owner's experience, and others may take items only one by one.
 * Inside the record the experience is a marked bottle, so the body saves it like any item. No window shows that bottle.
 */
public final class Tela implements ModInitializer, InventoryProvider {
    /** Window button of the experience bar; Laid to Rest itself uses 0 to 2. */
    public static final int BUTTON_XP = 50;
    private static final String ID = "sueta_tela";
    private static final String POINTS = "sueta_tela_points";
    private static final SlotAddress ORIGIN = new SlotAddress(ID, "", 0, false);
    /** Bottles of deaths in progress, between the snapshot and the experience drop of the same death. */
    private static final Map<UUID, ItemStack> PENDING = new HashMap<>();
    /** What each player with an open body window was last told about its experience. */
    private static final Map<UUID, XpInBody> SENT = new HashMap<>();
    private static boolean gaveExperience;

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(XpInBody.TYPE, XpInBody.CODEC);
        RecoveryService.registerProvider(this);
        ServerTickEvents.END_SERVER_TICK.register(Tela::tick);
    }

    // ---- death ----

    @Override
    public String id() {
        return ID;
    }

    @Override
    public void snapshot(ServerPlayer player, Map<ItemStack, SlotAddress> provenance) {
        PENDING.remove(player.getUUID());
        int points = Levels.points(player.experienceLevel, player.experienceProgress);
        if (points > 0) {
            ItemStack bottle = bottle(points);
            provenance.put(bottle, ORIGIN);
            PENDING.put(player.getUUID(), bottle);
        }
    }

    /** Replaces the vanilla orbs with the bottle; false if this death is not being captured. */
    public static boolean dropBottle(ServerLevel level, ServerPlayer player) {
        ItemStack bottle = PENDING.remove(player.getUUID());
        if (bottle == null) {
            return false;
        }
        player.experienceLevel = 0;
        player.experienceProgress = 0;
        player.totalExperience = 0;
        level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), bottle));
        return true;
    }

    // ---- recovery ----

    /** Needs no inventory slot, so experience comes back even when the player's inventory is full. */
    @Override
    public int restoreToOrigin(ServerPlayer player, SlotAddress origin, ItemStack stack) {
        int points = pointsIn(stack);
        if (points <= 0) {
            return 0;
        }
        give(player, points);
        gaveExperience = true;
        return stack.getCount();
    }

    /** Vanilla adds points in floats and can end a hair below the next level, so the exact level and bar are set afterwards. */
    private static void give(ServerPlayer player, int points) {
        int total = (int) Math.min(Integer.MAX_VALUE, (long) Levels.points(player.experienceLevel, player.experienceProgress) + points);
        player.giveExperiencePoints(points);
        player.experienceLevel = Levels.level(total);
        player.experienceProgress = Levels.bar(total);
    }

    public static boolean isOwner(ServerPlayer player, CorpseRecord record) {
        return player.getUUID().equals(record.owner);
    }

    public static void beforeRecovery() {
        gaveExperience = false;
    }

    /** The bottle is not an item to the player, so it is left out of the number of recovered stacks. */
    public static RecoveryResult afterRecovery(RecoveryResult r) {
        return gaveExperience && r.movedStacks() > 1
            ? new RecoveryResult(r.movedStacks() - 1, r.remainingStacks(), r.lockedStacks(), r.keptCurrentGear(), r.refused()) : r;
    }

    /** A click on the experience bar: only the experience, only to the owner. */
    public static void takeExperience(ServerPlayer player, CorpseRecord record) {
        if (!player.isAlive() || !record.isActive() || !isOwner(player, record) || RecoveryService.isMutating(record.id)) {
            return;
        }
        for (CustodyEntry e : List.copyOf(record.entries())) {
            int points = pointsIn(e);
            if (points > 0) {
                RecoveryService.debitWithdrawn(player, record, e.id(), e.stack().getCount());
                give(player, points);
            }
        }
    }

    // ---- what windows and messages show ----

    public static List<CustodyEntry> withoutExperience(List<CustodyEntry> entries) {
        return entries.stream().filter(e -> pointsIn(e) == 0).toList();
    }

    public static int experienceEntries(CorpseRecord record) {
        return (int) record.entries().stream().filter(e -> pointsIn(e) > 0).count();
    }

    public static int pointsIn(CorpseRecord record) {
        return record.entries().stream().mapToInt(Tela::pointsIn).sum();
    }

    private static int pointsIn(CustodyEntry entry) {
        return entry.isLocked() ? 0 : pointsIn(entry.stack());
    }

    private static int pointsIn(ItemStack stack) {
        return stack.is(Items.EXPERIENCE_BOTTLE) ? stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr(POINTS, 0) : 0;
    }

    private static void tick(MinecraftServer server) {
        SENT.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            openBottles(player);
            Object menu = player.containerMenu; // CorpseMenu is final, so only an Object can be cast to its accessor
            if (menu instanceof CorpseMenu && ((CorpseMenuAccessor) menu).tela$custody() instanceof CustodyContainer custody) {
                CorpseRecord record = custody.record();
                XpInBody now = new XpInBody(player.containerMenu.containerId, pointsIn(record), isOwner(player, record));
                if (!now.equals(SENT.put(player.getUUID(), now)) && ServerPlayNetworking.canSend(player, XpInBody.TYPE)) {
                    ServerPlayNetworking.send(player, now);
                }
            } else {
                SENT.remove(player.getUUID());
            }
        }
    }

    /** If a body could not be saved, its bottle fell to the ground like other items; picking it up gives the experience. */
    private static void openBottles(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int i = 0; player.isAlive() && i < inventory.getContainerSize(); i++) {
            int points = pointsIn(inventory.getItem(i));
            if (points > 0) {
                inventory.setItem(i, ItemStack.EMPTY);
                give(player, points);
            }
        }
    }

    private static ItemStack bottle(int points) {
        ItemStack stack = new ItemStack(Items.EXPERIENCE_BOTTLE);
        CompoundTag tag = new CompoundTag();
        tag.putInt(POINTS, points);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Опыт: " + Levels.level(points) + " ур.").withStyle(s -> s.withItalic(false)));
        return stack;
    }
}
