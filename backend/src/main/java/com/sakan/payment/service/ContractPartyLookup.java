package com.sakan.payment.service;

import java.util.List;
import java.util.Optional;

/**
 * Outbound port owned by {@code com.sakan.payment} and implemented by an adapter inside
 * {@code com.sakan.contract}, keeping dependency direction strictly {@code contract -> payment}.
 */
public interface ContractPartyLookup {

    Optional<ContractParties> findParties(Long contractId);

    List<Long> findContractIdsForUser(Long userId);
}
