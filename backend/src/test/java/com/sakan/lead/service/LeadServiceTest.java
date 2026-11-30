package com.sakan.lead.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;
import com.sakan.lead.repository.LeadRepository;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class LeadServiceTest {

    private static final AuthenticatedUser OWNER =
            new AuthenticatedUser(10L, Set.of(AuthenticatedUser.OWNER));
    private static final AuthenticatedUser AGENT =
            new AuthenticatedUser(11L, Set.of(AuthenticatedUser.AGENT));
    private static final AuthenticatedUser BUYER =
            new AuthenticatedUser(12L, Set.of(AuthenticatedUser.BUYER_TENANT));

    @Mock
    private LeadRepository leadRepository;

    private LeadService service;

    @BeforeEach
    void setUp() {
        service = new LeadService(leadRepository);
    }

    @Test
    void listInbox_returnsPaginatedLeadsForOwner() {
        LeadResponse item = sampleLead(1L, 100L, LeadStatus.NEW);
        when(leadRepository.findInboxForOwnerOrAgent(eq(10L), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        var result = service.listInbox(OWNER, null, 0, 20);

        assertEquals(1, result.content().size());
        assertEquals(1L, result.content().get(0).id());
        assertEquals(LeadStatus.NEW, result.content().get(0).status());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(leadRepository).findInboxForOwnerOrAgent(eq(10L), isNull(), pageableCaptor.capture());
        Pageable captured = pageableCaptor.getValue();
        assertEquals(0, captured.getPageNumber());
        assertEquals(20, captured.getPageSize());
        assertEquals(Sort.Direction.DESC, captured.getSort().getOrderFor("createdAt").getDirection());
    }

    @Test
    void listInbox_allowsAgentAndPassesStatusFilter() {
        when(leadRepository.findInboxForOwnerOrAgent(eq(11L), eq(LeadStatus.CONTACTED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        var result = service.listInbox(AGENT, LeadStatus.CONTACTED, 0, 10);

        assertEquals(0, result.totalElements());
        verify(leadRepository).findInboxForOwnerOrAgent(eq(11L), eq(LeadStatus.CONTACTED), any(Pageable.class));
    }

    @Test
    void listInbox_clampsNegativePageAndOversizedPageSize() {
        when(leadRepository.findInboxForOwnerOrAgent(eq(10L), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.listInbox(OWNER, null, -3, 250);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(leadRepository).findInboxForOwnerOrAgent(eq(10L), isNull(), pageableCaptor.capture());
        assertEquals(0, pageableCaptor.getValue().getPageNumber());
        assertEquals(50, pageableCaptor.getValue().getPageSize());
    }

    @Test
    void listInbox_rejectsBuyerTenantRole() {
        assertThrows(ForbiddenOperationException.class, () -> service.listInbox(BUYER, null, 0, 20));
        verifyNoInteractions(leadRepository);
    }

    private static LeadResponse sampleLead(Long id, Long propertyId, LeadStatus status) {
        Instant now = Instant.now();
        return new LeadResponse(
                id,
                propertyId,
                "Sunny Apartment",
                20L,
                "seeker1",
                "seeker1@example.test",
                "+201000000001",
                status,
                now,
                now);
    }
}
