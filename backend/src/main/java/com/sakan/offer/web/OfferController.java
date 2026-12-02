package com.sakan.offer.web;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.sakan.common.security.CurrentUserProvider;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.dto.OfferActionRequest;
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

    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER', 'AGENT')")
    @Operation(summary = "List the authenticated user's sent and received offers")
    public java.util.List<OfferResponse> myOffers() {
        return offerService.myOffers(currentUser.require());
    }

    @PatchMapping("/{id}/counter")
    @PreAuthorize("hasAnyRole('OWNER', 'AGENT')")
    @Operation(summary = "Counter a pending offer as the listing owner or assigned agent",
            description = "Moves a PENDING offer to COUNTERED. Only the property's owner or assigned agent may counter.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Counter offer saved",
                            content = @Content(schema = @Schema(implementation = OfferResponse.class))),
                    @ApiResponse(responseCode = "400", description = "Invalid counter amount, currency, or expiry"),
                    @ApiResponse(responseCode = "403", description = "Caller does not manage this listing"),
                    @ApiResponse(responseCode = "404", description = "Offer not found"),
                    @ApiResponse(responseCode = "409", description = "Offer is expired or cannot be countered")
            })
    public OfferResponse counter(@PathVariable Long id, @Valid @RequestBody OfferActionRequest request) {
        return offerService.counterOffer(id, request, currentUser.require());
    }

    @PatchMapping("/{id}/accept")
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER', 'AGENT')")
    @Operation(summary = "Accept an offer as its authorized responding party",
            description = "The listing owner or assigned agent may accept a PENDING offer. Only its buyer may accept a COUNTERED offer.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Offer accepted",
                            content = @Content(schema = @Schema(implementation = OfferResponse.class))),
                    @ApiResponse(responseCode = "403", description = "Caller is not authorized to respond"),
                    @ApiResponse(responseCode = "404", description = "Offer not found"),
                    @ApiResponse(responseCode = "409", description = "Offer is expired or already resolved")
            })
    public OfferResponse accept(@PathVariable Long id) {
        return offerService.acceptOffer(id, currentUser.require());
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('BUYER_TENANT', 'OWNER', 'AGENT')")
    @Operation(summary = "Reject an offer as its authorized responding party",
            description = "The listing owner or assigned agent may reject a PENDING offer. Only its buyer may reject a COUNTERED offer.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Offer rejected",
                            content = @Content(schema = @Schema(implementation = OfferResponse.class))),
                    @ApiResponse(responseCode = "403", description = "Caller is not authorized to respond"),
                    @ApiResponse(responseCode = "404", description = "Offer not found"),
                    @ApiResponse(responseCode = "409", description = "Offer is expired or already resolved")
            })
    public OfferResponse reject(@PathVariable Long id) {
        return offerService.rejectOffer(id, currentUser.require());
    }
}
