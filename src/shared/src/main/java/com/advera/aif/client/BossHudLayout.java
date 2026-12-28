package com.advera.aif.client;

import com.advera.aif.BossAccess;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** One pass of the health overlay, in scaled GUI pixels. All bottoms are exclusive. */
public final class BossHudLayout {
    private static final Map<Object, Decoration> BARS = new WeakHashMap<>();
    private static final Map<ResourceLocation, Double> HEIGHTS = new HashMap<>();
    private static BossHudLayout frame;
    private final GuiGraphics graphics;
    private Object measured;
    int rows, custom, extraLives, lastY, increment, bottom;
    String texture = "-";

    private BossHudLayout(GuiGraphics graphics) {
        this.graphics = graphics;
    }

    /** Only rows visited by this render pass count, including replacements of a cancelled row. */
    public static void begin(GuiGraphics graphics) {
        frame = new BossHudLayout(graphics);
    }

    static BossHudLayout finish(GuiGraphics graphics) {
        var result = frame;
        frame = null;
        return result != null && result.graphics == graphics ? result : new BossHudLayout(graphics);
    }

    // Cataclysm's 16/32px sheets include transparent padding. Resolve the visible rows only
    // when resources change, including packs that replace a sprite at higher resolution.
    static void reload(ResourceManager manager) {
        HEIGHTS.clear();
        BARS.clear();
        for (var entry :
                manager.listResources(
                                "textures/gui/boss_bar",
                                id ->
                                        id.getNamespace().equals("cataclysm")
                                                && id.getPath().endsWith("_overlay.png"))
                        .entrySet()) {
            try (var in = entry.getValue().open();
                    var image = NativeImage.read(NativeImage.Format.RGBA, in)) {
                HEIGHTS.put(entry.getKey(), visibleFraction(image));
            } catch (IOException | RuntimeException unavailable) {
                LogUtils.getLogger()
                        .debug(
                                "Using full boss overlay height for {}",
                                entry.getKey(),
                                unavailable);
            }
        }
    }

    private static double visibleFraction(NativeImage image) {
        for (int y = image.getHeight() - 1; y >= 0; y--)
            for (int x = 0; x < image.getWidth(); x++)
                if ((image.getPixelRGBA(x, y) >>> 24) != 0)
                    return (double) (y + 1) / image.getHeight();
        return 0;
    }

    private record Decoration(int baseY, int baseHeight, int overlayEnd, String name) {
        static Decoration read(Object bar) {
            int y = BossAccess.num(bar, "getBaseOffsetY");
            int height = BossAccess.num(bar, "getBaseHeight", 5);
            int end = height;
            String name = "-";
            if (BossAccess.bool(bar, "hasOverlay")
                    && BossAccess.get(bar, "getOverlayTexture")
                            instanceof ResourceLocation texture) {
                int imageHeight = BossAccess.num(bar, "getOverlayHeight", 32);
                int visible = (int) Math.ceil(imageHeight * HEIGHTS.getOrDefault(texture, 1.0));
                end = Math.max(height, BossAccess.num(bar, "getOverlayOffsetY") + visible);
                name = texture.getPath();
            }
            return new Decoration(y, height, end, name);
        }

        int bottom(int y, boolean lives) {
            // NeoForge places a 16px icon two pixels below the health fill.
            return y + baseY + Math.max(overlayEnd, lives ? baseHeight + 2 + 16 : baseHeight);
        }
    }

    /**
     * Called at the return of the original custom renderer, only when that renderer actually ran.
     */
    public static void custom(
            GuiGraphics g, Object event, int y, int advance, Object bar, boolean lives) {
        var f = frame;
        if (f == null || f.graphics != g) return;
        var decoration = BARS.computeIfAbsent(bar, Decoration::read);
        f.measured = event;
        f.custom++;
        if (lives) f.extraLives++;
        f.record(y, advance, decoration.bottom(y, lives), decoration.name());
    }

    /** The lowest-priority loader listener also receives cancelled events. It never edits them. */
    static void row(GuiGraphics g, Object event, int y, int advance, boolean canceled) {
        var f = frame;
        if (f == null || f.graphics != g) return;
        if (event == f.measured) {
            f.measured = null;
            f.increment = advance;
            return;
        }
        // Other custom renderers can reserve a row, or consume the event without occupying space.
        if (canceled && advance <= 0) return;
        int extent = canceled ? Math.max(5, advance) : 5;
        f.record(y, advance, y + extent, canceled ? "replacement" : "vanilla");
    }

    private void record(int y, int advance, int end, String name) {
        rows++;
        lastY = y;
        increment = advance;
        // The title may extend below a negatively offset auxiliary bar.
        end = Math.max(end, y + 1);
        if (end > bottom) {
            bottom = end;
            texture = name;
        }
    }

    /** Leave two clear pixels above even the raised poise threshold marks. */
    int poiseY() {
        return bottom + 4;
    }
}
