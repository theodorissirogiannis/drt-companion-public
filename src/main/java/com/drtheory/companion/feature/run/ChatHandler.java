package com.drtheory.companion.feature.run;

import com.drtheory.companion.feature.run.parse.ChatLine;

/** One step of the {@code ChatPipeline}. */
@FunctionalInterface
public interface ChatHandler {

    /** Handles the line; true means it is consumed and the later handlers do not see it. */
    boolean handle(ChatLine line);
}
