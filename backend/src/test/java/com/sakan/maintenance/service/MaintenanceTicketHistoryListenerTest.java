package com.sakan.maintenance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.event.StatusChangedEvent;
import com.sakan.maintenance.domain.MaintenanceTicket;
import com.sakan.maintenance.domain.MaintenanceTicketHistory;
import com.sakan.maintenance.domain.TicketCategory;
import com.sakan.maintenance.domain.TicketPriority;
import com.sakan.maintenance.domain.TicketStatus;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.support.tags.UnitTest;

@UnitTest
@ExtendWith(MockitoExtension.class)
class MaintenanceTicketHistoryListenerTest {

    private static final String TICKET_ENTITY_TYPE = "MaintenanceTicket";
    private static final long TICKET_ID = 900L;
    private static final long STAFF_1_ID = 40L;
    private static final long STAFF_2_ID = 41L;
    private static final Instant OCCURRED_AT = Instant.parse("2026-12-01T14:00:00Z");

    @Mock
    private MaintenanceTicketHistoryRepository historyRepository;

    @Mock
    private MaintenanceTicketRepository ticketRepository;

    private MaintenanceTicketHistoryListener listener;

    @BeforeEach
    void setUp() {
        listener = new MaintenanceTicketHistoryListener(historyRepository, ticketRepository);
    }

    @ParameterizedTest(name = "ignores foreign entityType={0}")
    @ValueSource(strings = {"CONTRACT", "OFFER", "VIEWING"})
    @DisplayName("onStatusChanged ignores foreign module StatusChangedEvents without touching repositories")
    void onStatusChanged_foreignEntityType_isIgnored(String foreignEntityType) {
        StatusChangedEvent event = new StatusChangedEvent(
                foreignEntityType, "123", "DRAFT", "ACTIVE", "user:10", OCCURRED_AT);

        listener.onStatusChanged(event);

        verifyNoInteractions(historyRepository, ticketRepository);
    }

    @Test
    @DisplayName("onStatusChanged records initial null -> OPEN creation event with null assignedStaffId")
    void onStatusChanged_initialOpen_recordsCreationHistory() {
        // Lenient allows 3b to either query the ticket or skip lookup when previousStatus is null
        lenient().when(ticketRepository.findById(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.OPEN, null)));
        StatusChangedEvent event = new StatusChangedEvent(
                TICKET_ENTITY_TYPE, String.valueOf(TICKET_ID), null, "OPEN", "user:30", OCCURRED_AT);

        listener.onStatusChanged(event);

        ArgumentCaptor<MaintenanceTicketHistory> captor = ArgumentCaptor.forClass(MaintenanceTicketHistory.class);
        verify(historyRepository).save(captor.capture());
        MaintenanceTicketHistory saved = captor.getValue();

        assertThat(saved.getTicketId()).isEqualTo(TICKET_ID);
        assertThat(saved.getPreviousStatus()).isNull();
        assertThat(saved.getNewStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(saved.getAssignedStaffId()).isNull();
        assertThat(saved.getChangedBy()).isEqualTo("user:30");
        assertThat(saved.getOccurredAt()).isEqualTo(OCCURRED_AT);
    }

    @Test
    @DisplayName("onStatusChanged records OPEN -> ASSIGNED with snapshot of assigned staff ID")
    void onStatusChanged_assignment_snapshotsAssignedStaffId() {
        when(ticketRepository.findById(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.ASSIGNED, STAFF_1_ID)));
        StatusChangedEvent event = new StatusChangedEvent(
                TICKET_ENTITY_TYPE, String.valueOf(TICKET_ID), "OPEN", "ASSIGNED", "user:10", OCCURRED_AT);

        listener.onStatusChanged(event);

        ArgumentCaptor<MaintenanceTicketHistory> captor = ArgumentCaptor.forClass(MaintenanceTicketHistory.class);
        verify(historyRepository).save(captor.capture());
        MaintenanceTicketHistory saved = captor.getValue();

        assertThat(saved.getTicketId()).isEqualTo(TICKET_ID);
        assertThat(saved.getPreviousStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(saved.getNewStatus()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(saved.getAssignedStaffId()).isEqualTo(STAFF_1_ID);
        assertThat(saved.getChangedBy()).isEqualTo("user:10");
        assertThat(saved.getOccurredAt()).isEqualTo(OCCURRED_AT);
    }

    @Test
    @DisplayName("onStatusChanged records ASSIGNED -> ASSIGNED reassignment with updated staff snapshot")
    void onStatusChanged_reassignment_snapshotsNewAssignedStaffId() {
        when(ticketRepository.findById(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.ASSIGNED, STAFF_2_ID)));
        StatusChangedEvent event = new StatusChangedEvent(
                TICKET_ENTITY_TYPE, String.valueOf(TICKET_ID), "ASSIGNED", "ASSIGNED", "user:20", OCCURRED_AT);

        listener.onStatusChanged(event);

        ArgumentCaptor<MaintenanceTicketHistory> captor = ArgumentCaptor.forClass(MaintenanceTicketHistory.class);
        verify(historyRepository).save(captor.capture());
        MaintenanceTicketHistory saved = captor.getValue();

        assertThat(saved.getTicketId()).isEqualTo(TICKET_ID);
        assertThat(saved.getPreviousStatus()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(saved.getNewStatus()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(saved.getAssignedStaffId()).isEqualTo(STAFF_2_ID);
        assertThat(saved.getChangedBy()).isEqualTo("user:20");
        assertThat(saved.getOccurredAt()).isEqualTo(OCCURRED_AT);
    }

    @Test
    @DisplayName("onStatusChanged records ASSIGNED -> IN_PROGRESS preserving assigned staff snapshot")
    void onStatusChanged_startWork_preservesAssignedStaffSnapshot() {
        when(ticketRepository.findById(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.IN_PROGRESS, STAFF_2_ID)));
        StatusChangedEvent event = new StatusChangedEvent(
                TICKET_ENTITY_TYPE, String.valueOf(TICKET_ID), "ASSIGNED", "IN_PROGRESS", "user:41", OCCURRED_AT);

        listener.onStatusChanged(event);

        ArgumentCaptor<MaintenanceTicketHistory> captor = ArgumentCaptor.forClass(MaintenanceTicketHistory.class);
        verify(historyRepository).save(captor.capture());
        MaintenanceTicketHistory saved = captor.getValue();

        assertThat(saved.getTicketId()).isEqualTo(TICKET_ID);
        assertThat(saved.getPreviousStatus()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(saved.getNewStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(saved.getAssignedStaffId()).isEqualTo(STAFF_2_ID);
        assertThat(saved.getChangedBy()).isEqualTo("user:41");
        assertThat(saved.getOccurredAt()).isEqualTo(OCCURRED_AT);
    }

    @Test
    @DisplayName("onStatusChanged records IN_PROGRESS -> RESOLVED preserving assigned staff snapshot")
    void onStatusChanged_resolve_preservesAssignedStaffSnapshot() {
        when(ticketRepository.findById(TICKET_ID))
                .thenReturn(Optional.of(ticket(TicketStatus.RESOLVED, STAFF_2_ID)));
        StatusChangedEvent event = new StatusChangedEvent(
                TICKET_ENTITY_TYPE, String.valueOf(TICKET_ID), "IN_PROGRESS", "RESOLVED", "user:41", OCCURRED_AT);

        listener.onStatusChanged(event);

        ArgumentCaptor<MaintenanceTicketHistory> captor = ArgumentCaptor.forClass(MaintenanceTicketHistory.class);
        verify(historyRepository).save(captor.capture());
        MaintenanceTicketHistory saved = captor.getValue();

        assertThat(saved.getTicketId()).isEqualTo(TICKET_ID);
        assertThat(saved.getPreviousStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(saved.getNewStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(saved.getAssignedStaffId()).isEqualTo(STAFF_2_ID);
        assertThat(saved.getChangedBy()).isEqualTo("user:41");
        assertThat(saved.getOccurredAt()).isEqualTo(OCCURRED_AT);
    }

    private static MaintenanceTicket ticket(TicketStatus status, Long assignedStaffId) {
        MaintenanceTicket ticket = MaintenanceTicket.open(
                100L,
                500L,
                30L,
                TicketCategory.PLUMBING,
                TicketPriority.HIGH,
                "Leaking sink",
                "Water dripping from kitchen pipe",
                null,
                OCCURRED_AT);
        ticket.setId(TICKET_ID);
        ticket.setStatus(status);
        ticket.setAssignedStaffId(assignedStaffId);
        return ticket;
    }
}
