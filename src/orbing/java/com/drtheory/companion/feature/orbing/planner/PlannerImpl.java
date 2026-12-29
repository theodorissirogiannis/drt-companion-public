package com.drtheory.companion.feature.orbing.planner;

import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.feature.orbing.OrbRun;
import com.drtheory.companion.feature.orbing.PlanItemReader;
import com.drtheory.companion.feature.orbing.planner.api.Planner;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;

/** The {@link Planner} api over the planner's static state. */
public final class PlannerImpl implements Planner {

    public static final PlannerImpl INSTANCE = new PlannerImpl();

    private PlannerImpl() {}

    @Override
    public boolean active() {
        return PlannerSession.active();
    }

    @Override
    public void setActive(boolean v) {
        PlannerSession.setActive(v);
    }

    @Override
    public boolean engaged() {
        return PlannerSession.engaged();
    }

    @Override
    public boolean armed() {
        return PlannerSession.armed();
    }

    @Override
    public boolean sampling() {
        return PlannerSession.sampling();
    }

    @Override
    public int used() {
        return PlannerSession.used();
    }

    @Override
    public List<String> wanted() {
        return PlannerSession.wanted();
    }

    @Override
    public OrbRun.Cursor cursor(InventoryMenu m) {
        return PlannerSession.cursor(m);
    }

    @Override
    public void prepareAndStart(InventoryMenu m, int slot) {
        PlanItemReader.Gear g = PlannerSession.gearCached(m.getSlot(slot).getItem());
        PlannerSession.sync(g);
        if (g != null) PlannerSession.ensure(PlannerSession.keyOf(g, PlanItemReader.held(m, g.tier())));
        PlannerSession.start(m, slot);
    }

    @Override
    public void start(InventoryMenu m, int slot) {
        PlannerSession.start(m, slot);
    }

    @Override
    public void startSample(InventoryMenu m, int slot, int count) {
        PlannerSession.startSample(m, slot, count);
    }

    @Override
    public void cancelWait() {
        PlannerSession.cancelWait();
    }

    @Override
    public void tick(Minecraft mc, InventoryMenu m, long now) {
        PlannerSession.tick(mc, m, now);
    }

    @Override
    public void tickArmed(Minecraft mc, InventoryMenu m, long now) {
        PlannerSession.tickArmed(mc, m, now);
    }

    @Override
    public void onStopped(String why) {
        PlannerSession.onStopped(why);
    }

    @Override
    public void onClosed(boolean wasRunning) {
        PlannerSession.onClosed(wasRunning);
    }

    @Override
    public void reset() {
        PlannerSession.reset();
    }

    @Override
    public void resetSetup() {
        PlannerSession.resetSetup();
    }

    @Override
    public String enchanterWait() {
        return PlannerSession.enchanterWait();
    }

    @Override
    public String planImprintLine(PlanItemReader.Gear g) {
        return PlannerSession.planImprintLine(g);
    }

    @Override
    public void setImprintPrice(int tier, String rarity, int gems) {
        PlannerState.setImprintPrice(tier, rarity, gems);
    }

    @Override
    public UiNode panel(InventoryMenu m) {
        return PlannerPanel.panel(PlannerPanel.view(m));
    }

    @Override
    public boolean press(String key, InventoryMenu m) {
        return PlannerPanel.press(key, m);
    }
}
