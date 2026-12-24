package com.drtheory.companion.app;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.drtheory.companion.app.menu.BugReports;
import com.drtheory.companion.app.menu.GuiBugReport;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.Minecraft;

/**
 * The local {@code /drt diag} client command: {@code report} opens the bug-report preview, {@code copy} copies the summary. It is
 * registered through {@link ClientCommandRegistrationCallback} only: a client command is handled on this machine and never
 * reaches the server. The mod registers no server command and sends no command packet ({@code NoServerCommandTest}).
 */
final class DiagCommand {

    private DiagCommand() {}

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                dispatcher.register(literal("drt")
                        .then(literal("diag")
                                .then(literal("report").executes(c -> {
                                    Minecraft mc = Minecraft.getInstance();
                                    // the chat screen closes after the command: open the preview once it is closed
                                    mc.schedule(() -> mc.gui.setScreen(new GuiBugReport(null)));
                                    return 1;
                                }))
                                .then(literal("copy").executes(c -> {
                                    BugReports.copySummary();
                                    return 1;
                                })))));
    }
}
