package com.drtheory.companion.ui;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.core.text.ByteSize;
import com.drtheory.companion.core.text.Stamp;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * The clean-up window every tab shares (Runs, Augments, Orbing, Shops, Combat): the size of what is stored, "Delete older than N days",
 * "Delete all" and the feature's own extra buttons. Each delete asks for a second click on the same button within 4 s; the files are
 * read and rewritten off the client thread. What is deleted is the {@link CleanUpTarget}'s business.
 */
public final class CleanUpScreen extends Screen {

    private static final long ARM_MS = 4000L;
    private static final int MAX_DAYS = 3650, W = 340;
    private static final ExecutorService WORK =
            Workers.register("drt-cleanup", "cleanup", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-cleanup");
                t.setDaemon(true);
                return t;
            }));

    private final Screen parent;
    private final CleanUpTarget target;
    private IntField days;
    private Button btnOlder, btnAll, btnDone;
    private final List<Button> extraButtons = new ArrayList<>();
    private String armed = "";
    private long armedAt;
    private volatile CleanUpTarget.Summary summary;
    private volatile String status = Lang.get("drtcompanion.cleanUp.reading");
    private volatile boolean busy = true;
    private int px, py, ph;

    public CleanUpScreen(Screen parent, CleanUpTarget target) {
        super(Component.literal(target.title()));
        this.parent = parent;
        this.target = target;
    }

    @Override
    protected void init() {
        ph = 112 + 22 * target.extras().size() + (target.keeps().isEmpty() ? 0 : 12);
        px = (width - W) / 2;
        py = (height - ph) / 2;
        extraButtons.clear();
        days = new IntField(font, MAX_DAYS, v -> {});
        days.box().setBordered(true);
        addRenderableWidget(days.box());
        days.place(px + 12 + font.width(Lang.get("drtcompanion.cleanUp.olderThan")) + 6, py + 52, 40, 14, true, true);
        days.show(30);
        btnOlder = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.cleanUp.deleteOlder")), b -> older())
                        .bounds(px + W - 12 - 110, py + 50, 110, 18)
                        .build());
        int y = py + 74;
        btnAll = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.cleanUp.deleteAll")), b -> all())
                        .bounds(px + 12, y, 110, 18)
                        .build());
        btnDone = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.cleanUp.doneButton")), b -> onClose())
                        .bounds(px + W - 12 - 110, y, 110, 18)
                        .build());
        for (CleanUpTarget.Extra x : target.extras()) {
            y += 22;
            int at = extraButtons.size();
            extraButtons.add(addRenderableWidget(Button.builder(Component.literal(x.label()), b -> extra(at))
                    .bounds(px + 12, y, W - 24, 18)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(x.tip())))
                    .build()));
        }
        refresh();
    }

    private void refresh() {
        busy = true;
        WORK.execute(() -> {
            CleanUpTarget.Summary s = null;
            try {
                s = target.summary();
            } catch (RuntimeException e) {
                Failures.skipped("CleanUpScreen.summary", e);
            }
            CleanUpTarget.Summary done = s;
            minecraft.execute(() -> {
                summary = done;
                busy = false;
            });
        });
    }

    private boolean confirm(String what) {
        long now = System.currentTimeMillis();
        if (what.equals(armed) && now - armedAt < ARM_MS) {
            armed = "";
            return true;
        }
        armed = what;
        armedAt = now;
        return false;
    }

    private boolean armedFor(String what) {
        return what.equals(armed) && System.currentTimeMillis() - armedAt < ARM_MS;
    }

    private int dayCount() {
        return Math.max(1, IntField.parse(days.value(), MAX_DAYS));
    }

    private void older() {
        if (busy || !confirm("older" + dayCount())) return;
        long cut = CleanUpTarget.cutoff(System.currentTimeMillis(), dayCount());
        int n = dayCount();
        run(() -> {
            int gone = target.deleteOlderThan(cut);
            return Lang.get("drtcompanion.cleanUp.deleted") + gone + " " + target.noun()
                    + Lang.get("drtcompanion.cleanUp.olderThan2") + n + Lang.get("drtcompanion.cleanUp.days");
        });
    }

    private void all() {
        if (busy || !confirm("all")) return;
        run(() -> Lang.get("drtcompanion.cleanUp.deleted") + target.deleteAll() + " " + target.noun());
    }

    private void extra(int i) {
        if (busy || !confirm("extra" + i)) return;
        CleanUpTarget.Extra x = target.extras().get(i);
        run(x.run());
    }

    private void run(java.util.function.Supplier<String> job) {
        busy = true;
        status = Lang.get("drtcompanion.cleanUp.working");
        WORK.execute(() -> {
            String msg;
            try {
                msg = job.get();
            } catch (RuntimeException e) {
                Failures.skipped("CleanUpScreen.run", e);
                msg = Lang.get("drtcompanion.cleanUp.cleanUpFailedSee");
            }
            String shown = msg;
            minecraft.execute(() -> {
                status = shown;
                refresh();
            });
        });
    }

    @Override
    public void tick() {
        super.tick();
        if (!armed.isEmpty() && System.currentTimeMillis() - armedAt >= ARM_MS) armed = "";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CoreTokens.SCRIM_50.argb());
        g.fill(px, py, px + W, py + ph, CoreTokens.POPUP.argb());
        g.fill(px, py, px + 2, py + ph, CoreTokens.ACCENT.argb());
        ModText.text(
                g,
                font,
                FitText.cut(font, "§l" + target.title(), W - 24),
                px + 12,
                py + 8,
                CoreTokens.VALUE.argb(),
                true);
        CleanUpTarget.Summary s = summary;
        String line = s == null
                ? (busy
                        ? Lang.get("drtcompanion.cleanUp.reading")
                        : Lang.get("drtcompanion.cleanUp.nothingCouldBeRead"))
                : ByteSize.human(s.bytes()) + Lang.get("drtcompanion.cleanUp.onDisk") + s.count() + " " + target.noun()
                        + (s.oldestMs() > 0
                                ? Lang.get("drtcompanion.cleanUp.oldest") + Stamp.dateTime(s.oldestMs())
                                : "");
        ModText.text(g, font, FitText.cut(font, line, W - 24), px + 12, py + 22, CoreTokens.TEXT.argb(), false);
        String keeps = target.keeps();
        if (!keeps.isEmpty())
            ModText.text(g, font, FitText.cut(font, keeps, W - 24), px + 12, py + 33, CoreTokens.MUTED.argb(), false);
        ModText.text(
                g, font, Lang.get("drtcompanion.cleanUp.olderThan"), px + 12, py + 55, CoreTokens.MUTED.argb(), false);
        ModText.text(
                g,
                font,
                "days",
                px + 12 + font.width(Lang.get("drtcompanion.cleanUp.olderThan")) + 6 + 44,
                py + 55,
                CoreTokens.MUTED.argb(),
                false);
        btnOlder.setMessage(Component.literal(
                armedFor("older" + dayCount())
                        ? Lang.get("drtcompanion.cleanUp.confirm")
                        : Lang.get("drtcompanion.cleanUp.deleteOlder")));
        btnAll.setMessage(Component.literal(
                armedFor("all")
                        ? Lang.get("drtcompanion.cleanUp.confirm")
                        : Lang.get("drtcompanion.cleanUp.deleteAll")));
        for (int i = 0; i < extraButtons.size(); i++)
            extraButtons
                    .get(i)
                    .setMessage(Component.literal(
                            armedFor("extra" + i)
                                    ? Lang.get("drtcompanion.cleanUp.confirm")
                                    : target.extras().get(i).label()));
        btnOlder.active = btnAll.active = !busy;
        for (Button b : extraButtons) b.active = !busy;
        if (!status.isEmpty() && !busy)
            ModText.text(
                    g, font, FitText.cut(font, status, W - 24), px + 12, py + ph - 14, CoreTokens.ON.argb(), false);
        else if (busy)
            ModText.text(
                    g,
                    font,
                    Lang.get("drtcompanion.cleanUp.working"),
                    px + 12,
                    py + ph - 14,
                    CoreTokens.ACCENT.argb(),
                    false);
        super.extractRenderState(g, mx, my, pt);
    }
}
