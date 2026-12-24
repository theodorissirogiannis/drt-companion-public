package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * The rolled lines an orb of one type rerolls on an item (see the orbing plan). Every rolled entry of the orb's
 * custom-data section is a byte array of little-endian doubles (roll fractions q in 0..1) plus a trailing flag byte 1;
 * a bare double is a fixed item-kind stat (EXECUTE on swords) and is skipped. Labels, values and ranges are joined from
 * the lore; lines come in lore order. {@link #parse} is pure (a tag and lore strings), {@link #of} adapts an ItemStack.
 */
public record OrbItem(OrbType type, List<OrbLine> lines) {

    private static final Pattern RANGE = Pattern.compile("\\((\\d[^()]*)\\)");

    /** The orb type of a stack from its {@code dr:type}, or null when it is not a Reforging / Divinity orb. */
    public static OrbType orbType(ItemStack stack) {
        return OrbType.fromDrType(DrItem.str(stack, DrTags.TYPE));
    }

    /** The rolled lines of {@code stack} for {@code type}; empty when the stack has no custom data. */
    public static OrbItem of(ItemStack stack, OrbType type) {
        CompoundTag raw = null;
        List<String> lore = new ArrayList<>();
        if (stack != null && !stack.isEmpty()) {
            CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
            if (cd != null && !cd.isEmpty()) raw = cd.copyTag();
            ItemLore l = stack.get(DataComponents.LORE);
            if (l != null) for (Component c : l.lines()) lore.add(Legacy.of(c));
        }
        return parse(raw, lore, type);
    }

    /**
     * @param customData the stack's custom_data (either with {@code PublicBukkitValues} or already flattened), or null
     * @param lore       lore lines, legacy §-coded or plain
     */
    public static OrbItem parse(CompoundTag customData, List<String> lore, OrbType type) {
        List<OrbLine> out = new ArrayList<>();
        if (customData == null
                || !(DrTags.get(customData, type.section, DrTags.Order.ORB_ITEM) instanceof CompoundTag sec))
            return new OrbItem(type, out);
        Set<String> imprinted = imprints(customData);

        List<String> plain = new ArrayList<>(lore.size());
        for (String l : lore) plain.add(Strip.strip(l).trim());
        int[] segment = new int[plain.size()];
        for (int i = 0, seg = 0; i < plain.size(); i++) {
            if (plain.get(i).isEmpty()) seg++;
            segment[i] = seg;
        }
        int want = type == OrbType.REFORGE ? 0 : 1;

        Set<Integer> used = new HashSet<>();
        List<Object[]> found = new ArrayList<>(); // {loreIndex, OrbLine}
        for (String k : sec.keySet()) {
            if (!(sec.get(k) instanceof ByteArrayTag b) || !ItemRecord.isRolled(b.getAsByteArray())) continue;
            double[] q = ItemRecord.decodeDoubles(b.getAsByteArray());
            String key = k.indexOf(':') >= 0 ? k.substring(k.indexOf(':') + 1) : k;
            String label = StatNames.label("dr:" + key);
            int at = findLine(plain, segment, want, label, used);
            String value = "", range = "";
            boolean locked = imprinted.contains(key);
            if (at >= 0) {
                used.add(at);
                String line = plain.get(at);
                if (line.startsWith("*** ")) {
                    locked = true;
                    line = line.substring(4);
                }
                String body = line.substring(label.length() + 2);
                // the range is the last parenthesis that starts with a digit; "(+5)" style suffixes belong to the value
                Matcher rm = RANGE.matcher(body);
                int from = -1, to = -1;
                String rangeFound = "";
                while (rm.find()) {
                    from = rm.start();
                    to = rm.end();
                    rangeFound = rm.group(1);
                }
                if (from >= 0) {
                    range = rangeFound;
                    value = (body.substring(0, from) + body.substring(to)).trim();
                } else {
                    value = body.trim();
                }
            }
            found.add(new Object[] {at < 0 ? Integer.MAX_VALUE : at, new OrbLine(key, label, q, value, range, locked)});
        }
        found.sort((a, b) -> Integer.compare((Integer) a[0], (Integer) b[0])); // stable: unmatched keep NBT order
        for (Object[] f : found) out.add((OrbLine) f[1]);
        return new OrbItem(type, out);
    }

    /** All rolls, in lore order, locked ones included. */
    public List<OrbLine.Row> rows() {
        List<OrbLine.Row> out = new ArrayList<>();
        for (OrbLine l : lines) out.addAll(l.rows());
        return out;
    }

    /** The rolls a target can be set on (imprinted lines excluded). */
    public List<OrbLine.Row> targetableRows() {
        List<OrbLine.Row> out = new ArrayList<>();
        for (OrbLine.Row r : rows()) if (!r.locked()) out.add(r);
        return out;
    }

    /** rowKey to the stored roll fraction of every roll (locked ones too): only compared to see that an orb changed the item. */
    public Map<String, Double> qs() {
        Map<String, Double> out = new LinkedHashMap<>();
        for (OrbLine.Row r : rows()) out.put(r.rowKey(), r.q());
        return out;
    }

    /** rowKey to the shown value's roll fraction (0..1) of every roll: what {@code OrbOdds.met} checks after each orb. */
    public Map<String, Double> rolls() {
        Map<String, Double> out = new LinkedHashMap<>();
        for (OrbLine.Row r : rows()) out.put(r.rowKey(), r.now());
        return out;
    }

    /** rowKey to the possible values of every roll: what {@code OrbOdds.chance} needs. */
    public Map<String, OrbSpread> spreads() {
        Map<String, OrbSpread> out = new LinkedHashMap<>();
        for (OrbLine.Row r : rows()) out.put(r.rowKey(), r.spread());
        return out;
    }

    /** First unused lore line "[*** ]LABEL: ..." in the wanted segment, else anywhere; -1 when none. */
    private static int findLine(List<String> plain, int[] segment, int want, String label, Set<Integer> used) {
        String head = label + ": ";
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < plain.size(); i++) {
                if (used.contains(i) || (pass == 0 && segment[i] != want)) continue;
                String l = plain.get(i);
                if (l.startsWith("*** ")) l = l.substring(4);
                if (l.startsWith(head)) return i;
            }
        }
        return -1;
    }

    private static Set<String> imprints(CompoundTag raw) {
        Set<String> out = new HashSet<>();
        if (DrTags.get(raw, DrTags.IMPRINTS, DrTags.Order.ORB_ITEM) instanceof CompoundTag c) {
            for (String k : c.keySet()) out.add(k.indexOf(':') >= 0 ? k.substring(k.indexOf(':') + 1) : k);
        }
        return out;
    }
}
