package com.sakan.maintenance.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sakan.user.domain.RoleName;
import com.sakan.user.domain.User;
import com.sakan.user.service.UserService;

// Cross-module boundary: queries UserService, never UserRepository.
@Component
public class UserServiceMaintenanceStaffLookup implements MaintenanceStaffLookup {

    private final UserService userService;

    public UserServiceMaintenanceStaffLookup(UserService userService) {
        this.userService = userService;
    }

    @Override
    public Optional<StaffCandidate> findById(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return userService.findById(userId).map(UserServiceMaintenanceStaffLookup::toCandidate);
    }

    private static StaffCandidate toCandidate(User user) {
        boolean hasMaintenanceRole = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role.getName() == RoleName.MAINTENANCE_STAFF);
        return new StaffCandidate(user.getId(), user.isEnabled(), hasMaintenanceRole);
    }
}
