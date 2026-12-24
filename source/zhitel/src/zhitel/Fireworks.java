package zhitel;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The feast for a found book. Only the player sees it: no rockets are spent and the server knows nothing. */
final class Fireworks {
    private static final int[] COLORS = {0xFF3B30, 0xFFCC00, 0x34C759, 0x32ADE6, 0xAF52DE, 0xFF8AD8, 0xFFFFFF};
    private static final int SHOTS = 12, PAUSE = 6;
    private static int left, wait, sparkle, title;
    private static @Nullable Villager seller;
    private static Vec3 around = Vec3.ZERO;

    static void start(Villager v, MerchantOffer offer) {
        Minecraft mc = Minecraft.getInstance();
        int price = offer.getCostA().getCount();
        mc.gui.hud.resetTitleTimes();
        mc.gui.hud.setSubtitle(Component.literal("за " + price + " " + emeralds(price)).withStyle(ChatFormatting.GREEN));
        mc.gui.hud.setTitle(Component.literal(Books.name(offer.getResult())).withStyle(ChatFormatting.GOLD));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1));
        around = v.getEyePosition().add(0, 1.5, 0);
        left = SHOTS;
        wait = 0;
        seller = v;
        sparkle = 300;
        title = 100; // how long the game keeps a title: 10 + 70 + 20
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            left = sparkle = title = 0;
            seller = null;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        title = Math.max(0, title - 1);
        sparkle(mc.level);
        if (left == 0) {
            return;
        }
        if (wait-- > 0) {
            return;
        }
        wait = PAUSE;
        left--;
        RandomSource r = mc.level.getRandom();
        Vec3 at = place(mc.level, mc.player, r);
        FireworkExplosion.Shape shape = FireworkExplosion.Shape.values()[r.nextInt(FireworkExplosion.Shape.values().length)];
        IntList colors = IntList.of(color(r), color(r)), fade = IntList.of(color(r));
        mc.level.createFireworks(at.x, at.y, at.z, 0, 0, 0, List.of(new FireworkExplosion(shape, colors, fade, r.nextBoolean(), r.nextBoolean())), true);
    }

    /** The big words are in the middle of the screen now, so the card has to make room. */
    static boolean titled() {
        return title > 0;
    }

    /** Green sparks on the right villager for a while: there may be several of them side by side. */
    private static void sparkle(ClientLevel level) {
        if (sparkle == 0 || seller == null) {
            return;
        }
        sparkle = seller.isRemoved() || seller.level() != level ? 0 : sparkle - 1;
        if (sparkle == 0) {
            seller = null;
        } else if (sparkle % 3 == 0) {
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, seller.getRandomX(1), seller.getRandomY() + 0.3, seller.getRandomZ(1), 0, 0, 0);
        }
    }

    /** Trading halls are cramped, so a spot the player really sees is tried first, in front of the eyes. */
    private static Vec3 place(ClientLevel level, LocalPlayer player, RandomSource r) {
        Vec3 eye = player.getEyePosition();
        for (int i = 0; i < 12; i++) {
            Vec3 to = eye.add(Vec3.directionFromRotation(player.getXRot() - 5 - r.nextInt(25), player.getYRot() - 35 + r.nextInt(71)).scale(4 + r.nextInt(5)));
            HitResult hit = level.clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
            double free = hit.getType() == HitResult.Type.MISS ? eye.distanceTo(to) : eye.distanceTo(hit.getLocation()) - 0.5;
            if (free > 2) {
                return eye.add(to.subtract(eye).normalize().scale(free));
            }
        }
        return around;
    }

    private static int color(RandomSource r) {
        return COLORS[r.nextInt(COLORS.length)];
    }

    static String emeralds(int n) {
        int ten = n % 10, hundred = n % 100;
        return ten == 1 && hundred != 11 ? "изумруд" : ten >= 2 && ten <= 4 && (hundred < 12 || hundred > 14) ? "изумруда" : "изумрудов";
    }
}
