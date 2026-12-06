package com.frwss.system.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.assertj.core.api.Assertions.assertThat;

class PinVerificationSessionTest {
    private final PinVerificationSession verification = new PinVerificationSession();

    @Test
    void redirectCanOnlyBeConsumedOnce() {
        var session = new MockHttpSession();
        verification.storeRedirect(session, "/admin/users");

        assertThat(verification.consumeRedirect(session)).isEqualTo("/admin/users");
        assertThat(verification.consumeRedirect(session)).isNull();
    }

    @Test
    void verificationIsSessionScopedAndClearPreservesPendingRedirect() {
        var session = new MockHttpSession();
        assertThat(verification.isVerified(session)).isFalse();

        verification.markVerified(session);
        verification.storeRedirect(session, "/admin/users");
        assertThat(verification.isVerified(session)).isTrue();
        assertThat(verification.isVerified(new MockHttpSession())).isFalse();

        verification.clear(session);
        assertThat(verification.isVerified(session)).isFalse();
        assertThat(verification.consumeRedirect(session)).isEqualTo("/admin/users");
    }
}
