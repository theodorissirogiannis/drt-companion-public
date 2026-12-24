package com.drtheory.companion.platform.input;

import com.drtheory.companion.platform.TabList;
import com.drtheory.companion.platform.text.Legacy;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The tab list's header and footer text (the server's shard, balance and event lines) as legacy {@code §}-coded text,
 * empty when the server set none. Read per tick by {@link HudPoller}, not pushed by a packet. Two readings are equal when
 * their strings are; {@code headerText} (the header's component, null when the server set none) rides along for the
 * readers that need the styled text.
 *
 * @param header the header
 * @param footer the footer
 * @param headerText the header component, or null
 */
public record TabHeader(String header, String footer, Component headerText) {

    public TabHeader(String header, String footer) {
        this(header, footer, null);
    }

    public static TabHeader take(Minecraft mc) {
        Component header = TabList.header(mc), footer = TabList.footer(mc);
        return new TabHeader(header == null ? "" : Legacy.of(header), footer == null ? "" : Legacy.of(footer), header);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TabHeader t && header.equals(t.header) && footer.equals(t.footer);
    }

    @Override
    public int hashCode() {
        return Objects.hash(header, footer);
    }
}
