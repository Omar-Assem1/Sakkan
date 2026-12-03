package com.sakan.lead.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RecordLeadRequest(@NotNull @Positive Long propertyId) {}
