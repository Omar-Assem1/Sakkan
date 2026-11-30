package com.sakan.maintenance.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.service.ContractService;

// Cross-module boundary: calls ContractService directly, never ContractRepository.
@Component
public class ContractServiceActiveLeaseLookup implements ActiveLeaseLookup {

    private final ContractService contractService;

    public ContractServiceActiveLeaseLookup(ContractService contractService) {
        this.contractService = contractService;
    }

    @Override
    public Optional<Long> findActiveContractId(Long tenantId, Long propertyId) {
        if (tenantId == null || propertyId == null) {
            return Optional.empty();
        }
        return contractService.findActiveContract(tenantId, propertyId)
                .map(ContractResponse::id);
    }
}
