package com.sakan.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
class PaymentStatusTest {

    private static final StatusTransitions<PaymentStatus> TRANSITIONS =
            StatusTransitions.from(PaymentStatus.class, PaymentStatus::allowedTargets);

    private static final Set<String> ALLOWED = Set.of(
            "PENDING->PAID",
            "PENDING->OVERDUE",
            "OVERDUE->PAID");

    static Stream<Arguments> everyPair() {
        Stream.Builder<Arguments> pairs = Stream.builder();
        for (PaymentStatus from : PaymentStatus.values()) {
            for (PaymentStatus to : PaymentStatus.values()) {
                pairs.add(Arguments.of(from, to, ALLOWED.contains(from + "->" + to)));
            }
        }
        return pairs.build();
    }

    @ParameterizedTest(name = "{0} -> {1} allowed: {2}")
    @MethodSource("everyPair")
    @DisplayName("Only PENDING->PAID, PENDING->OVERDUE, and OVERDUE->PAID are allowed transitions")
    void transitionMatrixMatchesPaymentRules(PaymentStatus from, PaymentStatus to, boolean expected) {
        assertThat(from.canTransitionTo(to)).isEqualTo(expected);
        assertThat(TRANSITIONS.isAllowed(from, to)).isEqualTo(expected);

        if (expected) {
            assertThatCode(() -> TRANSITIONS.assertAllowed(from, to)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> TRANSITIONS.assertAllowed(from, to))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }
    }

    @Test
    @DisplayName("PENDING allows transitions strictly to PAID and OVERDUE")
    void pendingAllowsPaidAndOverdueOnly() {
        assertThat(PaymentStatus.PENDING.allowedTargets())
                .containsExactlyInAnyOrder(PaymentStatus.PAID, PaymentStatus.OVERDUE);
    }

    @Test
    @DisplayName("OVERDUE allows transition strictly to PAID")
    void overdueAllowsPaidOnly() {
        assertThat(PaymentStatus.OVERDUE.allowedTargets())
                .containsExactly(PaymentStatus.PAID);
    }

    @Test
    @DisplayName("PAID is terminal and rejects transitions to any status")
    void paidRejectsAllTransitions() {
        assertThat(PaymentStatus.PAID.allowedTargets()).isEmpty();
        for (PaymentStatus target : PaymentStatus.values()) {
            assertThat(PaymentStatus.PAID.canTransitionTo(target)).isFalse();
            assertThatThrownBy(() -> TRANSITIONS.assertAllowed(PaymentStatus.PAID, target))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }
    }
}
