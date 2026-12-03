package com.sakan.offer.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
class OfferStatusTransitionsTest {

    private static final StatusTransitions<OfferStatus> TRANSITIONS =
            StatusTransitions.from(OfferStatus.class, OfferStatus::allowedTargets);

    @Test
    void everyOfferStatusPairMatchesTheNegotiationLifecycle() {
        Map<OfferStatus, Set<OfferStatus>> expected = Map.of(
                OfferStatus.PENDING, Set.of(OfferStatus.COUNTERED, OfferStatus.ACCEPTED,
                        OfferStatus.REJECTED, OfferStatus.EXPIRED),
                OfferStatus.COUNTERED, Set.of(OfferStatus.ACCEPTED, OfferStatus.REJECTED,
                        OfferStatus.EXPIRED),
                OfferStatus.ACCEPTED, Set.of(),
                OfferStatus.REJECTED, Set.of(),
                OfferStatus.EXPIRED, Set.of());

        for (OfferStatus current : OfferStatus.values()) {
            for (OfferStatus target : OfferStatus.values()) {
                if (expected.get(current).contains(target)) {
                    TRANSITIONS.assertAllowed(current, target);
                } else {
                    assertThrows(InvalidStatusTransitionException.class,
                            () -> TRANSITIONS.assertAllowed(current, target),
                            current + " -> " + target + " must be rejected");
                }
            }
        }

        expected.forEach((status, targets) -> assertEquals(targets, status.allowedTargets()));
    }
}
