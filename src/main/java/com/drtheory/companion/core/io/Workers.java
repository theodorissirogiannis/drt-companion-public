package com.drtheory.companion.core.io;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * The registry of the mod's background executors: name, owning module and queue length, so diagnostics can list what runs.
 * Registering changes nothing about the executor: it is returned as it came. A name registered again replaces the older
 * entry (an executor a module re-creates on each start).
 */
public final class Workers {

    /**
     * One registered executor.
     *
     * @param name the executor's (thread) name
     * @param module the owning module, such as {@code map}
     * @param queue the tasks waiting, or -1 when the executor does not tell
     * @param shutdown whether it was shut down
     */
    public record Info(String name, String module, int queue, boolean shutdown) {}

    private record Entry(String module, ExecutorService exec) {}

    private static final Map<String, Entry> REGISTRY = new ConcurrentHashMap<>();

    private Workers() {}

    /** Registers {@code exec} under {@code name} for {@code module}; returns {@code exec}. */
    public static <E extends ExecutorService> E register(String name, String module, E exec) {
        REGISTRY.put(name, new Entry(module, exec));
        return exec;
    }

    /** The registered executors by name; shut-down ones are dropped after being listed once. */
    public static List<Info> list() {
        List<Info> out = new ArrayList<>();
        REGISTRY.forEach((name, e) -> {
            boolean down = e.exec().isShutdown();
            int queue =
                    e.exec() instanceof ThreadPoolExecutor tpe ? tpe.getQueue().size() : -1;
            out.add(new Info(name, e.module(), queue, down));
            if (down) REGISTRY.remove(name, e);
        });
        out.sort(Comparator.comparing(Info::name));
        return out;
    }

    /** For tests: forgets every entry. */
    public static void clear() {
        REGISTRY.clear();
    }
}
