package com.drtheory.companion.feature.hud;

import com.drtheory.companion.platform.GameHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The vanilla chat as a movable, scalable HUD element ({@code chat} in {@link HudPos}); the chat mixin reaches it through {@link GameHooks}. */
public final class ChatFrame implements GameHooks.ChatFrame {

    public static final ChatFrame INSTANCE = new ChatFrame();

    @Override
    public void push(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        HudPos.bounds("chat", x, y, w, h);
        HudPos.push(g, "chat");
    }

    @Override
    public int mouseX(int mouseX) {
        HudPos.El e = HudPos.get("chat");
        return e == null ? mouseX : (int) Math.round(e.unX(mouseX));
    }

    @Override
    public int mouseY(int mouseY) {
        HudPos.El e = HudPos.get("chat");
        return e == null ? mouseY : (int) Math.round(e.unY(mouseY));
    }

    @Override
    public void pop(GuiGraphicsExtractor g) {
        HudPos.pop(g);
    }

    private ChatFrame() {}
}
