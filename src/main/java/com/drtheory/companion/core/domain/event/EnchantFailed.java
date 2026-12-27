package com.drtheory.companion.core.domain.event;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * An enchant scroll failed: either it saved a protected item ("Your enchantment scroll FAILED but ...") or the item was destroyed
 * ("While dealing with magical enchants, your item VANISHED." is the one seen next to a destroyed enchanted item; "Item destroyed." is kept). Only the successes show on the item, so this line is the one failure signal.
 *
 * @param destroyed whether the item was destroyed (otherwise a protection scroll saved it)
 */
public record EnchantFailed(boolean destroyed) implements DomainEvent {

    private static final Pattern LINE = Pattern.compile(
            "^(?:Your enchantment scroll FAILED but .*|(Item destroyed\\.|While dealing with magical enchants, your item VANISHED\\.))$");

    /** The failure a chat line (colour codes removed, any spacing) says, or null when it says none. */
    public static @Nullable EnchantFailed parse(@Nullable String clean) {
        if (clean == null) return null;
        Matcher m = LINE.matcher(clean.strip());
        return m.matches() ? new EnchantFailed(m.group(1) != null) : null;
    }
}
