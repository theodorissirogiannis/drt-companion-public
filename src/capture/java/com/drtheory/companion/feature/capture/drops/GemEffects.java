package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.RunCounters.Bought;
import com.drtheory.companion.core.domain.RunCounters.Gems;
import com.drtheory.companion.core.domain.RunCounters.GuildMaterials;
import com.drtheory.companion.core.domain.RunCounters.TerritoryBonusBy;
import com.drtheory.companion.core.domain.event.GemEvent;
import com.drtheory.companion.core.domain.event.GemEvent.GemFindProc;
import com.drtheory.companion.core.domain.event.GemEvent.GemNoteCreated;
import com.drtheory.companion.core.domain.event.GemEvent.GemNotesCombined;
import com.drtheory.companion.core.domain.event.GemEvent.GemTax;
import com.drtheory.companion.core.domain.event.GemEvent.GemsReceived;
import com.drtheory.companion.core.domain.event.GemEvent.GemsSpent;
import com.drtheory.companion.core.domain.event.GemEvent.GuildMaterial;
import com.drtheory.companion.core.domain.event.GemEvent.Purchase;
import com.drtheory.companion.core.domain.event.GemEvent.TerritoryBonus;
import com.drtheory.companion.feature.capture.ChatRow;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.StatsFacts;
import net.minecraft.client.Minecraft;

/** Applies the gem events: run counters and events.jsonl rows. */
final class GemEffects {

    private GemEffects() {}

    static void apply(GemEvent event) {
        switch (event) {
            case GemsReceived e -> {
                Minecraft mc = Minecraft.getInstance();
                String dim = mc == null || mc.level == null
                        ? ""
                        : mc.level.dimension().identifier().toString();
                StatsFacts.publish(new com.drtheory.companion.core.domain.stats.LootFacts.GemsReceived(
                        System.currentTimeMillis(), e.amount(), dim));
                RunTracker.count(Gems.CAT, Gems.RECEIVED, e.amount());
                ChatRow.of("gems_received")
                        .put("amount", e.amount())
                        .put("text", e.text())
                        .write();
            }
            case GemsSpent e -> {
                RunTracker.count(Gems.CAT, Gems.SPENT, e.amount());
                ChatRow.of("gems_spent").put("amount", e.amount()).write();
            }
            case GemTax e -> tax(e);
            case TerritoryBonus e -> {
                RunTracker.count(Gems.CAT, Gems.TERRITORY_BONUS, e.amount());
                RunTracker.count(TerritoryBonusBy.CAT, e.territory(), e.amount());
                ChatRow.of("territory_bonus")
                        .put("amount", e.amount())
                        .put("territory", e.territory())
                        .write();
            }
            case GemFindProc e -> {
                StatsFacts.proc(System.currentTimeMillis(), ProcKind.GEM_FIND, 1, "");
                RunTracker.count(Gems.CAT, Gems.GEM_FIND_PROCS, 1);
                ChatRow.of("gem_find_proc").write();
            }
            case GemNoteCreated e ->
                ChatRow.of("gem_note_created").put("amount", e.amount()).write(); // bank, not a drop
            case GemNotesCombined e ->
                ChatRow.of("gem_notes_combined")
                        .put("parts", e.parts())
                        .put("value", e.value())
                        .write();
            case GuildMaterial e -> {
                RunTracker.count(GuildMaterials.CAT, e.material(), e.amount());
                ChatRow.of("guild_material")
                        .put("amount", e.amount())
                        .put("material", e.material())
                        .write();
            }
            case Purchase e -> {
                RunTracker.count(Bought.CAT, e.item(), e.amount());
                ChatRow.of("bought")
                        .put("item", e.item())
                        .put("amount", e.amount())
                        .write();
            }
        }
    }

    private static void tax(GemTax e) {
        RunTracker.count(Gems.CAT, Gems.TAXED_TO_GUILD, e.amount());
        ChatRow row = ChatRow.of("gem_tax").put("amount", e.amount());
        if (e.guild() != null) row.put("to", e.guild());
        else row.put("text", e.text());
        row.write();
    }
}
