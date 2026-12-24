package com.drtheory.companion.api.v0;

import com.drtheory.companion.api.v0.fact.Fact;
import com.drtheory.companion.api.v0.fact.NamedFact;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;
import java.io.File;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * What a module may do while it registers. Everything recorded is owned by the module: if it throws or is not
 * satisfied, its contributions are removed. Experimental (API v0).
 */
public interface ModuleContext {

    /** The id of the module being registered. */
    Id module();

    /**
     * The module's data folder, {@code drt-companion/<module>/} (the first segment of its id); the module keeps every file it writes
     * there, created by its first write. Null until the game folder is known (before the host starts).
     */
    @Nullable
    File dataDir();

    /** Provides and looks up services. */
    Services services();

    /** Client-tick contributions. */
    Ticks ticks();

    /** Disconnect and game-exit hooks. */
    Lifecycle lifecycle();

    /** Screen hooks. */
    Screens screens();

    /** UI contributions, vanilla replacements and UI host offers. */
    Ui ui();

    /** Chat hooks. */
    Chat chat();

    /** Key mappings. */
    Keys keys();

    /** Input rows (the game's clicks, packets and lines the host dispatches). */
    Inputs inputs();

    /** Fact subscribers (what the host concluded from the game's lines and events). */
    Facts facts();

    /** Map pack sources. */
    MapPacks mapPacks();

    /** Entries of the Modules menu. */
    Menus menus();

    /** Settings pages. */
    SettingsPages settings();

    /** The module's own colour tokens. */
    Theme theme();

    /** The module's health conditions: problems the player sees in Settings, Diagnostics. */
    Health health();

    /** Settings pages: a module declares its rows, the host's Settings screen draws them. */
    interface SettingsPages {

        /**
         * Adds {@code page}; a page of a module that is not active is not shown, and a second page with the same id throws. The
         * module's stored settings are registered with {@link #register} so the host reads and writes them with the others.
         */
        void page(SettingsPage page);

        /**
         * Registers the stored settings of this module with the host's config, which reads them from the file, writes a
         * missing key back and keeps them with the others. Each is a {@code Setting} of the host; any other {@link SettingRef} throws.
         */
        void register(SettingRef... settings);

        /**
         * Declares a switch that is not a module, such as {@code drtcompanion:hud/chat_feed} ("Chats"): the Modules menu
         * lists it with the modules, a module may name it as its {@code parent}, and its state is stored like a module's
         * ({@code modules.<id>.enabled}). {@code slug} names its texts, {@code drtcompanion.settings.modules.m.<slug>.name} and
         * {@code .desc}; {@code order} is as {@link ModuleDescriptor#order()}. It goes with the module that declared it.
         */
        void switchable(Id id, String slug, int order, boolean defaultEnabled);
    }

    /** Colour tokens: a module declares the colours it draws with, instead of writing literals. */
    interface Health {

        /**
         * Reports {@code issue} (its owner and id's module must be this module's). A new issue is logged and, when it is a
         * warning or an error, shown once as a toast; raising an open id again replaces it silently.
         */
        void raise(Issue issue);

        /** Closes the issue {@code id} when it is open. */
        void clear(Id id);

        /**
         * Keeps the issue {@code id} open while {@code failing} is true: it is asked at most once a second on the game
         * thread, only while the module runs, and {@code issue} builds the issue when it opens.
         */
        void condition(Id id, BooleanSupplier failing, Supplier<Issue> issue);
    }

    interface Theme {

        /**
         * Declares the token {@code <namespace>:<module>/<name>} with {@code defaultArgb} as its value. {@code name}
         * is {@code [a-z0-9_]+}; a second token of the module with the same name throws.
         */
        ColourToken colour(String name, int defaultArgb);

        /**
         * As {@link #colour(String, int)}, in {@code role}: the active theme's colour for the role replaces
         * {@code defaultArgb}. A token declared without a role takes the role whose DRT Classic colour is nearest.
         */
        default ColourToken colour(String name, int defaultArgb, ThemeRole role) {
            return colour(name, defaultArgb);
        }
    }

    /** Entries of the Modules menu: the screens a module offers, shown under its card. */
    interface Menus {

        /** Adds {@code entry}; entries show in registration order, a second entry with the same id throws. */
        void entry(MenuEntry entry);

        /**
         * Adds {@code entry} (as {@link #entry}) and also a tab of the main menu's tab strip: {@code entry.nameKey()} is the
         * tab's label and {@code entry.opens()} the screen it switches to. {@code tabId} is the id the module's screens
         * pass to the strip as the active tab ({@code [a-z0-9_]+}, unique); tabs sit in ascending {@code order}, ties in
         * registration order. The tab shows while the module runs and {@code shown} says so.
         */
        void tab(MenuEntry entry, String tabId, int order, BooleanSupplier shown);

        /** As {@link #tab(MenuEntry, String, int, BooleanSupplier)}, always shown while the module runs. */
        default void tab(MenuEntry entry, String tabId, int order) {
            tab(entry, tabId, order, () -> true);
        }
    }

    /**
     * The client tick. The API names no Minecraft type (it depends on {@code core.id} only): a body is a {@link
     * Runnable}, and reads the game through the platform adapters it already uses. Each body runs under the failure
     * guard (an exception is logged and skipped, and the body is switched off after repeated failures).
     */
    interface Ticks {

        /** Position of an entry whose module names none: after every official entry, in registration order. */
        int DEFAULT_ORDER = 1000;

        /** Runs {@code body} every tick at {@link #DEFAULT_ORDER}. */
        default void every(String id, Runnable body) {
            every(id, DEFAULT_ORDER, TickGate.NONE, body);
        }

        /**
         * Runs {@code body} every tick that {@code gate} opens. Entries run in ascending {@code order}; equal orders
         * keep registration order. {@code id} is unique across all modules (a second registration throws), and is
         * the name in the failure log.
         */
        void every(String id, int order, TickGate gate, Runnable body);

        /**
         * As {@link #every(String, int, TickGate, Runnable)}, measured in the profiler timer {@code timer} (a name of
         * the map's perf timers); consecutive entries naming the same timer share one measurement. A host without that
         * timer ignores it.
         */
        default void every(String id, int order, TickGate gate, @Nullable String timer, Runnable body) {
            every(id, order, gate, body);
        }
    }

    /** Map pack sources ({@code drtcompanion:map/pack_source}). */
    interface MapPacks {

        /** Position of a source whose module names none: after the built-in ones. */
        int DEFAULT_ORDER = 1000;

        /** Contributes {@code source}; sources are tried in ascending {@code order}, ties in registration order. */
        void source(int order, MapPackSource source);
    }

    /**
     * The UI host contract (see {@code api.v0.ui}). A module never draws on its own: it contributes component trees and
     * canvases that the one bound UI host draws, in the shared design.
     */
    interface Ui {

        /** Contributes {@code contribution}; a second one with the same id, or an unknown surface, throws. */
        void contribute(com.drtheory.companion.api.v0.ui.UiContribution contribution);

        /**
         * Declares that this module replaces the vanilla part {@code part} ({@code VanillaPart} ids) while {@code active}
         * holds and the module runs. The core's vanilla hooks hide the part when any module replaces it.
         */
        void replaces(Id part, BooleanSupplier active);

        /** Asks for the model of {@code contribution} to be rebuilt at once instead of at the next tick. */
        void markDirty(Id contribution);

        /**
         * Opens the SCREEN contribution {@code contribution} (of any module that runs) in the bound host, returning to
         * {@code parent} (null: the current screen) when it closes. With no host bound nothing opens (Diagnostics already
         * shows "No UI host").
         */
        void openScreen(Id contribution, @Nullable Screen parent);

        /**
         * The game screen of the SCREEN contribution {@code contribution} in the bound host (what a {@code MenuEntry} can
         * return), returning to {@code parent} when it closes; null when no host is bound or no running module contributes it.
         */
        @Nullable
        Screen screen(Id contribution, @Nullable Screen parent);

        /** {@link #openScreen(Id, Screen)} returning to the current screen. */
        default void openScreen(Id contribution) {
            openScreen(contribution, null);
        }

        /**
         * The layout of the UI host bound at launch: where the player put things, the visibility modes and whether the layout
         * editor is open (an element then draws sample data). It answers for whichever host is bound when it is read; with no
         * host it is a layout of defaults.
         */
        com.drtheory.companion.api.v0.ui.UiLayout layout();

        /** Offers {@code host}; the core binds one offered host at launch (config {@code ui.host}). */
        void host(com.drtheory.companion.api.v0.ui.UiHost host);
    }

    /** What a module does when the world is left or the game closes; run in registration order. */
    interface Lifecycle {

        /** Runs {@code reset} on disconnect from a server, after the features' own disconnect callbacks: forget per-world state. */
        void onReset(String id, Runnable reset);

        /** Runs {@code stop} when the game is closing: flush and close what the module holds open. */
        void onStop(String id, Runnable stop);

        /**
         * Runs {@code reload} after every completed resource reload (a pack change, F3+T), with the manager that
         * reload produced. The host registers the listener under {@code drtcompanion:<id>}.
         */
        void onResourceReload(String id, Consumer<ResourceManager> reload);
    }

    /**
     * Screen hooks. A module never registers Fabric screen events: the host registers one listener, calls every
     * active module's hook in registration order and guards each call.
     */
    interface Screens {

        /** Calls {@code hook} for every screen that opens, while the module is active. */
        void afterInit(String id, ScreenHook hook);
    }

    /**
     * Chat hooks. A module never registers Fabric chat events: the host calls every active module's listener, in
     * registration order, and draws the tag of the module that set one.
     */
    interface Chat {

        /**
         * Calls {@code listener} with the clean text of every system line, after the other modules' chat readers
         * and before the proc feedback, while the module is active. {@code id} names the listener in the log.
         */
        void onSystemLine(String id, Consumer<String> listener);

        /**
         * Calls {@code listener} with the clean text of every chat and system line that is not an action-bar line,
         * before the system-line listeners and the proc feedback, while the module is active. {@code id} names the
         * listener in the log.
         */
        void onLine(String id, Consumer<String> listener);

        /**
         * Sets the tag drawn in front of the typed text of the chat input: {@code tag} maps the typed text to a
         * legacy-coded tag (empty: none). Empty while the module is off; a second module's tag replaces the first.
         */
        void inputTag(UnaryOperator<String> tag);
    }

    /**
     * Key mappings. Fabric takes mappings only while the game starts, so the host registers every declared mapping
     * at launch (category {@code drtcompanion:main}); one whose module is not active stays in Controls and does
     * nothing.
     */
    interface Keys {

        /**
         * Declares a mapping. {@code translationKey} (e.g. {@code key.drtcompanion.dump}) and {@code defaultKey} (a
         * GLFW key code) name it in Controls; {@code onPress} runs once per press, on the client tick. {@code id}
         * is unique across all modules.
         */
        void mapping(String id, String translationKey, int defaultKey, Runnable onPress);
    }

    /**
     * Input rows: a module's listener on a record type the host dispatches (a container click, an outgoing packet, a
     * chat line, ...), run in the host's dispatcher at the same place its own rows are: by {@link InputPhase}, the host's
     * rows first and then the modules' in registration order. A row of a module that is off, or not satisfied, does not
     * run. The record types are the host's {@code platform.input} classes, passed as class objects; the API names none.
     */
    interface Inputs {

        /**
         * Adds a row for {@code type}. {@code handler} returns true to consume the input (a guard cancelling a click).
         * {@code boundary} names the place in the failure log, {@code id} the row (the same id may be used on
         * different types). {@code onFailure} says what a throw does, see {@link InputFailure}.
         */
        <T> void row(
                Class<T> type,
                InputPhase phase,
                String id,
                String boundary,
                InputFailure onFailure,
                Predicate<T> handler);
    }

    /**
     * Facts: what the mod concludes, as typed records ({@code api.v0.fact}: {@link Fact}, the host's records and
     * {@link NamedFact}). The host stays the fan-out hub: it publishes its own facts, a module publishes facts of its own
     * through {@link #publish}, and every subscriber of a type gets each one.
     *
     * <p>Guarantees: facts are delivered breadth-first in publication order right after the input dispatch that
     * published them (a fact published while delivering goes to the end of the queue); the subscribers of one fact type
     * run in the order they were added, the host's own first and then the modules' in registration order; subscribers
     * observe, never consume; one that throws is isolated and logged, the others still get the fact; a subscriber of a
     * module that is off, or not satisfied, gets nothing; a fact a module publishes while it is off, not satisfied or
     * crashed is dropped (logged once per type at debug).
     *
     * <p>A module may declare its own fact record in its own source set; another module subscribes to it by class only
     * when it compiles against it (a declared {@code uses}). Without that coupling, publish a {@link NamedFact} and
     * subscribe by id.
     */
    interface Facts {

        /** Subscribes {@code subscriber} to facts of exactly {@code type}; {@code id} names it in the log. */
        <F> void subscribe(Class<F> type, String id, Consumer<F> subscriber);

        /** Subscribes {@code subscriber} to the {@link NamedFact}s whose id is {@code factId}; {@code id} names it in the log. */
        void subscribe(Id factId, String id, Consumer<NamedFact> subscriber);

        /**
         * Publishes {@code fact}, owned by this module. The fact's id must belong to the module (same namespace, first
         * path segment this module's: {@code drtcompanion:capture/run_ended} from run). A mismatch throws
         * {@link IllegalArgumentException} when the host runs with {@code -Ddrt.selftest=true} (dev client, tests) and is
         * logged and dropped otherwise. Main thread only; a fact published off it is refused and logged.
         */
        <F extends Fact> void publish(F fact);
    }

    /** Services between modules, by type. */
    interface Services {

        /** Provides {@code impl} for {@code type}; live only while this module is active. A second provider of a type throws. */
        <T> void provide(Class<T> type, T impl);

        /** A reference to the provider of {@code type}, whenever it appears. */
        <T> ServiceRef<T> ref(Class<T> type);
    }
}
