package com.drtheory.companion.api.v0;

import com.drtheory.companion.core.id.Id;
import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * One screen a module offers in the Modules menu, under the card of its owner.
 *
 * @param id unique across all modules
 * @param owner the module whose card shows it; the entry is greyed ("module off") while that module does not run
 * @param nameKey lang key of the button label
 * @param icon an optional icon name (null: none)
 * @param opens builds the screen to show, given the screen it is opened from
 */
public record MenuEntry(
        Id id, Id owner, String nameKey, @Nullable String icon, Function<Screen, Screen> opens) {}
