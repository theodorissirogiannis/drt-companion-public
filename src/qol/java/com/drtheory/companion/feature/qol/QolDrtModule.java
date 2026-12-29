package com.drtheory.companion.feature.qol;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.qol.death.DeathFeature;
import com.drtheory.companion.feature.qol.upgrade.api.UpgradeFeature;
import com.drtheory.companion.platform.QolPolicy;
import com.drtheory.companion.platform.input.Tooltip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * The Quality of Life module: the tooltip extras (roll quality, NBT, upgrade preview) and the three small switches the
 * base reads through {@link QolPolicy} (fish glow, hidden held name, hidden equip lines). It is also the parent of the
 * death and dry modules: off, they do not run.
 */
public final class QolDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:qol}. */
    public static final Id ID = Id.of("qol");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.qol",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("map")),
                        true,
                        ModuleDescriptor.Activation.ALWAYS)
                .withOrder(30);
    }

    @Override
    public void register(ModuleContext ctx) {
        QolSettings.register(ctx);
        // The death messages (they read the map's region names when the map is on).
        DeathFeature.register(ctx);
        QolPolicy.bind(
                ID, QolSettings.FISH_GLOW::get, QolSettings.HIDE_HELD_NAME::get, QolSettings.HIDE_EQUIP_LINES::get);
        QolPolicy.bindCrosshair(TargetCrosshair::now);
        // Hold Shift over gear: its lines are noted before the other handlers change them, for the upgrade preview.
        ctx.inputs()
                .row(Tooltip.class, InputPhase.MODIFY, "upgrade-preview", "upgrade-preview", InputFailure.PASS, t -> {
                    UpgradeFeature.onTooltip(
                            t.stack(),
                            t.lines(),
                            InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                                    || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT));
                    return false;
                });
        ctx.inputs().row(Tooltip.class, InputPhase.MODIFY, "gear-origin", "gear-origin", InputFailure.PASS, t -> {
            GearOrigin.add(t.stack(), t.lines());
            return false;
        });
        // The quality roll lines, with the HUD module on.
        ctx.inputs().row(Tooltip.class, InputPhase.MODIFY, "quality-roll", "quality-roll", InputFailure.PASS, t -> {
            if (!Settings.MODULE_HUD.get()) return false;
            List<String> text = new ArrayList<>();
            for (Component c : t.lines()) text.add(c.getString());
            var gear = UpgradeFeature.gear(t.stack(), text);
            if (QolSettings.QUALITY_ROLL.get())
                QualityRoll.eliteSource(
                        t.lines(),
                        gear,
                        DrItem.str(t.stack(), DrTags.CUSTOM_SET),
                        t.stack().getHoverName().getString());
            QualityRoll.onTooltip(t.lines(), gear);
            return false;
        });
        // Hold Alt over an item: its custom data (NBT) under the tooltip, when the setting is on.
        ctx.inputs().row(Tooltip.class, InputPhase.MODIFY, "nbt-tooltip", "nbt-tooltip", InputFailure.PASS, t -> {
            NbtTooltip.onTooltip(
                    t.stack(),
                    t.lines(),
                    InputConstants.isKeyDown(InputConstants.KEY_LALT)
                            || InputConstants.isKeyDown(InputConstants.KEY_RALT));
            return false;
        });
        ctx.ui().contribute(SlotGlowSlot.contribution());
        ctx.ui().contribute(UpgradeFeature.contribution());
    }
}
