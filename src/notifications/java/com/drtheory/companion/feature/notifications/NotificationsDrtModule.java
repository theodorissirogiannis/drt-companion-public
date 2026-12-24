package com.drtheory.companion.feature.notifications;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.fact.NoticePosted;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.session.Session;
import java.util.List;

/**
 * The notifications module: the toasts. It listens for notices (the core's {@link NoticePosted} fact and the run module's
 * {@code drtcompanion:capture/notice} fact, by id: no import of run), keeps the queue and draws it as a contribution of the
 * host's toast surface. Its switch is the module's own (the Modules page); the 3.2.0 {@code NotificationsStep} carries the
 * old {@code ui.hudToasts: false} over to it. The module has no settings. The toasts are stacked against the stats panel (the host picks the side); their scale is their own Move HUD scale.
 */
public final class NotificationsDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:notifications}. */
    public static final Id ID = Id.of("notifications");

    /** The run module's notice fact: values {@code text} and {@code tone} ({@link NoticePosted.Tone}). */
    static final Id RUN_NOTICE = Id.of("capture", "notice");

    /** The toasts' contribution id. */
    static final Id TOASTS = Id.of("notifications", "toasts");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.notifications",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.ALWAYS)
                .withOrder(35);
    }

    @Override
    public void register(ModuleContext ctx) {
        ctx.facts().subscribe(NoticePosted.class, "notifications-notice", f -> ToastStack.add(f.text(), f.tone()));
        ctx.facts().subscribe(RUN_NOTICE, "notifications-run-notice", ToastStack::add);
        ctx.lifecycle().onReset("notifications", ToastStack::reset);
        ctx.ui().contribute(contribution());
    }

    /**
     * A canvas of the toasts' real size on the toast surface, a Move HUD element; its anchor is read at every placement:
     * stacked against the stats panel while the run module is on, else the top right.
     */
    static UiContribution contribution() {
        return UiContribution.of(
                        TOASTS,
                        UiSurface.TOAST,
                        UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                        10,
                        NotificationsDrtModule::model)
                .withAnchor(ToastStack::anchor)
                .overContainers();
    }

    private static UiNode model() {
        if (!Session.hudEnabled() || !ToastStack.showing()) return null;
        int w = ToastStack.width();
        int h = ToastStack.height(w);
        if (h <= 0) return null;
        return new UiNode.Canvas("toasts", w, h, (p, cw, ch, pt) -> ToastStack.render(p, w));
    }
}
