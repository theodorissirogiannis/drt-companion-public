# Altars

Covers: `src/altars/` · Checked against: 3.2.4

Altars is enabled by default and requires Capture.

- **Odds** explains the success chance for matching items and tablet stacks.
- **Statistics** shows the current character's completed rituals for the current wipe. The guaranteed sections group 100% rituals by tier and offering kind, summing items and counting each ritual once. The variable-chance sections list attempts and wins by tier for normal items
  and tablets, with each ritual chance displayed. Expected wins is the sum of the individual success chances. Luck is the chance of at least as many
  wins when ahead, or at most as many when behind. For example, winning both a 33% and a 66% ritual has a 21.78%
  chance. When wins equal expected wins, luck is the probability of exactly that result. Guaranteed rituals are labeled. Unknown chances are listed separately.
- **Runs** shows the date, tier, outcome, and individual offerings and rewards, including cancellations and
  Unbound Fate. Offerings appear horizontally. Hover over each item to inspect it. Older rows expose the item details that were recorded at the
  time. Newly captured stacks show the game's full item tooltip.

The success chance uses the number of matching offerings. A full tablet stack from the [tablet catalog](../dungeon-realms.md#46-tablets-outpost-and-stronghold-rewards)
or four matching normal pieces gives 100%. Partial sets give their proportional chance. Different tablet recipes or
normal pieces with mismatched tier or rarity leave the chance unknown.

Capture provides the saved run and outside-run history. Events without disk saving are visible for the current
session. Characters and test shards have separate histories.
