package com.sakan.maintenance.service;

import java.util.List;
import java.util.Optional;

public interface MaintenanceStaffLookup {

    record StaffCandidate(Long id, boolean enabled, boolean maintenanceStaff) {
    }

    record StaffOption(Long id, String username) {
    }

    Optional<StaffCandidate> findById(Long userId);

    List<StaffOption> findEnabledMaintenanceStaff();
}
