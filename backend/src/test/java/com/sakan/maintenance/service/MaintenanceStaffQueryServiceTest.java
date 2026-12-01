package com.sakan.maintenance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.maintenance.dto.MaintenanceStaffOptionResponse;
import com.sakan.maintenance.repository.MaintenanceTicketHistoryRepository;
import com.sakan.maintenance.repository.MaintenanceTicketRepository;
import com.sakan.maintenance.service.MaintenanceStaffLookup.StaffOption;
import com.sakan.support.tags.UnitTest;

@UnitTest
@ExtendWith(MockitoExtension.class)
class MaintenanceStaffQueryServiceTest {

    @Mock
    private MaintenanceTicketRepository ticketRepository;

    @Mock
    private MaintenanceTicketHistoryRepository historyRepository;

    @Mock
    private ActiveLeaseLookup activeLeaseLookup;

    @Mock
    private PropertyOwnershipLookup propertyOwnershipLookup;

    @Mock
    private MaintenanceStaffLookup maintenanceStaffLookup;

    @Mock
    private StatusTransitionService statusTransitionService;

    private MaintenanceTicketService service;

    @BeforeEach
    void setUp() {
        service = new MaintenanceTicketServiceImpl(
                ticketRepository,
                historyRepository,
                activeLeaseLookup,
                propertyOwnershipLookup,
                maintenanceStaffLookup,
                statusTransitionService,
                Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    @DisplayName("listAvailableStaff delegates to MaintenanceStaffLookup and maps options cleanly")
    void listAvailableStaff_populated_mapsOptionsInOrder() {
        when(maintenanceStaffLookup.findEnabledMaintenanceStaff()).thenReturn(List.of(
                new StaffOption(40L, "alpha_tech"),
                new StaffOption(41L, "zayd_tech")));

        List<MaintenanceStaffOptionResponse> result = service.listAvailableStaff();

        assertThat(result).containsExactly(
                new MaintenanceStaffOptionResponse(40L, "alpha_tech"),
                new MaintenanceStaffOptionResponse(41L, "zayd_tech"));
        verify(maintenanceStaffLookup).findEnabledMaintenanceStaff();
        verifyNoInteractions(ticketRepository, historyRepository, activeLeaseLookup, propertyOwnershipLookup);
    }

    @Test
    @DisplayName("listAvailableStaff returns empty list when no enabled maintenance staff exist")
    void listAvailableStaff_empty_returnsEmptyList() {
        when(maintenanceStaffLookup.findEnabledMaintenanceStaff()).thenReturn(List.of());

        List<MaintenanceStaffOptionResponse> result = service.listAvailableStaff();

        assertThat(result).isEmpty();
        verify(maintenanceStaffLookup).findEnabledMaintenanceStaff();
        verifyNoInteractions(ticketRepository, historyRepository, activeLeaseLookup, propertyOwnershipLookup);
    }
}
