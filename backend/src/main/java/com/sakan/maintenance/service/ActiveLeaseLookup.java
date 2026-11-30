package com.sakan.maintenance.service;

import java.util.Optional;

// Local port decoupling maintenance from concrete ContractService; adapted in Micro-Slice 1c.
public interface ActiveLeaseLookup {

    Optional<Long> findActiveContractId(Long tenantId, Long propertyId);
}
