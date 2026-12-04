package io.github.somilkhan.instaeclipse2.patcher;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Formats nested patch failures for the status UI without dumping an unbounded stack trace. */
final class PatchFailureDetails {
    private static final int MAX_CAUSES = 5;
    private static final int MAX_MESSAGE_LENGTH = 600;

    private PatchFailureDetails() {}

    static String summarize(Throwable error) {
        if (error == null) return "Unknown error";
        StringBuilder result = new StringBuilder();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = error;
        for (int count = 0; current != null && count < MAX_CAUSES && seen.add(current); count++) {
            if (result.length() > 0) result.append(" ← ");
            String type = current.getClass().getSimpleName();
            String message = current.getMessage();
            result.append(type.isEmpty() ? "Error" : type);
            if (message != null && !message.trim().isEmpty()) result.append(": ").append(message.trim());
            current = current.getCause();
        }
        if (result.length() > MAX_MESSAGE_LENGTH) {
            result.setLength(MAX_MESSAGE_LENGTH - 1);
            result.append('…');
        }
        return result.toString();
    }
}
