package com.drtheory.companion.platform.input;

import com.drtheory.companion.platform.TabList;
import com.drtheory.companion.platform.text.Legacy;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The tab list's header and footer text (the server's shard, balance and event lines) as legacy {@code §}-coded text,
 * empty when the server set none. Read per poll, not pushed by a packet.
 *
 * @param header the header
 * @param footer the footer
 */
public record TabHeader(String header, String footer) {

    public static TabHeader take(Minecraft mc) {
        Component header = TabList.header(mc), footer = TabList.footer(mc);
        return new TabHeader(header == null ? "" : Legacy.of(header), footer == null ? "" : Legacy.of(footer));
    }
}
