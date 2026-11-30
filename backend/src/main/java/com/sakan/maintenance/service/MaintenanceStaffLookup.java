package com.sakan.maintenance.service;

import java.util.Optional;

// Local port decoupling maintenance from UserService/User entities; implemented in Micro-Slice 2b.
public interface MaintenanceStaffLookup {

    record StaffCandidate(Long id, boolean enabled, boolean maintenanceStaff) {
    }

    Optional<StaffCandidate> findById(Long userId);
}
