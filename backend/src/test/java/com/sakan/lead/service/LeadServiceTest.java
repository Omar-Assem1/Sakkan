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
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.InvalidStatusTransitionException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.lead.domain.Lead;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;
import com.sakan.lead.repository.LeadRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.repository.PropertyRepository;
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

    @Mock
    private PropertyRepository propertyRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private LeadService service;

    @BeforeEach
    void setUp() {
        service = new LeadService(leadRepository, propertyRepository, new StatusTransitionService(eventPublisher));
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

    @Test
    void updateStatus_allowsNewToContactedAndContactedToClosedForOwner() {
        Lead lead = leadEntity(1L, 100L, LeadStatus.NEW);
        Property property = ownedProperty(10L, null);
        when(leadRepository.findById(1L)).thenReturn(Optional.of(lead));
        when(propertyRepository.findById(100L)).thenReturn(Optional.of(property));
        when(leadRepository.save(lead)).thenReturn(lead);
        when(leadRepository.findLeadResponseById(1L))
                .thenReturn(Optional.of(sampleLead(1L, 100L, LeadStatus.CONTACTED)));

        var contacted = service.updateStatus(1L, LeadStatus.CONTACTED, OWNER);
        assertEquals(LeadStatus.CONTACTED, contacted.status());
        assertEquals(LeadStatus.CONTACTED, lead.getStatus());

        when(leadRepository.findLeadResponseById(1L))
                .thenReturn(Optional.of(sampleLead(1L, 100L, LeadStatus.CLOSED)));
        var closed = service.updateStatus(1L, LeadStatus.CLOSED, OWNER);
        assertEquals(LeadStatus.CLOSED, closed.status());
        assertEquals(LeadStatus.CLOSED, lead.getStatus());
    }

    @Test
    void updateStatus_allowsAssignedAgent() {
        Lead lead = leadEntity(2L, 100L, LeadStatus.NEW);
        Property property = ownedProperty(99L, 11L);
        when(leadRepository.findById(2L)).thenReturn(Optional.of(lead));
        when(propertyRepository.findById(100L)).thenReturn(Optional.of(property));
        when(leadRepository.save(lead)).thenReturn(lead);
        when(leadRepository.findLeadResponseById(2L))
                .thenReturn(Optional.of(sampleLead(2L, 100L, LeadStatus.CONTACTED)));

        var result = service.updateStatus(2L, LeadStatus.CONTACTED, AGENT);
        assertEquals(LeadStatus.CONTACTED, result.status());
    }

    @Test
    void updateStatus_rejectsIllegalBackwardTransitions() {
        Lead closedLead = leadEntity(3L, 100L, LeadStatus.CLOSED);
        Property property = ownedProperty(10L, null);
        when(leadRepository.findById(3L)).thenReturn(Optional.of(closedLead));
        when(propertyRepository.findById(100L)).thenReturn(Optional.of(property));

        assertThrows(InvalidStatusTransitionException.class,
                () -> service.updateStatus(3L, LeadStatus.NEW, OWNER));
        assertThrows(InvalidStatusTransitionException.class,
                () -> service.updateStatus(3L, LeadStatus.CONTACTED, OWNER));

        Lead contactedLead = leadEntity(4L, 100L, LeadStatus.CONTACTED);
        when(leadRepository.findById(4L)).thenReturn(Optional.of(contactedLead));
        assertThrows(InvalidStatusTransitionException.class,
                () -> service.updateStatus(4L, LeadStatus.NEW, OWNER));
    }

    @Test
    void updateStatus_rejectsOwnerOfDifferentProperty() {
        Lead lead = leadEntity(5L, 100L, LeadStatus.NEW);
        Property otherProperty = ownedProperty(999L, null);
        when(leadRepository.findById(5L)).thenReturn(Optional.of(lead));
        when(propertyRepository.findById(100L)).thenReturn(Optional.of(otherProperty));

        assertThrows(ForbiddenOperationException.class,
                () -> service.updateStatus(5L, LeadStatus.CONTACTED, OWNER));
    }

    @Test
    void updateStatus_throwsNotFoundWhenLeadMissing() {
        when(leadRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.updateStatus(404L, LeadStatus.CONTACTED, OWNER));
    }

    private static Lead leadEntity(Long id, Long propertyId, LeadStatus status) {
        Lead lead = new Lead() {
            @Override
            public Long getId() {
                return id;
            }
        };
        lead.setPropertyId(propertyId);
        lead.setUserId(20L);
        lead.setStatus(status);
        return lead;
    }

    private static Property ownedProperty(Long ownerId, Long agentId) {
        Property p = new Property();
        p.setOwnerId(ownerId);
        p.setAgentId(agentId);
        return p;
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
