package com.sakan.maintenance.dto;

// Intentionally omits PII (email, phone) so owners and agents only see assignable staff identifiers.
public record MaintenanceStaffOptionResponse(Long id, String username) {
}
