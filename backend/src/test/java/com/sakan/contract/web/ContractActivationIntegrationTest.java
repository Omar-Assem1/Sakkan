package com.sakan.contract.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.sakan.common.domain.Currency;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.payment.domain.Payment;
import com.sakan.payment.domain.PaymentStatus;
import com.sakan.payment.repository.PaymentRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.TestUserFixtures;
import com.sakan.support.tags.IntegrationTest;
import com.sakan.support.tags.RegressionTest;

@RegressionTest
@IntegrationTest
@Transactional
class ContractActivationIntegrationTest extends AbstractIntegrationTest {

    private static final long OWNER_ID = 201L;
    private static final long AGENT_ID = 202L;
    private static final long TENANT_ID = 203L;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mvc;
    private Property property;

    @BeforeEach
    void setUp() {
        TestUserFixtures.ensureUsers(jdbcTemplate, OWNER_ID, AGENT_ID, TENANT_ID);

        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        Property p = new Property();
        p.setOwnerId(OWNER_ID);
        p.setAgentId(AGENT_ID);
        p.setTitle("Gleem Rental Apartment");
        p.setDescription("Published rental property for contract activation IT");
        p.setPurpose(PropertyPurpose.RENT);
        p.setPropertyTypeId(1L);
        p.setLocationId(1L);
        p.setPrice(new BigDecimal("15000.00"));
        p.setCurrency(Currency.EGP);
        p.setBedrooms(3);
        p.setBathrooms(2);
        p.setAreaSqm(new BigDecimal("140.00"));
        p.setStatus(PropertyStatus.PUBLISHED);
        property = propertyRepository.saveAndFlush(p);
    }

    @Test
    @DisplayName("Activating DRAFT contract marks its listing RENTED, persists 12 payments, and rejects a duplicate activation")
    void activate_persistsScheduleAndSecondCallReturns409WithoutDuplicates() throws Exception {
        Contract draft = new Contract();
        draft.setOfferId(9101L);
        draft.setPropertyId(property.getId());
        draft.setOwnerId(OWNER_ID);
        draft.setTenantId(TENANT_ID);
        draft.setStartDate(LocalDate.of(2026, 12, 1));
        draft.setEndDate(LocalDate.of(2027, 12, 1));
        draft.setMonthlyRent(new BigDecimal("15000.00"));
        draft.setCurrency(Currency.EGP);
        draft.setStatus(ContractStatus.DRAFT);
        Contract saved = contractRepository.saveAndFlush(draft);

        // First activation by OWNER -> 200 OK, status ACTIVE
        mvc.perform(post("/api/contracts/{id}/activate", saved.getId())
                        .with(csrf())
                        .with(user(String.valueOf(OWNER_ID)).roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Property activatedListing = propertyRepository.findById(property.getId()).orElseThrow();
        assertThat(activatedListing.getStatus()).isEqualTo(PropertyStatus.RENTED);

        List<Payment> schedule = paymentRepository.findByContractIdOrderByPeriodStartAsc(saved.getId());
        assertThat(schedule).hasSize(12);
        assertThat(schedule.getFirst().getPeriodStart()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(schedule.getFirst().getPeriodEnd()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(schedule.getFirst().getDueDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(schedule.getFirst().getAmount().compareTo(new BigDecimal("15000.00"))).isZero();
        assertThat(schedule.getFirst().getCurrency()).isEqualTo(Currency.EGP);
        assertThat(schedule.getFirst().getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(schedule.getFirst().getPaidAt()).isNull();

        assertThat(schedule.getLast().getPeriodStart()).isEqualTo(LocalDate.of(2027, 11, 1));
        assertThat(schedule.getLast().getPeriodEnd()).isEqualTo(LocalDate.of(2027, 11, 30));

        // Second activation -> 409 Conflict, schedule count stays 12
        mvc.perform(post("/api/contracts/{id}/activate", saved.getId())
                        .with(csrf())
                        .with(user(String.valueOf(AGENT_ID)).roles("AGENT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertThat(paymentRepository.findByContractIdOrderByPeriodStartAsc(saved.getId())).hasSize(12);
    }

    @Test
    @DisplayName("V51 UNIQUE(contract_id, period_start) constraint rejects duplicate payment installment")
    void dbConstraint_uniqueContractAndPeriodStart_rejectsDuplicatePayment() {
        Contract contract = new Contract();
        contract.setOfferId(9102L);
        contract.setPropertyId(property.getId());
        contract.setOwnerId(OWNER_ID);
        contract.setTenantId(TENANT_ID);
        contract.setStartDate(LocalDate.of(2026, 12, 1));
        contract.setEndDate(LocalDate.of(2027, 6, 1));
        contract.setMonthlyRent(new BigDecimal("12000.00"));
        contract.setCurrency(Currency.EGP);
        contract.setStatus(ContractStatus.ACTIVE);
        Contract saved = contractRepository.saveAndFlush(contract);

        LocalDate periodStart = LocalDate.of(2026, 12, 1);
        LocalDate periodEnd = LocalDate.of(2026, 12, 31);

        Payment first = new Payment();
        first.setContractId(saved.getId());
        first.setPeriodStart(periodStart);
        first.setPeriodEnd(periodEnd);
        first.setDueDate(periodStart);
        first.setAmount(new BigDecimal("12000.00"));
        first.setCurrency(Currency.EGP);
        first.setStatus(PaymentStatus.PENDING);
        paymentRepository.saveAndFlush(first);

        Payment duplicate = new Payment();
        duplicate.setContractId(saved.getId());
        duplicate.setPeriodStart(periodStart);
        duplicate.setPeriodEnd(periodEnd);
        duplicate.setDueDate(periodStart);
        duplicate.setAmount(new BigDecimal("12000.00"));
        duplicate.setCurrency(Currency.EGP);
        duplicate.setStatus(PaymentStatus.PENDING);

        assertThatThrownBy(() -> paymentRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
