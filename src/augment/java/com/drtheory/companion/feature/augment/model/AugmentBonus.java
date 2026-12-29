package com.drtheory.companion.feature.augment.model;

import com.drtheory.companion.core.domain.StatNames;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Estimates the minimum rarity whose rounded bonus equals Legendary on an existing bonus line. */
public final class AugmentBonus {
    private static final Pattern ROLL =
            Pattern.compile("^\\*?\\s*([^:]+):\\s*\\+?(\\d+(?:\\.\\d+)?)(?:%|/s)?(?:\\s|$)");

    private AugmentBonus() {}

    public static Map<String, Integer> minimumRarities(List<String> statKeys, List<String> lore) {
        Map<String, BigDecimal> rolls = new LinkedHashMap<>();
        for (String line : lore) {
            var match = ROLL.matcher(line.strip());
            if (!match.find()) continue;
            // Do not infer the base roll of a range or a base-stat line that appears twice.
            String rest = line.strip().substring(match.end()).stripLeading();
            if (rest.startsWith("-") || rest.startsWith("–")) continue;
            String name = match.group(1).strip();
            rolls.merge(name, new BigDecimal(match.group(2)), (left, right) -> BigDecimal.ZERO);
        }
        Map<String, Integer> result = new LinkedHashMap<>();
        for (String key : statKeys) {
            BigDecimal roll = rolls.get(StatNames.label(key));
            if (roll != null && roll.signum() > 0) result.put(key, minimumRarity(roll));
        }
        return Map.copyOf(result);
    }

    static int minimumRarity(BigDecimal roll) {
        BigDecimal best = roundedBonus(roll, 5);
        for (int rarity = 1; rarity < 5; rarity++)
            if (roundedBonus(roll, rarity).compareTo(best) == 0) return rarity;
        return 5;
    }

    private static BigDecimal roundedBonus(BigDecimal roll, int rarity) {
        return roll.multiply(BigDecimal.valueOf(rarity, 1))
                .setScale(0, RoundingMode.HALF_UP)
                .max(BigDecimal.ONE);
    }
}
