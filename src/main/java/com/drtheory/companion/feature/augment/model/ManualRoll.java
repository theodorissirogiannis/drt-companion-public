package com.drtheory.companion.feature.augment.model;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A roll the player made with DR's own Augment button (pure). The click arms it; DR answers with "-40G" and "Transaction successful." in
 * chat (about 150 ms later) and shows the smith's dialog again with the rolled item (about 130 ms after that); the roll is complete once
 * the dialog and the confirmation are both in, in either order, and is dropped when a refusal comes or {@link #WINDOW_MS} pass. The
 * mod's own clicks (Start, x1) never arm it: the screen keeps them out, the run logs those itself.
 */
public final class ManualRoll {

    /** How long after the click DR's answer may take. */
    public static final long WINDOW_MS = 4000L;

    private static final Pattern SPENT = Pattern.compile("^-([\\d,]+) ?G$");

    private boolean armed, confirmed, shown;
    private long armedAt, charged;

    /** DR's Augment button was clicked by the player. */
    public void clicked(long now) {
        armed = true;
        confirmed = false;
        shown = false;
        armedAt = now;
        charged = 0;
    }

    public boolean armed() {
        return armed;
    }

    /** The gems DR charged for the roll (0 when no "-NG" line came). */
    public long charged() {
        return charged;
    }

    /** A chat line (clean). Returns true when the roll is complete. */
    public boolean onChat(String clean, long now) {
        if (!live(now)) return false;
        String s = clean.trim();
        Matcher m = SPENT.matcher(s);
        if (m.matches()) {
            charged += Long.parseLong(m.group(1).replace(",", ""));
            return false;
        }
        if (s.equals("Transaction successful.")) {
            confirmed = true;
            return complete();
        }
        String l = s.toLowerCase(Locale.ROOT);
        if (l.contains("not enough")
                || l.contains("cannot afford")
                || l.contains("insufficient")
                || l.contains("don't have enough")
                || l.contains("do not have enough")
                || l.contains("only accepts")
                || l.contains("cancelled")) armed = false;
        return false;
    }

    /** The smith's dialog was shown again (with the rolled item). Returns true when the roll is complete. */
    public boolean onDialog(long now) {
        if (!live(now)) return false;
        shown = true;
        return complete();
    }

    private boolean live(long now) {
        if (armed && now - armedAt > WINDOW_MS) armed = false;
        return armed;
    }

    private boolean complete() {
        if (!(confirmed && shown)) return false;
        armed = false;
        return true;
    }

    /** Forgets a pending roll (the smith closed, a disconnect). */
    public void reset() {
        armed = false;
    }
}
