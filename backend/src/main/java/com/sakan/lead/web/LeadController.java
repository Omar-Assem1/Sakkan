package com.sakan.lead.web;

import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.lead.dto.RecordLeadRequest;
import com.sakan.lead.dto.RecordLeadResponse;
import com.sakan.lead.service.LeadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/leads")
@Tag(name = "Leads", description = "Lead capture from published listings")
public class LeadController {
    private final LeadService service;
    private final CurrentUserProvider currentUser;
    public LeadController(LeadService service, CurrentUserProvider currentUser) {
        this.service = service; this.currentUser = currentUser;
    }
    @PostMapping
    @Operation(summary = "Record a WhatsApp contact", description = "Persists a NEW lead for a published listing and returns its WhatsApp deep link.")
    @ApiResponse(responseCode = "201", description = "Lead recorded")
    @ApiResponse(responseCode = "404", description = "Published listing not found")
    @ApiResponse(responseCode = "409", description = "Listing has no valid contact phone")
    public ResponseEntity<RecordLeadResponse> record(@Valid @RequestBody RecordLeadRequest request) {
        Long visitorId = currentUser.find().map(user -> user.id()).orElse(null);
        RecordLeadResponse response = service.record(request.propertyId(), visitorId);
        return ResponseEntity.created(URI.create("/api/leads/" + response.leadId())).body(response);
    }
}
