package com.sakan.payment.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import com.sakan.payment.service.PaymentOverdueService;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.TestUserFixtures;
import com.sakan.support.tags.IntegrationTest;
import com.sakan.support.tags.RegressionTest;

import jakarta.persistence.EntityManager;

@RegressionTest
@IntegrationTest
@Transactional
class PaymentIntegrationTest extends AbstractIntegrationTest {

    private static final long OWNER_ID = 301L;
    private static final long AGENT_ID = 302L;
    private static final long TENANT_ID = 303L;
    private static final long OTHER_TENANT_ID = 304L;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentOverdueService paymentOverdueService;

    @Autowired
    private Clock clock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mvc;
    private Contract contract;

    @BeforeEach
    void setUp() {
        TestUserFixtures.ensureUsers(jdbcTemplate, OWNER_ID, AGENT_ID, TENANT_ID, OTHER_TENANT_ID);

        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        Property property = new Property();
        property.setOwnerId(OWNER_ID);
        property.setAgentId(AGENT_ID);
        property.setTitle("Maadi Payment IT Apartment");
        property.setDescription("Published rental property for payment IT");
        property.setPurpose(PropertyPurpose.RENT);
        property.setPropertyTypeId(1L);
        property.setLocationId(1L);
        property.setPrice(new BigDecimal("15000.00"));
        property.setCurrency(Currency.EGP);
        property.setBedrooms(2);
        property.setBathrooms(1);
        property.setAreaSqm(new BigDecimal("110.00"));
        property.setStatus(PropertyStatus.PUBLISHED);
        Property savedProperty = propertyRepository.saveAndFlush(property);

        Contract c = new Contract();
        c.setOfferId(9301L);
        c.setPropertyId(savedProperty.getId());
        c.setOwnerId(OWNER_ID);
        c.setTenantId(TENANT_ID);
        c.setStartDate(LocalDate.now(clock).minusMonths(2));
        c.setEndDate(LocalDate.now(clock).plusMonths(10));
        c.setMonthlyRent(new BigDecimal("15000.00"));
        c.setCurrency(Currency.EGP);
        c.setStatus(ContractStatus.ACTIVE);
        contract = contractRepository.saveAndFlush(c);
    }

    @Test
    @DisplayName("Overdue bulk update transitions past-due PENDING rows on real PostGIS, is idempotent, and supports paying + filtered history")
    void overduePayAndFilteredHistory_workEndToEndOnRealPostgis() throws Exception {
        LocalDate todayUtc = LocalDate.now(clock);

        Payment pastPending = insertPayment(contract.getId(), todayUtc.minusDays(5), PaymentStatus.PENDING, null);
        Payment todayPending = insertPayment(contract.getId(), todayUtc, PaymentStatus.PENDING, null);
        Payment alreadyPaidOld = insertPayment(
                contract.getId(), todayUtc.minusMonths(2), PaymentStatus.PAID, Instant.now(clock).minusSeconds(86400));

        // 1. Run overdue job -> only pastPending becomes OVERDUE
        int firstUpdate = paymentOverdueService.markOverduePayments();
        entityManager.clear();

        assertThat(firstUpdate).isEqualTo(1);
        assertThat(paymentRepository.findById(pastPending.getId()).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.OVERDUE);
        assertThat(paymentRepository.findById(todayPending.getId()).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(alreadyPaidOld.getId()).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.PAID);

        // 2. Idempotency: second run updates 0 rows
        int secondUpdate = paymentOverdueService.markOverduePayments();
        assertThat(secondUpdate).isZero();

        // 3. Pay the OVERDUE payment via POST /api/payments/{id}/pay as TENANT
        mvc.perform(post("/api/payments/{id}/pay", pastPending.getId())
                        .with(csrf())
                        .with(user(String.valueOf(TENANT_ID)).roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pastPending.getId()))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paidAt").isNotEmpty());

        entityManager.flush();
        entityManager.clear();
        Payment reloadedPaid = paymentRepository.findById(pastPending.getId()).orElseThrow();
        assertThat(reloadedPaid.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(reloadedPaid.getPaidAt()).isNotNull();

        // Paying again -> 409 Conflict
        mvc.perform(post("/api/payments/{id}/pay", pastPending.getId())
                        .with(csrf())
                        .with(user(String.valueOf(OWNER_ID)).roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // 4. Query history with filters via GET /api/payments
        // Tenant sees 2 PAID rows when filtered by status=PAID & contractId
        mvc.perform(get("/api/payments")
                        .param("status", "PAID")
                        .param("contractId", String.valueOf(contract.getId()))
                        .with(user(String.valueOf(TENANT_ID)).roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].status").value("PAID"))
                .andExpect(jsonPath("$.content[1].status").value("PAID"));

        // Date range filter (from=today, to=today) returns only todayPending
        mvc.perform(get("/api/payments")
                        .param("from", todayUtc.toString())
                        .param("to", todayUtc.toString())
                        .with(user(String.valueOf(OWNER_ID)).roles("OWNER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(todayPending.getId()));

        // Unrelated user querying this contractId gets empty page (no existence leak)
        mvc.perform(get("/api/payments")
                        .param("contractId", String.valueOf(contract.getId()))
                        .with(user(String.valueOf(OTHER_TENANT_ID)).roles("BUYER_TENANT"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    private Payment insertPayment(Long contractId, LocalDate dueDate, PaymentStatus status, Instant paidAt) {
        Payment p = new Payment();
        p.setContractId(contractId);
        p.setPeriodStart(dueDate);
        p.setPeriodEnd(dueDate.plusMonths(1).minusDays(1));
        p.setDueDate(dueDate);
        p.setAmount(new BigDecimal("15000.00"));
        p.setCurrency(Currency.EGP);
        p.setStatus(status);
        p.setPaidAt(paidAt);
        return paymentRepository.saveAndFlush(p);
    }
}
