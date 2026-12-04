package com.sakan.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.contract.service.OfferClient;
import com.sakan.contract.service.OfferSnapshot;
import com.sakan.offer.domain.OfferStatus;
import com.sakan.offer.dto.OfferResponse;
import com.sakan.offer.service.OfferService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@RegressionTest
@UnitTest
@ExtendWith(MockitoExtension.class)
class OfferServiceClientTest {

    @Mock
    private OfferService offerService;

    private OfferClient offerClient;

    @BeforeEach
    void setUp() {
        offerClient = new OfferClient.OfferServiceClient(offerService);
    }

    @Test
    @DisplayName("OfferServiceClient maps OfferResponse from OfferService into OfferSnapshot")
    void getOfferById_mapsFieldsFromOfferService() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        OfferResponse response = new OfferResponse(
                42L,
                100L,
                20L,
                new BigDecimal("15000.00"),
                Currency.EGP,
                "Accepted offer",
                OfferStatus.ACCEPTED,
                now.plusSeconds(3600),
                now,
                now);
        when(offerService.getOfferById(42L)).thenReturn(response);

        OfferSnapshot snapshot = offerClient.getOfferById(42L);

        assertThat(snapshot.offerId()).isEqualTo(42L);
        assertThat(snapshot.propertyId()).isEqualTo(100L);
        assertThat(snapshot.tenantId()).isEqualTo(20L);
        assertThat(snapshot.amount()).isEqualByComparingTo(new BigDecimal("15000.00"));
        assertThat(snapshot.currency()).isEqualTo("EGP");
        assertThat(snapshot.status()).isEqualTo("ACCEPTED");
    }

    @Test
    @DisplayName("OfferServiceClient rejects null offerId with ResourceNotFoundException")
    void getOfferById_rejectsNullOfferId() {
        assertThatThrownBy(() -> offerClient.getOfferById(null))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(offerService);
    }

    @Test
    @DisplayName("OfferServiceClient propagates ResourceNotFoundException when offer is missing")
    void getOfferById_propagatesNotFound() {
        when(offerService.getOfferById(999L))
                .thenThrow(new ResourceNotFoundException("Offer 999 not found"));

        assertThatThrownBy(() -> offerClient.getOfferById(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");
    }
}
