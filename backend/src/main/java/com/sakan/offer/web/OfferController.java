package com.sakan.offer.web;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.common.security.CurrentUserProvider;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.dto.OfferResponse;
import com.sakan.offer.service.OfferService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/offers")
@Tag(name = "Offers", description = "Offer submission and negotiation")
public class OfferController {

    private final OfferService offerService;
    private final CurrentUserProvider currentUser;

    public OfferController(OfferService offerService, CurrentUserProvider currentUser) {
        this.offerService = offerService;
        this.currentUser = currentUser;
    }

    @PostMapping
    @PreAuthorize("hasRole('BUYER_TENANT')")
    @Operation(
            summary = "Submit an offer on a published listing",
            description = "Creates a PENDING offer for the authenticated buyer/tenant. A buyer may have only one active offer per listing. If expiresAt is omitted, the configured default expiration is used.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Offer created",
                            content = @Content(schema = @Schema(implementation = OfferResponse.class))),
                    @ApiResponse(responseCode = "400", description = "Invalid offer fields"),
                    @ApiResponse(responseCode = "401", description = "Authentication required"),
                    @ApiResponse(responseCode = "403", description = "Only buyers/tenants may submit offers"),
                    @ApiResponse(responseCode = "404", description = "Listing not found"),
                    @ApiResponse(responseCode = "409", description = "Listing is not published or an active offer already exists")
            })
    public ResponseEntity<OfferResponse> createOffer(@Valid @RequestBody CreateOfferRequest request) {
        OfferResponse created = offerService.createOffer(request, currentUser.require());
        return ResponseEntity.created(URI.create("/api/offers/" + created.id())).body(created);
    }
}
