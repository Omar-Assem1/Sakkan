package com.sakan.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;
import org.junit.jupiter.api.Test;

@RegressionTest
@UnitTest
class LoginAttemptLimiterTest {

    @Test
    void blocksAtConfiguredFailureLimitAndReturnsRetryAfter() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(2, 15);

        assertThat(limiter.isBlocked("client-a")).isFalse();
        limiter.recordFailure("client-a");
        assertThat(limiter.isBlocked("client-a")).isFalse();
        limiter.recordFailure("client-a");

        assertThat(limiter.isBlocked("client-a")).isTrue();
        assertThat(limiter.retryAfterSeconds("client-a")).isBetween(1L, 900L);
    }

    @Test
    void successfulLoginClearsFailureBudget() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(1, 15);
        limiter.recordFailure("client-a");

        limiter.recordSuccess("client-a");

        assertThat(limiter.isBlocked("client-a")).isFalse();
        assertThat(limiter.retryAfterSeconds("client-a")).isZero();
    }

    @Test
    void expiredWindowIsRemovedAndAllowsNewAttempts() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(1, 0);
        limiter.recordFailure("client-a");

        assertThat(limiter.isBlocked("client-a")).isFalse();
        assertThat(limiter.retryAfterSeconds("client-a")).isZero();
    }
}
