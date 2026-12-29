package com.drtheory.companion.feature.capture.trinket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Correlates a server-confirmed batch with its input removals and new inventory items. */
public final class MerchantExchange {
    private static final long INPUT_WINDOW = 30_000, RESULT_WINDOW = 2_500;
    private static final int LIMIT = 64;
    private static final Pattern CONFIRM = Pattern.compile("^Exchanged trinkets for (\\d+) new trinkets?\\.$");

    private record Timed(long at, TrinketTransactions.Item item) {}

    private final List<Timed> inputs = new ArrayList<>(), outputs = new ArrayList<>();
    private final BiConsumer<Long, String> result;
    private long confirmedAt = -1;
    private int expected;

    public MerchantExchange(BiConsumer<Long, String> result) {
        this.result = result;
    }

    public void reset() {
        inputs.clear();
        outputs.clear();
        confirmedAt = -1;
        expected = 0;
    }

    public void windowClosed() {
        if (confirmedAt < 0) reset();
    }

    public void removed(long time, TrinketTransactions.Item item) {
        prune(time);
        if (item == null || item.id() == null || item.type() == null || confirmedAt >= 0 || inputs.size() >= LIMIT)
            return;
        if (inputs.stream().noneMatch(i -> i.item().id().equals(item.id()))) inputs.add(new Timed(time, item));
    }

    public void gain(long time, TrinketTransactions.Item item) {
        if (item == null || item.id() == null || item.type() == null) return;
        if (inputs.removeIf(i -> i.item().id().equals(item.id()))) return;
        if (inputs.isEmpty()
                || (confirmedAt >= 0 && (time < confirmedAt - 1000 || time - confirmedAt > RESULT_WINDOW))
                || outputs.size() >= LIMIT) return;
        if (outputs.stream().noneMatch(i -> i.item().id().equals(item.id()))) outputs.add(new Timed(time, item));
    }

    public void chat(long time, String line) {
        if (line == null) return;
        Matcher m = CONFIRM.matcher(line.trim());
        if (!m.matches() || confirmedAt >= 0) return;
        prune(time);
        try {
            int n = Integer.parseInt(m.group(1));
            if (n < 1 || n > LIMIT / 3) return;
            outputs.removeIf(i -> i.at() < time - 1000 || i.at() > time);
            confirmedAt = time;
            expected = n;
        } catch (NumberFormatException ignored) {
        }
    }

    public void tick(long time) {
        if (confirmedAt < 0) {
            prune(time);
            return;
        }
        if (time < confirmedAt) {
            reset();
            return;
        }
        if (time - confirmedAt < RESULT_WINDOW) return;
        Map<String, Integer> in = new HashMap<>(), out = new HashMap<>();
        Set<String> ids = new HashSet<>();
        for (Timed i : inputs) in.merge(i.item().type(), 1, Integer::sum);
        boolean valid = outputs.size() == expected;
        for (Timed i : outputs) {
            var item = i.item();
            valid &= item.rarity() != null && ids.add(item.id());
            out.merge(item.type(), 1, Integer::sum);
        }
        for (var entry : out.entrySet()) valid &= in.getOrDefault(entry.getKey(), 0) == 3 * entry.getValue();
        valid &= in.values().stream().mapToInt(Integer::intValue).sum() == 3 * expected;
        if (valid) for (Timed i : outputs) result.accept(confirmedAt, i.item().rarity());
        reset();
    }

    private void prune(long now) {
        inputs.removeIf(i -> now < i.at() || now - i.at() > INPUT_WINDOW);
    }
}
