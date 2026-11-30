package com.sakan.common.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.sakan.common.domain.Currency;
import com.sakan.contract.dto.ContractResponse;
import com.sakan.offer.domain.OfferStatus;
import com.sakan.offer.dto.OfferResponse;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.dto.PropertyResponse;
import com.sakan.property.dto.PropertySummaryResponse;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
class LocalisedResponseTest {

    @Test
    void propertyResponses_exposeLocalizedLocationAndAmenityNames() {
        Instant now = Instant.now();
        PropertyResponse detail = new PropertyResponse(
                1L, 2L, null, "Villa", "Desc", PropertyPurpose.SALE, 1L, 10L,
                new BigDecimal("1000000"), Currency.EGP, 3, 2, new BigDecimal("200"),
                Set.of(1L, 2L), PropertyStatus.PUBLISHED, now, now, null,
                "القاهرة", List.of("مسبح", "أمن"));
        PropertySummaryResponse summary = new PropertySummaryResponse(
                1L, 2L, null, "Villa", "Desc", PropertyPurpose.SALE, 1L, 10L,
                new BigDecimal("1000000"), Currency.EGP, 3, 2, new BigDecimal("200"),
                Set.of(1L, 2L), PropertyStatus.PUBLISHED, now, null,
                "Cairo", List.of("Pool", "Security"));

        assertEquals("القاهرة", detail.locationName());
        assertEquals(List.of("مسبح", "أمن"), detail.amenityNames());
        assertEquals("Cairo", summary.locationName());
        assertEquals(List.of("Pool", "Security"), summary.amenityNames());
    }

    @Test
    void offerAndContractResponses_exposeLocalizedLocationAndAmenityNames() {
        Instant now = Instant.now();
        OfferResponse offer = new OfferResponse(
                1L, 10L, 20L, new BigDecimal("15000"), Currency.EGP, "Hi",
                OfferStatus.PENDING, now, now, now,
                "المعادي", List.of("مصعد"));
        ContractResponse contract = new ContractResponse(
                1L, 2L, 10L, 3L, 20L, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 12, 1),
                new BigDecimal("15000"), "EGP", com.sakan.contract.domain.ContractStatus.DRAFT,
                now, now, "Maadi", List.of("Elevator"));

        assertEquals("المعادي", offer.locationName());
        assertEquals(List.of("مصعد"), offer.amenityNames());
        assertEquals("Maadi", contract.locationName());
        assertEquals(List.of("Elevator"), contract.amenityNames());
    }
}
