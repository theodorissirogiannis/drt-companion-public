package com.drtheory.companion.feature.capture.trinket;

import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.capture.StatsFacts;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Session;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Observes the two trinket transactions without logging their item identities. */
public final class TrinketCapture {
    private static final String MERCHANT = "Merchant - Exchange Trinkets";
    private static final String HEADHUNTER = "Headhunter HQ Merchant";
    private static final TrinketTransactions TRACKER = new TrinketTransactions((kind, rarity) -> {
        long now = System.currentTimeMillis();
        StatsFacts.publish(new LootFacts.TrinketResult(now, kind, rarity));
        Session.eventsWriter()
                .write(Session.baseRow("trinket_result")
                        .put("kind", kind)
                        .put("rarity", rarity)
                        .toString());
    });

    private static final MerchantExchange MERCHANT_TRACKER = new MerchantExchange((time, rarity) -> {
        StatsFacts.publish(new LootFacts.TrinketResult(time, "merchant", rarity));
        Session.eventsWriter()
                .write(Session.baseRow("trinket_result")
                        .put("kind", "merchant")
                        .put("rarity", rarity)
                        .toString());
    });

    private TrinketCapture() {}

    public static void reset() {
        TRACKER.reset();
        MERCHANT_TRACKER.reset();
    }

    private static String title(Minecraft mc) {
        return mc.gui.screen() instanceof AbstractContainerScreen<?> s
                ? Strip.strip(s.getTitle().getString()).trim()
                : "";
    }

    public static void chat(String line) {
        Minecraft mc = Minecraft.getInstance();
        if (title(mc).endsWith(MERCHANT)) MERCHANT_TRACKER.chat(System.currentTimeMillis(), line);
        if (mc.player != null)
            TRACKER.purchase(
                    System.currentTimeMillis(), line, mc.player.getName().getString());
    }

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (!title(mc).endsWith(MERCHANT)) MERCHANT_TRACKER.windowClosed();
        MERCHANT_TRACKER.tick(now);
        TRACKER.tick(now);
    }

    public static void gain(Minecraft mc, ItemRecord record, int count) {
        String title = title(mc);
        if (!HEADHUNTER.equals(title) && !title.endsWith(MERCHANT)) return;
        TrinketTransactions.Item item = item(record);
        TRACKER.gain(System.currentTimeMillis(), item, count, HEADHUNTER.equals(title), false);
        if (title.endsWith(MERCHANT) && count == 1 && record.dupe != null)
            MERCHANT_TRACKER.gain(System.currentTimeMillis(), item);
    }

    public static void removed(Minecraft mc, ItemRecord record) {
        if (title(mc).endsWith(MERCHANT) && record.dupe != null)
            MERCHANT_TRACKER.removed(System.currentTimeMillis(), item(record));
    }

    private static TrinketTransactions.Item item(ItemRecord r) {
        if (!"TRINKET".equals(r.drType)) return null;
        String type = TrinketTransactions.type(r.cleanName());
        String rarity = RiftTitan.rewardRarity(
                r.drType,
                r.cleanName(),
                r.effectiveRarity(),
                r.lore.stream().map(Strip::strip).toList());
        return new TrinketTransactions.Item(r.key(), type, rarity);
    }
}
