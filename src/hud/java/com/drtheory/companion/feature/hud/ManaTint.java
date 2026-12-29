package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.CastArtifact;
import com.drtheory.companion.ui.CoreTokens;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Mana affordability on casting shortcuts and artifact icons. */
public final class ManaTint {
    private static final int MAX_MANA = 100;
    private static final int FULL_FRAME = 40;
    private static final int ABILITY_COST = 35, JUMP_COST = 20;
    private static final Pattern COST = Pattern.compile("^(\\d+)\\s+Mana$", Pattern.CASE_INSENSITIVE);
    private static final Map<String, Integer> ARTIFACT_COSTS = artifactCosts();

    enum Affordability {
        UNAVAILABLE,
        ONE_CAST,
        TWO_CASTS
    }

    private ManaTint() {}

    private static Map<String, Integer> artifactCosts() {
        Map<String, Integer> out = new HashMap<>();
        for (var artifact : WorldCatalog.section("artifacts")) {
            var stats = artifact.getAsJsonObject("stats");
            if (stats == null || !stats.has("Cost") || !artifact.has("name")) continue;
            var parsed = COST.matcher(stats.get("Cost").getAsString().trim());
            if (parsed.matches())
                out.put(artifact.get("name").getAsString().toLowerCase(Locale.ROOT), Integer.parseInt(parsed.group(1)));
        }
        return Map.copyOf(out);
    }

    static int cost(String artifactName) {
        return artifactName == null ? 0 : ARTIFACT_COSTS.getOrDefault(artifactName.toLowerCase(Locale.ROOT), 0);
    }

    static Affordability affordability(int ringFrame, int castCost) {
        if (ringFrame < 0 || castCost <= 0) return Affordability.ONE_CAST;
        int available = Math.min(ringFrame, FULL_FRAME) * MAX_MANA;
        int oneCast = castCost * FULL_FRAME;
        if (available < oneCast) return Affordability.UNAVAILABLE;
        return available >= oneCast * 2 ? Affordability.TWO_CASTS : Affordability.ONE_CAST;
    }

    private static int frame() {
        if (!HudSettings.MANA_TINT.get() || !DrBarsState.drHud()) return -1;
        int mana = DrBarsState.mana();
        return mana < 0 ? FULL_FRAME : mana;
    }

    private static void draw(Painter p, int x, int y, int size, int frame, int cost) {
        ColourToken tint = switch (affordability(frame, cost)) {
            case UNAVAILABLE -> CoreTokens.RED_STRONG;
            case TWO_CASTS -> CoreTokens.YELLOW;
            case ONE_CAST -> null;
        };
        if (tint == null) return;
        p.fill(x, y, size, size, tint.withAlphaByte(0x43));
        p.outline(x, y, size, size, tint.withAlphaByte(0xDC));
    }

    public static void shortcut(Painter p, int x, int y, int size, boolean jump) {
        draw(p, x, y, size, frame(), jump ? JUMP_COST : ABILITY_COST);
    }

    static void artifact(Painter p, ItemStack stack, int x, int y, int frame) {
        if (frame < 0 || stack.isEmpty() || !ItemKind.isDropArtifact(DrItem.str(stack, DrTags.TYPE))) return;
        draw(
                p,
                x,
                y,
                16,
                frame,
                cost(CastArtifact.abilityName(stack.getHoverName().getString())));
    }

    static void artifact(Painter p, ItemStack stack, int x, int y) {
        artifact(p, stack, x, y, frame());
    }

    static UiContribution inventory() {
        return UiContribution.of(
                        Id.of("hud", "mana_inventory"),
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.fill(),
                        15,
                        () -> new UiNode.Canvas(
                                "mana-inventory",
                                UiNode.Canvas.FRAME,
                                UiNode.Canvas.FRAME,
                                (p, w, h, pt) -> drawInventory(p)))
                .visibleWhen(HudSettings.MANA_TINT)
                .onScreens(Screens::isContainer)
                .asFixed();
    }

    private static void drawInventory(Painter p) {
        int frame = frame();
        if (frame < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        Inventory inventory = mc.player.getInventory();
        int left = Screens.left(screen), top = Screens.top(screen);
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container == inventory) artifact(p, slot.getItem(), left + slot.x, top + slot.y, frame);
        }
    }

    static UiContribution vanillaHotbar() {
        return UiContribution.of(
                        Id.of("hud", "mana_hotbar"),
                        UiSurface.OVERLAY,
                        UiAnchor.fill(),
                        8,
                        () -> ActionBar.on()
                                ? null
                                : new UiNode.Canvas(
                                        "mana-hotbar",
                                        UiNode.Canvas.FRAME,
                                        UiNode.Canvas.FRAME,
                                        (p, w, h, pt) -> drawHotbar(p, w, h)))
                .visibleWhen(HudSettings.MANA_TINT)
                .asFixed()
                .inPhase(HudPhase.FRAME);
    }

    private static void drawHotbar(Painter p, int width, int height) {
        int frame = frame();
        if (frame < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return;
        Inventory inventory = mc.player.getInventory();
        int x = width / 2 - 88;
        for (int i = 0; i < Inventory.getSelectionSize(); i++)
            artifact(p, inventory.getItem(i), x + i * 20, height - 19, frame);
    }
}
