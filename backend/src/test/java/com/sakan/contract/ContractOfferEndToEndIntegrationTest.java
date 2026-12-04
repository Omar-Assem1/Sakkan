package com.sakan.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ContractConflictException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.contract.service.ContractService;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.dto.OfferResponse;
import com.sakan.offer.service.OfferService;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.tags.IntegrationTest;
import com.sakan.support.tags.RegressionTest;

@RegressionTest
@IntegrationTest
@Transactional
class ContractOfferEndToEndIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private OfferService offerService;

    @Autowired
    private ContractService contractService;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Real OfferService -> ContractService flow persists DRAFT contract in PostGIS with real property ownerId")
    void endToEnd_acceptedOfferCreatesPersistedDraftContractWithRealParties() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Long ownerId = insertUser("owner_" + suffix);
        Long agentId = insertUser("agent_" + suffix);
        Long buyerId = insertUser("buyer_" + suffix);
        Long propertyId = insertPublishedRentalProperty(ownerId, agentId, suffix);

        AuthenticatedUser buyer = new AuthenticatedUser(buyerId, Set.of(AuthenticatedUser.BUYER_TENANT));
        AuthenticatedUser owner = new AuthenticatedUser(ownerId, Set.of(AuthenticatedUser.OWNER));

        OfferResponse submitted = offerService.createOffer(
                new CreateOfferRequest(
                        propertyId,
                        new BigDecimal("18500.00"),
                        Currency.EGP,
                        "Long-term rental offer",
                        Instant.now().plusSeconds(86400)),
                buyer);

        OfferResponse accepted = offerService.acceptOffer(submitted.id(), owner);

        LocalDate start = LocalDate.now().plusDays(5);
        LocalDate end = start.plusMonths(12);
        ContractResponse created = contractService.createFromOffer(
                new CreateContractRequest(accepted.id(), start, end),
                agentId);

        assertThat(created.id()).isNotNull();
        Contract persisted = contractRepository.findById(created.id()).orElseThrow();
        assertThat(persisted.getOfferId()).isEqualTo(accepted.id());
        assertThat(persisted.getPropertyId()).isEqualTo(propertyId);
        assertThat(persisted.getOwnerId()).isEqualTo(ownerId);
        assertThat(persisted.getOwnerId()).isNotEqualTo(agentId);
        assertThat(persisted.getTenantId()).isEqualTo(buyerId);
        assertThat(persisted.getMonthlyRent()).isEqualByComparingTo(new BigDecimal("18500.00"));
        assertThat(persisted.getCurrency()).isEqualTo(Currency.EGP);
        assertThat(persisted.getStatus()).isEqualTo(ContractStatus.DRAFT);
    }

    @Test
    @DisplayName("Real OfferService -> ContractService rejects PENDING offer with 409 and unknown offer with 404")
    void endToEnd_rejectsPendingOfferWithConflictAndMissingOfferWithNotFound() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Long ownerId = insertUser("owner2_" + suffix);
        Long buyerId = insertUser("buyer2_" + suffix);
        Long propertyId = insertPublishedRentalProperty(ownerId, null, suffix);

        AuthenticatedUser buyer = new AuthenticatedUser(buyerId, Set.of(AuthenticatedUser.BUYER_TENANT));
        OfferResponse pending = offerService.createOffer(
                new CreateOfferRequest(
                        propertyId,
                        new BigDecimal("12000.00"),
                        Currency.EGP,
                        null,
                        Instant.now().plusSeconds(86400)),
                buyer);

        LocalDate start = LocalDate.now().plusDays(2);
        LocalDate end = start.plusMonths(6);

        assertThatThrownBy(() -> contractService.createFromOffer(
                new CreateContractRequest(pending.id(), start, end), ownerId))
                .isInstanceOf(ContractConflictException.class);

        assertThatThrownBy(() -> contractService.createFromOffer(
                new CreateContractRequest(999_999_999L, start, end), ownerId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Long insertUser(String username) {
        return jdbc.queryForObject(
                """
                INSERT INTO users (username, email, auth_provider, is_seeded_admin, enabled)
                VALUES (?, ?, 'LOCAL', false, true)
                RETURNING id
                """,
                Long.class,
                username,
                username + "@example.test");
    }

    private Long insertPublishedRentalProperty(Long ownerId, Long agentId, String suffix) {
        Long typeId = jdbc.queryForObject(
                "INSERT INTO property_type (name_en, name_ar) VALUES (?, ?) RETURNING id",
                Long.class, "Contract type " + suffix, "نوع عقد " + suffix);
        Long locationId = jdbc.queryForObject(
                "INSERT INTO location (location_type, name_en, name_ar) VALUES ('GOVERNORATE', ?, ?) RETURNING id",
                Long.class, "Contract loc " + suffix, "موقع عقد " + suffix);
        return jdbc.queryForObject(
                """
                INSERT INTO property (
                    owner_id, agent_id, title, purpose, property_type_id, location_id,
                    price, currency, bedrooms, bathrooms, area_sqm, status
                )
                VALUES (?, ?, ?, 'RENT', ?, ?, 18500.00, 'EGP', 3, 2, 140.00, 'PUBLISHED')
                RETURNING id
                """,
                Long.class,
                ownerId,
                agentId,
                "E2E Contract Apartment " + suffix,
                typeId,
                locationId);
    }
}
