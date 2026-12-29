package com.drtheory.companion.feature.capture.trinket;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bounded correlation of confirmed purchases and completed exchanges. Client-thread only. */
public final class TrinketTransactions {
    private static final long BEFORE = 1000, AFTER = 2500, EXCHANGE = 5000;
    private static final int LIMIT = 64;
    private static final Pattern TYPE =
            Pattern.compile("\\b(Ring|Amulet|Glove|Lure|Relic)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PURCHASE = Pattern.compile(
            "^<(\\w+)> (\\S+) bought (\\d+)x (.+) for [\\d,]+ of (?:their|the guild's) headhunter coins\\.$");

    public record Item(String id, String type, String rarity) {}

    private record Gain(long time, Item item, int count) {}

    private record Purchase(long time, String type, int count) {}

    private final List<Gain> gains = new ArrayList<>();
    private final List<Purchase> purchases = new ArrayList<>();
    private final BiConsumer<String, String> result;
    private List<Item> inputs;
    private long exchangeAt;
    private boolean consumed;
    private long consumedAt;
    private final List<Item> exchangeGains = new ArrayList<>();

    public TrinketTransactions(BiConsumer<String, String> result) {
        this.result = result;
    }

    public static String type(String name) {
        if (name == null) return null;
        Matcher m = TYPE.matcher(name);
        return m.find() ? m.group(1).toLowerCase(java.util.Locale.ROOT) : null;
    }

    public void reset() {
        gains.clear();
        purchases.clear();
        cancel();
    }

    private void cancel() {
        inputs = null;
        consumed = false;
        consumedAt = 0;
        exchangeGains.clear();
    }

    public void purchase(long now, String line, String me) {
        if (line == null || me == null) return;
        Matcher m = PURCHASE.matcher(line.trim());
        if (!m.matches() || !me.equalsIgnoreCase(m.group(2))) return;
        String type = type(m.group(4));
        if (type == null) return;
        try {
            int n = Integer.parseInt(m.group(3));
            if (n > 0 && n <= LIMIT && purchases.size() < LIMIT) purchases.add(new Purchase(now, type, n));
        } catch (NumberFormatException ignored) {
        }
    }

    public void click(long now, List<Item> items) {
        if (inputs != null) return;
        if (items.size() != 3 || items.stream().anyMatch(i -> i == null || i.id() == null || i.type() == null)) return;
        String type = items.get(0).type();
        if (items.stream().anyMatch(i -> !type.equals(i.type()))) return;
        if (items.stream().map(Item::id).distinct().count() != 3) return;
        inputs = List.copyOf(items);
        exchangeAt = now;
    }

    public void slots(long now, boolean window, List<Item> slots) {
        if (inputs == null) return;
        if (!window) {
            if (consumed) finishExchange();
            cancel();
            return;
        }
        if (now < exchangeAt || now - exchangeAt > EXCHANGE) {
            cancel();
            return;
        }
        if (!consumed && slots.size() == 3 && slots.stream().allMatch(i -> i == null)) {
            consumed = true;
            consumedAt = now;
        }
    }

    public void gain(long now, Item item, int count, boolean headhunter, boolean merchant) {
        if (item == null || item.id() == null || item.type() == null || count <= 0) return;
        if (headhunter && gains.size() < LIMIT) gains.add(new Gain(now, item, count));
        if (merchant && inputs != null && inputs.stream().anyMatch(i -> i.id().equals(item.id()))) {
            cancel();
            return;
        }
        if (merchant
                && inputs != null
                && now >= exchangeAt
                && now - exchangeAt <= EXCHANGE
                && count == 1
                && item.type().equals(inputs.get(0).type())
                && inputs.stream().noneMatch(i -> i.id().equals(item.id()))) {
            if (exchangeGains.size() < LIMIT) exchangeGains.add(item);
        }
    }

    private void finishExchange() {
        if (!consumed || exchangeGains.size() != 1) return;
        Item resultItem = exchangeGains.get(0);
        if (resultItem.rarity() != null) result.accept("merchant", resultItem.rarity());
        cancel();
    }

    public void tick(long now) {
        for (Purchase p : List.copyOf(purchases)) {
            if (now < p.time() + AFTER) continue;
            List<Gain> match = gains.stream()
                    .filter(g -> g.time() >= p.time() - BEFORE
                            && g.time() <= p.time() + AFTER
                            && p.type().equals(g.item().type()))
                    .toList();
            int count = match.stream().mapToInt(Gain::count).sum();
            Set<String> ids = new HashSet<>();
            if (count == p.count()
                    && match.stream()
                            .allMatch(g -> g.item().rarity() != null
                                    && ids.add(g.item().id()))) {
                for (Gain g : match)
                    for (int i = 0; i < g.count(); i++)
                        result.accept("headhunter", g.item().rarity());
                gains.removeAll(match);
            }
            purchases.remove(p);
        }
        gains.removeIf(g -> now - g.time() > BEFORE + AFTER + 1000 || now < g.time());
        if (inputs != null && consumed && now - consumedAt >= 1000) finishExchange();
        if (inputs != null && (now < exchangeAt || now - exchangeAt > EXCHANGE)) cancel();
    }
}
