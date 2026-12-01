package app.arana.report;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAG-11: home paths, user names, e-mail addresses, credentials in URLs and tokens are replaced. */
class RedactorTest {

    private final Redactor redactor = new Redactor("/home/jdoe", "jdoe", "jdoe-laptop");

    @Test
    void homePathsBecomeATilde() {
        assertEquals("Config: ~/.arana", redactor.redact("Config: /home/jdoe/.arana"));
    }

    @Test
    void userAndHostNamesAreReplaced() {
        assertEquals("<user> on <host>", redactor.redact("jdoe on jdoe-laptop"));
    }

    @Test
    void emailAddressesAreReplaced() {
        assertEquals("from <email>", redactor.redact("from someone@example.org"));
    }

    @Test
    void credentialsInUrlsAreReplaced() {
        assertEquals(
                "GET https://<credentials>@api.example.com/v1",
                redactor.redact("GET https://bob:hunter2@api.example.com/v1"));
    }

    @Test
    void tokensAndSecretsAreReplaced() {
        String out = redactor.redact("Authorization: Bearer abcdefghijklmnop1234 "
                + "https://api.example.com/x?access_token=s3cr3tvalue&page=2 "
                + "ghp_abcdefghijklmnopqrstuvwxyz0123 password=letmein X-Api-Key: k-123456");
        assertFalse(out.contains("abcdefghijklmnop1234"), out);
        assertFalse(out.contains("s3cr3tvalue"), out);
        assertFalse(out.contains("ghp_abcdefghijklmnopqrstuvwxyz0123"), out);
        assertFalse(out.contains("letmein"), out);
        assertFalse(out.contains("k-123456"), out);
        assertTrue(out.contains("&page=2"), "only the secret's value goes: " + out);
    }

    @Test
    void ipAddressesButNotLocalhost() {
        assertEquals("<ip> and 127.0.0.1", redactor.redact("10.1.2.3 and 127.0.0.1"));
    }

    /** The environment block keeps its version numbers, which the IP rule would take for addresses. */
    @Test
    void theEnvironmentKeepsItsVersionNumbersAndLosesTheUser() {
        assertEquals(
                "JavaFX: 27.0.1.1+1\nConfig: ~/.arana (<user>)",
                redactor.redactIdentity("JavaFX: 27.0.1.1+1\nConfig: /home/jdoe/.arana (jdoe)"));
    }
}
