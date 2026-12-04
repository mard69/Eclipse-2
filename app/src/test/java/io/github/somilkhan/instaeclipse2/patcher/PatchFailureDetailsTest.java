package io.github.somilkhan.instaeclipse2.patcher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PatchFailureDetailsTest {
    @Test public void includesWrappedSignerRootCause() {
        Throwable root = new IllegalStateException("JKS provider unavailable");
        Throwable wrapped = new Exception("Failed to register signer", root);

        String message = PatchFailureDetails.summarize(wrapped);

        assertTrue(message.contains("Failed to register signer"));
        assertTrue(message.contains("JKS provider unavailable"));
    }

    @Test public void boundsCauseDepthAndMessageLength() {
        Throwable error = new Exception("root " + "x".repeat(800));
        for (int i = 0; i < 8; i++) error = new Exception("wrapper " + i, error);

        String message = PatchFailureDetails.summarize(error);

        assertTrue(message.length() <= 600);
        assertTrue(message.contains("wrapper 7"));
        assertTrue(!message.contains("wrapper 2"));
    }

    @Test public void handlesNullAndCauseCycles() {
        assertEquals("Unknown error", PatchFailureDetails.summarize(null));
        Throwable cyclic = new Throwable("cycle") {
            @Override public synchronized Throwable getCause() { return this; }
        };
        assertTrue(PatchFailureDetails.summarize(cyclic).contains("cycle"));
    }
}
