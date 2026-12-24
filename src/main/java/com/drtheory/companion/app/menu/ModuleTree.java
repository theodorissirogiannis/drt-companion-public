package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.app.host.ModuleInfo;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.app.host.SettingsRegistry;
import com.drtheory.companion.core.config.ModuleSwitches;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The modules as the Settings screen shows them: a tree of switches built from what the modules registered (their
 * descriptors and the switches they declared), not from a list in the core. Top-level modules come in {@code order}
 * (then registration order), each followed by its children in the same order. A module whose parent is off does not
 * run ({@code ModuleHost} enforces the same rule from the descriptors; a test keeps the two equal); this class answers
 * from the stored switches alone, so the screen needs no running host.
 *
 * <p>A child whose parent is not in the tree (a third party's module naming a parent the jar lacks) is listed at top level.
 */
final class ModuleTree {

    private ModuleTree() {}

    /** The switch of the Chats sections, which the core's Chats tab follows (declared by the HUD module). */
    static final String CHATS = "drtcompanion:hud/chat_feed";

    /**
     * One module row.
     *
     * @param name the lang key suffix ({@code drtcompanion.settings.modules.m.<name>.name} and {@code .desc})
     * @param id the switch id in the {@code modules} config map
     * @param parent the switch id of the parent, or null
     * @param def whether the module is on until switched off
     * @param order the sort key among siblings
     */
    record Node(String name, String id, @Nullable String parent, boolean def, int order) {}

    /** Every module and declared switch, a parent before its children. */
    static List<Node> nodes() {
        List<Node> flat = new ArrayList<>();
        for (ModuleInfo i : ModuleStates.infos()) {
            if (i.id() == null || ModuleHost.CORE.equals(i.id()) || required(i.id())) continue;
            flat.add(of(i.id(), ModuleStates.descriptor(i.id())));
        }
        for (SettingsRegistry.Switchable s : ModuleStates.switchables())
            flat.add(new Node(s.slug(), s.id().toString(), null, s.defaultEnabled(), s.order()));
        List<Node> out = new ArrayList<>();
        Comparator<Node> byOrder = Comparator.comparingInt(Node::order); // stable: ties keep registration order
        List<Node> roots = new ArrayList<>();
        for (Node n : flat)
            if (n.parent() == null || flat.stream().noneMatch(p -> p.id().equals(n.parent()))) roots.add(n);
        roots.sort(byOrder);
        for (Node r : roots) add(out, r, flat, byOrder);
        return out;
    }

    private static void add(List<Node> out, Node n, List<Node> flat, Comparator<Node> byOrder) {
        out.add(n);
        List<Node> kids = new ArrayList<>();
        for (Node k : flat) if (n.id().equals(k.parent())) kids.add(k);
        kids.sort(byOrder);
        for (Node k : kids) add(out, k, flat, byOrder);
    }

    private static Node of(Id id, @Nullable ModuleDescriptor d) {
        return new Node(
                id.module(),
                id.toString(),
                d == null || d.parent() == null ? null : d.parent().toString(),
                d == null || d.defaultEnabled(),
                d == null ? ModuleDescriptor.DEFAULT_ORDER : d.order());
    }

    /** The node of the switch {@code id}, or null (unknown to the host). */
    static @Nullable Node node(String id) {
        Id parsed = Id.parse(id);
        for (SettingsRegistry.Switchable s : ModuleStates.switchables())
            if (s.id().equals(parsed)) return new Node(s.slug(), id, null, s.defaultEnabled(), s.order());
        for (ModuleInfo i : ModuleStates.infos())
            if (parsed.equals(i.id()) && !ModuleHost.CORE.equals(i.id()))
                return of(parsed, ModuleStates.descriptor(parsed));
        return null;
    }

    /** Whether {@code id} is a module that cannot be switched off (it has no switch row). */
    static boolean required(Id id) {
        ModuleDescriptor d = ModuleStates.descriptor(id);
        return d != null && d.required();
    }

    /** Whether the switch {@code id} itself is on; a module the host does not know (not installed) is off. */
    static boolean switchOn(String id) {
        if (ModuleHost.CORE.toString().equals(id)) return true;
        if (required(Id.parse(id))) return true;
        Node n = node(id);
        return n != null && ModuleSwitches.enabled(id, n.def());
    }

    /** Whether the parent of {@code id} (and its parents) is on; true for a top-level module. A parent that is not installed is off. */
    static boolean parentOn(String id) {
        Node n = node(id);
        return n == null || n.parent() == null || on(n.parent());
    }

    /** Whether the module is on and so is every parent above it: what decides whether it runs. */
    static boolean on(String id) {
        return switchOn(id) && parentOn(id);
    }
}
