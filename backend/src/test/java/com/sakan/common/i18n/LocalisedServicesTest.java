package com.sakan.common.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.sakan.common.domain.Currency;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.contract.domain.Contract;
import com.sakan.contract.domain.ContractStatus;
import com.sakan.contract.dto.CreateContractRequest;
import com.sakan.contract.repository.ContractRepository;
import com.sakan.contract.service.ContractService;
import com.sakan.contract.service.OfferClient;
import com.sakan.contract.service.OfferSnapshot;
import com.sakan.contract.service.PropertyOwnershipChecker;
import com.sakan.offer.domain.Offer;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.repository.OfferRepository;
import com.sakan.offer.service.OfferService;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.dto.PropertyMapper;
import com.sakan.property.dto.PropertyResponse;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.property.service.PropertyService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class LocalisedServicesTest {

    @Mock private PropertyRepository propertyRepository;
    @Mock private PropertyMapper propertyMapper;
    @Mock private OfferRepository offerRepository;
    @Mock private ContractRepository contractRepository;
    @Mock private OfferClient offerClient;
    @Mock private PropertyOwnershipChecker ownershipChecker;
    @Mock private com.sakan.common.security.CurrentUserProvider currentUserProvider;
    @Mock private LocalisedCatalogLookup catalogLookup;

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void propertyService_getById_localisesPerAcceptLanguage() {
        setAcceptLanguage("ar;q=0.9,en;q=0.8");
        PropertyService service = new PropertyService(propertyRepository, propertyMapper);
        service.setCatalogLookup(catalogLookup);

        Property property = publishedProperty(10L, 5L, Set.of(1L));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(propertyMapper.toResponse(property)).thenReturn(new PropertyResponse(
                10L, 1L, null, "Villa", "Desc", PropertyPurpose.RENT, 1L, 5L,
                new BigDecimal("1000"), Currency.EGP, 2, 1, new BigDecimal("100"),
                Set.of(1L), PropertyStatus.PUBLISHED, Instant.now(), Instant.now()));
        when(catalogLookup.findLocationName(5L, true)).thenReturn("الزمالك");
        when(catalogLookup.findAmenityNames(Set.of(1L), true)).thenReturn(List.of("مسبح"));

        PropertyResponse res = service.getById(10L, null);

        assertEquals("الزمالك", res.locationName());
        assertEquals(List.of("مسبح"), res.amenityNames());
    }

    @Test
    void offerService_createOffer_localisesPerAcceptLanguage() {
        setAcceptLanguage("fr");
        OfferService service = new OfferService(offerRepository, propertyRepository, Duration.ofDays(7),
                new StatusTransitionService(event -> { }));
        service.setCatalogLookup(catalogLookup);

        Property property = publishedProperty(10L, 5L, Set.of(1L));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(offerRepository.existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(eq(20L), eq(10L), any()))
                .thenReturn(false);
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(catalogLookup.findLocationName(5L, false)).thenReturn("Zamalek");
        when(catalogLookup.findAmenityNames(Set.of(1L), false)).thenReturn(List.of("Pool"));

        AuthenticatedUser buyer = new AuthenticatedUser(20L, Set.of(AuthenticatedUser.BUYER_TENANT));
        var res = service.createOffer(
                new CreateOfferRequest(10L, new BigDecimal("5000"), Currency.EGP, null, null),
                buyer);

        assertEquals("Zamalek", res.locationName());
        assertEquals(List.of("Pool"), res.amenityNames());
    }

    @Test
    void contractService_createFromOffer_localisesPerAcceptLanguage() {
        setAcceptLanguage("ar");
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);
        ContractService service = new ContractService(
                contractRepository,
                offerClient,
                ownershipChecker,
                currentUserProvider,
                clock,
                new StatusTransitionService(event -> { }),
                command -> List.of());
        service.setCatalogLookup(catalogLookup);

        when(offerClient.getOfferById(100L)).thenReturn(new OfferSnapshot(
                100L, 50L, 20L, new BigDecimal("15000"), "EGP", "ACCEPTED"));
        when(ownershipChecker.findParties(50L, 10L))
                .thenReturn(Optional.of(new PropertyOwnershipChecker.PropertyParties(10L, null)));
        when(contractRepository.existsByOfferId(100L)).thenReturn(false);
        when(contractRepository.saveAndFlush(any(Contract.class))).thenAnswer(inv -> inv.getArgument(0));
        when(catalogLookup.findNamesForProperty(50L, true))
                .thenReturn(new LocalisedCatalogLookup.LocalisedNames("المعادي", List.of("أمن")));

        var res = service.createFromOffer(
                new CreateContractRequest(100L, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 12, 1)),
                10L);

        assertEquals("المعادي", res.locationName());
        assertEquals(List.of("أمن"), res.amenityNames());
    }

    private static void setAcceptLanguage(String header) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (header != null) {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, header);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static Property publishedProperty(Long id, Long locationId, Set<Long> amenityIds) {
        Property p = new Property() {
            @Override
            public Long getId() {
                return id;
            }
        };
        p.setLocationId(locationId);
        p.setAmenityIds(amenityIds);
        p.setStatus(PropertyStatus.PUBLISHED);
        return p;
    }
}
