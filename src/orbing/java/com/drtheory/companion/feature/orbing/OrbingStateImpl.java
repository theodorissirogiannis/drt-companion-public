package com.drtheory.companion.feature.orbing;

import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;

/** {@link OrbingState} over the one {@link OrbRunner}. */
public final class OrbingStateImpl implements OrbingState {
    public static final OrbingState INSTANCE = new OrbingStateImpl();

    @Override
    public void beginReturn() {
        OrbRunner.beginReturn();
    }

    @Override
    public void beginRun(int limit) {
        OrbRunner.beginRun(limit);
    }

    @Override
    public void clearRunLines() {
        OrbRunner.clearRunLines();
    }

    @Override
    public boolean clickSlot(Minecraft mc, InventoryMenu m, int slot, String why) {
        return OrbRunner.clickSlot(mc, m, slot, why);
    }

    @Override
    public void delay(long until) {
        OrbRunner.delay(until);
    }

    @Override
    public String endFlight(long now) {
        return OrbRunner.endFlight(now);
    }

    @Override
    public int findMarked(InventoryMenu m) {
        return OrbRunner.findMarked(m);
    }

    @Override
    public void finishRun(String why) {
        OrbRunner.finishRun(why);
    }

    @Override
    public void flight() {
        OrbRunner.flight();
    }

    @Override
    public boolean inFlight() {
        return OrbRunner.inFlight();
    }

    @Override
    public void itemDone() {
        OrbRunner.itemDone();
    }

    @Override
    public String stopReason() {
        return OrbRunner.stopReason();
    }

    @Override
    public ArrayDeque<String> log() {
        return OrbRunner.log();
    }

    @Override
    public void logLine(String line) {
        OrbRunner.logLine(line);
    }

    @Override
    public String markedName() {
        return OrbRunner.markedName();
    }

    @Override
    public String markedSnbt() {
        return OrbRunner.markedSnbt();
    }

    @Override
    public long nextAt() {
        return OrbRunner.nextAt();
    }

    @Override
    public boolean returning() {
        return OrbRunner.returning();
    }

    @Override
    public List<String> runLines() {
        return OrbRunner.runLines();
    }

    @Override
    public void setOrigin(int slot) {
        OrbRunner.setOrigin(slot);
    }

    @Override
    public void setStopReason(String why) {
        OrbRunner.setStopReason(why);
    }

    @Override
    public int shownLimit() {
        return OrbRunner.shownLimit();
    }

    @Override
    public void stopRun(String why) {
        OrbRunner.stopRun(why);
    }

    private OrbingStateImpl() {}
}
