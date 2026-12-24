package com.drtheory.companion.api.v0;

import com.drtheory.companion.api.Status;
import com.drtheory.companion.core.id.Id;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One health condition a module (or the core) reports: a problem the player can see in Settings, Diagnostics, with the buttons
 * that fix it. The texts are lang keys (with arguments), so they follow the language. Raise it with
 * {@link ModuleContext.Health#raise}; it is open until it is cleared, and hidden while its owner does not run.
 *
 * @param id the issue's id, {@code <namespace>:<module>/<segment>...}; its module is the owner's
 * @param owner the module that reports it
 * @param severity how serious it is
 * @param titleKey lang key of the one-line title
 * @param titleArgs arguments of the title ({@code %s} placeholders)
 * @param detailKey lang key of a longer line under the title, or null
 * @param detailArgs arguments of the detail
 * @param fixes the buttons, none for a note
 */
@Status(Status.Level.EXPERIMENTAL)
public record Issue(
        Id id,
        Id owner,
        Severity severity,
        String titleKey,
        List<String> titleArgs,
        @Nullable String detailKey,
        List<String> detailArgs,
        List<Fix> fixes) {

    /** How serious an issue is: a note, something that works less well, or something that does not work. */
    public enum Severity {
        INFO,
        WARN,
        ERROR
    }

    /**
     * A button of an issue.
     *
     * @param labelKey lang key of the button text
     * @param labelArgs arguments of the label ({@code %s} placeholders)
     * @param action what it does, run on the game thread when it is clicked
     */
    public record Fix(String labelKey, List<String> labelArgs, Runnable action) {
        public Fix {
            labelArgs = List.copyOf(labelArgs);
        }

        public Fix(String labelKey, Runnable action) {
            this(labelKey, List.of(), action);
        }
    }

    public Issue {
        titleArgs = List.copyOf(titleArgs);
        detailArgs = List.copyOf(detailArgs);
        fixes = List.copyOf(fixes);
    }

    /** A note without arguments or fixes. */
    public static Issue of(Id id, Id owner, Severity severity, String titleKey, @Nullable String detailKey) {
        return new Issue(id, owner, severity, titleKey, List.of(), detailKey, List.of(), List.of());
    }

    /** The same issue with these fixes. */
    public Issue withFixes(Fix... more) {
        return new Issue(id, owner, severity, titleKey, titleArgs, detailKey, detailArgs, List.of(more));
    }

    /** The same issue with these arguments for the title and the detail. */
    public Issue withArgs(List<String> title, List<String> detail) {
        return new Issue(id, owner, severity, titleKey, title, detailKey, detail, fixes);
    }
}
