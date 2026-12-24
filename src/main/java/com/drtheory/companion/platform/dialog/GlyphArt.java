package com.drtheory.companion.platform.dialog;

import com.drtheory.companion.core.text.GlyphBounds;
import com.drtheory.companion.core.text.IconCut;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.platform.NativeImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The opaque bounds of the bitmap glyphs of DR's fonts ({@code dungeonrealms:menu*}), read from the glyphs the game loaded: the
 * font manager's font set of the font, its bitmap providers, the glyph of the code point (cell offset and size in the provider's
 * image) and the image's alpha. The classes are the game's private ones, so this goes through reflection and answers null when
 * anything is not as expected (the caller then keeps the whole cell). Results are cached per font set, so a resource reload (new
 * font sets) is read again.
 */
public final class GlyphArt {

    private record Key(Identifier font, int cp) {}

    private static final Map<Key, @Nullable GlyphBounds> CACHE = new HashMap<>();
    /** The font set each font's entries were read from: a font whose set changed (a resource reload) is read again. */
    private static final Map<Identifier, Object> READ_FROM = new HashMap<>();

    private static boolean broken;
    private static final Map<Key, @Nullable Identifier> ICONS = new HashMap<>();

    private GlyphArt() {}

    /** Whether the glyph bitmaps can be read (false once a read failed: the mod then keeps DR's art as it is). */
    public static synchronized boolean usable() {
        return !broken;
    }

    /** The opaque bounds of {@code cp} in {@code font}, or null when they cannot be read. */
    public static synchronized @Nullable GlyphBounds bounds(Identifier font, int cp) {
        if (broken) return null;
        try {
            Object set = fontSet(font);
            if (set == null) return null;
            sync(font, set);
            Key key = new Key(font, cp);
            if (CACHE.containsKey(key)) return CACHE.get(key);
            GlyphBounds b = read(set, cp);
            CACHE.put(key, b);
            return b;
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            return null;
        }
    }

    /** Drops what was read for {@code font} from an older font set (a resource reload), including its icon textures. */
    private static void sync(Identifier font, Object set) {
        if (READ_FROM.get(font) == set) return;
        CACHE.keySet().removeIf(k -> k.font().equals(font));
        ICONS.entrySet().removeIf(e -> {
            if (!e.getKey().font().equals(font)) return false;
            if (e.getValue() != null)
                Minecraft.getInstance().getTextureManager().release(e.getValue());
            return true;
        });
        READ_FROM.put(font, set);
    }

    /**
     * The texture of the icon of {@code cp} in {@code font} without its button ({@link IconCut}: the cell with the frame's ring and
     * fill made clear), registered once under a {@code drtcompanion:} id; null when the glyph cannot be read.
     */
    public static synchronized @Nullable Identifier icon(Identifier font, int cp) {
        if (broken) return null;
        try {
            Object set = fontSet(font);
            if (set == null) return null;
            sync(font, set);
            Key key = new Key(font, cp);
            if (ICONS.containsKey(key)) return ICONS.get(key);
            Identifier id = makeIcon(set, font, cp);
            ICONS.put(key, id);
            return id;
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            return null;
        }
    }

    private static @Nullable Identifier makeIcon(Object set, Identifier font, int cp)
            throws ReflectiveOperationException {
        Cell cell = cellOf(set, cp);
        if (cell == null) return null;
        int w = cell.w(), h = cell.h();
        // DR keeps each icon tab in both states (the normal and the open button, alternate code points): what the two
        // share is the icon. Without the other state, the per-pixel majority over the tabs of this state is the button.
        Cell partner = cellOf(set, cp ^ 1);
        int[] cut;
        if (partner != null && partner.w() == w && partner.h() == h) {
            cut = IconCut.pair(w, h, cell.argb(), partner.argb());
        } else {
            List<int[]> same = new ArrayList<>();
            for (int other = ICON_FIRST + (cp & 1); other <= ICON_LAST; other += 2) {
                Cell c = cellOf(set, other);
                if (c != null && c.w() == w && c.h() == h) same.add(c.argb());
            }
            cut = same.size() >= MIN_TABS
                    ? IconCut.cut(w, h, cell.argb(), IconCut.background(w, h, same))
                    : IconCut.cut(w, h, cell.argb());
        }
        NativeImage out = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setPixel(x, y, cut[y * w + x]);
        Identifier id = Identifier.fromNamespaceAndPath(
                "drtcompanion", "dialog_icon/" + font.getPath().replace('/', '_') + "/" + Integer.toHexString(cp));
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> id.toString(), out));
        return id;
    }

    /** The icon tabs' code points ({@code U+E300..E33F}). */
    private static final int ICON_FIRST = 0xE300, ICON_LAST = 0xE33F;

    /** Tabs needed to tell their shared button from the icons; with fewer the flat-fill cut is used. */
    private static final int MIN_TABS = 5;

    private record Cell(int w, int h, int[] argb) {}

    /** The pixels of {@code cp}'s bitmap cell in {@code set}, or null when it is not a bitmap glyph. */
    private static @Nullable Cell cellOf(Object set, int cp) throws ReflectiveOperationException {
        Object glyph = bitmapGlyph(set, cp);
        if (glyph == null) return null;
        int ox = (int) call(glyph, "offsetX"), oy = (int) call(glyph, "offsetY");
        int w = (int) call(glyph, "width"), h = (int) call(glyph, "height");
        Object holder = call(glyph, "imageData");
        NativeImage image = (NativeImage) field(holder.getClass(), "image").get(holder);
        int[] argb = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) argb[y * w + x] = image.getPixel(ox + x, oy + y);
        return new Cell(w, h, argb);
    }

    private static @Nullable Object fontSet(Identifier font) throws ReflectiveOperationException {
        Object manager = field(Minecraft.class, "fontManager").get(Minecraft.getInstance());
        Map<?, ?> sets = (Map<?, ?>) field(manager.getClass(), "fontSets").get(manager);
        return sets.get(font);
    }

    private static @Nullable GlyphBounds read(Object set, int cp) throws ReflectiveOperationException {
        Object glyph = bitmapGlyph(set, cp);
        return glyph == null ? null : ofGlyph(glyph);
    }

    /** The glyph of {@code cp} from the first bitmap provider of {@code set} that has it, or null. */
    private static @Nullable Object bitmapGlyph(Object set, int cp) throws ReflectiveOperationException {
        List<?> providers = (List<?>) field(set.getClass(), "allProviders").get(set);
        for (Object conditional : providers) {
            GlyphProvider p =
                    (GlyphProvider) conditional.getClass().getMethod("provider").invoke(conditional);
            if (!p.getClass().getSimpleName().equals("BitmapProvider")) continue;
            Object glyph = p.getGlyph(cp);
            if (glyph != null) return glyph;
        }
        return null;
    }

    private static GlyphBounds ofGlyph(Object glyph) throws ReflectiveOperationException {
        int ox = (int) call(glyph, "offsetX"), oy = (int) call(glyph, "offsetY");
        int w = (int) call(glyph, "width"), h = (int) call(glyph, "height");
        Object holder = call(glyph, "imageData");
        NativeImage image = (NativeImage) field(holder.getClass(), "image").get(holder);
        return GlyphBounds.of(w, h, (x, y) -> image.getLuminanceOrAlpha(ox + x, oy + y) & 0xFF);
    }

    private static Object call(Object o, String name) throws ReflectiveOperationException {
        Method m = o.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(o);
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
