package io.github.somilkhan.instaeclipse2.patcher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class PatchKeystoreResourcesTest {
    @Test public void selectsAndroidBksResource() {
        assertEquals("lspatch-keystores/keystore.bks",
                PatchKeystoreResources.forDefaultType("BKS"));
    }

    @Test public void selectsUpstreamJarJksResource() {
        assertEquals("assets/keystore", PatchKeystoreResources.forDefaultType("JKS"));
    }

    @Test public void normalizesDefaultTypeCaseAndWhitespace() {
        assertEquals("lspatch-keystores/keystore.bks",
                PatchKeystoreResources.forDefaultType(" bks "));
    }

    @Test public void rejectsUnknownDefaultTypeRatherThanSelectingWrongKey() {
        try {
            PatchKeystoreResources.forDefaultType("PKCS12");
            fail("Expected unsupported keystore type to be rejected");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("PKCS12"));
        }
    }
}
