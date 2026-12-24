package com.drtheory.companion.feature.protection;

import com.drtheory.companion.core.text.DrDialogs;
import net.minecraft.world.inventory.ContainerInput;

/**
 * Which container clicks a protected item must not take part in (pure: everything is passed in, nothing is read from the game).
 * <ul>
 *   <li>A modifier on the cursor (any orb, affix, enchant or protection scroll) onto a protected item: refused in every screen, for every
 *       click type (a left or right click, a drag spread, a number key).</li>
 *   <li>In the Enchanter and the Weaponsmith / Armorsmith (D2): a protected item may not enter the item slot 13 (shift-click from a
 *       player slot, placed from the cursor, number-key swapped in), and slot 22 (Imprint / the anvil) may not be clicked while a
 *       protected item sits in slot 13.</li>
 * </ul>
 * The Village Refinery and the University Master are not guarded (D6).
 */
public final class ProtectionGuard {

    public static final int ITEM_SLOT = 13, ACTION_SLOT = 22;

    public enum Kind {
        INVENTORY,
        ENCHANTER,
        WEAPONSMITH,
        ARMORSMITH,
        /** The "Merchant - Scrap Gear" screen (the item lock refuses its button). */
        SCRAP_MERCHANT,
        /** The "Merchant - Exchange Trinkets" screen (the item lock refuses its button). */
        TRINKET_MERCHANT,
        OTHER;

        /** Whether the screen has an item slot 13 and an action slot 22 that are guarded. */
        public boolean guarded() {
            return this == ENCHANTER || this == WEAPONSMITH || this == ARMORSMITH;
        }
    }

    /** Why a click was refused. */
    public enum Verdict {
        ALLOW,
        MODIFIER_ON_PROTECTED,
        PROTECTED_INTO_SLOT,
        ACTION_WITH_PROTECTED
    }

    /**
     * One click. {@code slot} is the menu slot index (-1 and below: outside the window / no slot); {@code playerSlot} whether it is a slot
     * of the player's inventory (not of the container). {@code carriedType} is the cursor stack's dr:type (null when it has none or the
     * cursor is empty). The booleans say what the guard cannot know itself: whether the clicked slot's item, the cursor's item, the
     * number-key's hotbar item (SWAP only) and the item in container slot 13 are protected.
     */
    public record Click(
            Kind screen,
            int slot,
            boolean playerSlot,
            ContainerInput input,
            String carriedType,
            boolean carriedProtected,
            boolean slotProtected,
            boolean hotbarProtected,
            boolean itemSlotProtected) {}

    /** The screen kind from its title (the Enchanter and the smiths are told apart by it); {@code inventory} is the survival inventory. */
    public static Kind kindOf(boolean inventory, String title) {
        if (inventory) return Kind.INVENTORY;
        String t = DrDialogs.visible(title).trim(); // the merchants' titles start with DR's private-use glyphs
        if (t.endsWith("Merchant - Scrap Gear")) return Kind.SCRAP_MERCHANT;
        if (t.endsWith("Merchant - Exchange Trinkets")) return Kind.TRINKET_MERCHANT;
        return switch (t) {
            case "Enchanter" -> Kind.ENCHANTER;
            case "Weaponsmith" -> Kind.WEAPONSMITH;
            case "Armorsmith" -> Kind.ARMORSMITH;
            default -> Kind.OTHER;
        };
    }

    /** Whether a dr:type is something applied by dropping it on an item: orbs, affixes, enchant scrolls and protection scrolls. */
    public static boolean isModifier(String type) {
        if (type == null) return false;
        return type.endsWith("_ORB")
                || type.equals("AFFIX")
                || type.equals("SCROLL_WEAPON")
                || type.equals("SCROLL_ARMOR")
                || type.equals("PROTECTION_SCROLL");
    }

    public static Verdict decide(Click c) {
        if (c.slot() < 0) return Verdict.ALLOW; // outside the window, a drag's start / end
        // A modifier held on the cursor onto a protected item, whatever the click.
        if (isModifier(c.carriedType()) && c.slotProtected()) return Verdict.MODIFIER_ON_PROTECTED;
        if (!c.screen().guarded()) return Verdict.ALLOW;
        if (!c.playerSlot()) {
            if (c.slot() == ACTION_SLOT && c.itemSlotProtected()) return Verdict.ACTION_WITH_PROTECTED;
            if (c.slot() == ITEM_SLOT) {
                boolean in = switch (c.input()) {
                    case PICKUP, QUICK_CRAFT -> c.carriedProtected();
                    case SWAP -> c.hotbarProtected();
                    default -> false;
                };
                if (in) return Verdict.PROTECTED_INTO_SLOT;
            }
        } else if (c.input() == ContainerInput.QUICK_MOVE && c.slotProtected()) {
            return Verdict.PROTECTED_INTO_SLOT; // shift-click from a player slot goes into slot 13
        }
        return Verdict.ALLOW;
    }

    /** A stack as the guard sees it: its display name and whether it is protected (empty stacks are {@link #NONE}). */
    public record Seen(String name, boolean prot) {
        public static final Seen NONE = new Seen("", false);
    }

    /** The outcome of {@link #check}: the verdict and the name of the item the message is about. */
    public record Result(Verdict verdict, String name) {}

    /** Whether a slot belongs to the player's inventory: its container is the player's inventory object (identity). */
    public static boolean isPlayerSlot(Object slotContainer, Object playerInventory) {
        return slotContainer != null && slotContainer == playerInventory;
    }

    /** The player-inventory index a number key / offhand SWAP takes from (0-8, 40), or -1 for any other click. */
    public static int swapIndex(ContainerInput input, int slot) {
        // For a SWAP the click's "button" is the hotbar slot (0-8) or 40 for the offhand, not a mouse button.
        return input == ContainerInput.SWAP && ((slot >= 0 && slot <= 8) || slot == 40) ? slot : -1;
    }

    /**
     * Builds the guard's {@link Click} from plain data and decides it. {@code item13} is only looked at in the guarded screens.
     * The name is of the item the refusal is about: the clicked item for a modifier, the item in slot 13 for the action slot, and for
     * an item entering slot 13 the cursor's, the hotbar's or the shift-clicked one, whichever entered.
     */
    public static Result check(
            Kind kind,
            int slot,
            boolean playerSlot,
            ContainerInput input,
            String carriedType,
            Seen carried,
            Seen clicked,
            Seen hotbar,
            Seen item13) {
        Seen i13 = kind.guarded() ? item13 : Seen.NONE;
        Verdict v = decide(new Click(
                kind, slot, playerSlot, input, carriedType, carried.prot(), clicked.prot(), hotbar.prot(), i13.prot()));
        Seen shown = switch (v) {
            case ALLOW -> Seen.NONE;
            case MODIFIER_ON_PROTECTED -> clicked;
            case ACTION_WITH_PROTECTED -> i13;
            case PROTECTED_INTO_SLOT -> playerSlot ? clicked : input == ContainerInput.SWAP ? hotbar : carried;
        };
        return new Result(v, shown.name());
    }

    /**
     * DR's dialog screens (the Weaponsmith, Armorsmith and Enchanter since 2026-12-03): a click that changes the picked item (Augment,
     * Imprint, Remove Imprint) is refused when that item is protected; tabs and item picks always pass.
     */
    public static boolean dialogBlocks(DrDialogs.Kind kind, boolean pickedProtected) {
        return kind != null && kind.modifiesItem() && pickedProtected;
    }

    private ProtectionGuard() {}
}
