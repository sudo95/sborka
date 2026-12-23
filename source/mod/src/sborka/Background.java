package sborka;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import sborka.core.Sealed;

/**
 * The pack's own menu picture. It is stored encrypted, because the repository is open to everyone and the picture is not:
 * it opens for those who have our server in their list. Everyone else keeps the game's panorama.
 */
public final class Background {
    private static final Identifier PICTURE = Identifier.fromNamespaceAndPath("sborka", "menu_picture");
    private static final CountDownLatch READY = new CountDownLatch(1);
    private static volatile byte[] png;
    private static volatile int w, h;
    private static boolean registered;

    /** Slow on purpose (it is a password check), so it runs in the background while the game is starting. */
    static void open() {
        try (InputStream in = Background.class.getResourceAsStream("/assets/sborka/menu.bin")) {
            if (in == null) return;
            byte[] file = in.readAllBytes();
            Path dir = FabricLoader.getInstance().getGameDir(), known = dir.resolve("sborka/menu.key");
            for (String address : addresses(dir, known)) {
                byte[] data = Sealed.open(file, address);
                if (data == null) continue;
                ByteBuffer header = ByteBuffer.wrap(data, 16, 8); // width and height in the first block of a PNG
                w = header.getInt();
                h = header.getInt();
                png = data;
                if (Files.isDirectory(known.getParent())) Files.writeString(known, address); // still opens if the server leaves the list
                return;
            }
            SborkaMod.LOG.info("Нашего сервера нет в списке, фон меню обычный");
        } catch (Exception e) { SborkaMod.LOG.warn("Не открыт фон меню", e); }
        finally { READY.countDown(); }
    }

    private static Set<String> addresses(Path dir, Path known) throws IOException {
        Set<String> all = new LinkedHashSet<>();
        if (Files.exists(known)) all.add(Files.readString(known).trim());
        Path list = dir.resolve("servers.dat");
        CompoundTag servers = Files.exists(list) ? NbtIo.read(list) : null;
        if (servers != null) servers.getListOrEmpty("servers").compoundStream().limit(30)
                .map(s -> s.getStringOr("ip", "").trim().toLowerCase(Locale.ROOT).replaceFirst(":25565$", "").replaceFirst("\\.$", ""))
                .filter(s -> !s.isEmpty()).forEach(all::add);
        return all;
    }

    /** For the first main menu: by then the picture has normally been open for a long time. */
    static boolean present() {
        try { READY.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return png != null && Settings.picture;
    }

    /** Whether this player has the picture at all. */
    static boolean opened() { return png != null; }

    public static boolean draw(GuiGraphicsExtractor graphics, int width, int height) {
        if (png == null || !Settings.picture) return false;
        if (!registered) {
            registered = true;
            Minecraft.getInstance().getTextureManager().registerProvider(PICTURE, new TextureProvider2d() {
                @Override
                public TextureContents prepareState(ResourceManager resources, Identifier id) throws IOException {
                    return new TextureContents(NativeImage.read(png), new TextureMetadataSection(true, true, MipmapStrategy.AUTO, TextureMetadataSection.DEFAULT_ALPHA_CUTOFF_BIAS));
                }
            });
        }
        Fit f = fit(width, height);
        graphics.blit(GuiPipeline.TEXTURED, PICTURE, 0, 0, f.left, f.top, width, height, f.width, f.height);
        graphics.nextStratum(); // the blur of the other menus only reaches layers below the current one
        return true;
    }

    /** Size of the whole picture and how much of it is cut off on the left and at the top. */
    record Fit(int width, int height, float left, float top) {
        float y(float share) { return height * share - top; }
    }

    /** Fills the whole window and keeps the proportions, the extra is cut off evenly. */
    static Fit fit(int width, int height) {
        float scale = Math.max((float) width / w, (float) height / h);
        int fullW = Math.max(width, Math.round(w * scale)), fullH = Math.max(height, Math.round(h * scale));
        return new Fit(fullW, fullH, (fullW - width) / 2f, (fullH - height) / 2f);
    }
}
