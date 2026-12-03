package com.sakan.contract.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.contract.repository.ContractRepository;
import com.sakan.payment.service.ContractParties;
import com.sakan.payment.service.ContractPartyLookup;
import com.sakan.property.service.PropertyService;

/**
 * Contract-side adapter implementing {@link ContractPartyLookup} so {@code com.sakan.payment} can
 * check payment parties and scope payment history without importing {@code com.sakan.contract.*}.
 */
@Component
@Transactional(readOnly = true)
public class ContractPartyLookupAdapter implements ContractPartyLookup {

    private final ContractRepository contractRepository;
    private final PropertyService propertyService;

    public ContractPartyLookupAdapter(
            ContractRepository contractRepository,
            PropertyService propertyService) {
        this.contractRepository = contractRepository;
        this.propertyService = propertyService;
    }

    @Override
    public Optional<ContractParties> findParties(Long contractId) {
        if (contractId == null) {
            return Optional.empty();
        }
        return contractRepository.findById(contractId)
                .map(c -> new ContractParties(c.getOwnerId(), c.getTenantId()));
    }

    @Override
    public List<Long> findContractIdsForUser(Long userId) {
        if (userId == null) {
            return List.of();
        }
        List<Long> managedPropertyIds = propertyService.findManagedPropertyIds(userId);
        if (managedPropertyIds == null || managedPropertyIds.isEmpty()) {
            return contractRepository.findIdsByOwnerIdOrTenantId(userId);
        }
        return contractRepository.findIdsByUserOrPropertyIds(userId, managedPropertyIds);
    }
}
