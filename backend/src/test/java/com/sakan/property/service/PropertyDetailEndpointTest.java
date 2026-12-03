package com.sakan.property.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakan.common.domain.Currency;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyImage;
import com.sakan.property.domain.PropertyPurpose;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.dto.PropertyMapper;
import com.sakan.property.dto.PropertyResponse;
import com.sakan.property.repository.PropertyImageRepository;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;
import com.sakan.user.domain.User;
import com.sakan.user.service.UserService;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class PropertyDetailEndpointTest {

    @Mock private PropertyRepository propertyRepository;
    @Mock private PropertyMapper propertyMapper;
    @Mock private PropertyImageRepository imageRepository;
    @Mock private UserService userService;

    private PropertyService service;

    @BeforeEach
    void setUp() {
        service = new PropertyService(
                propertyRepository,
                propertyMapper,
                rootId -> rootId == null ? List.of() : List.of(rootId),
                new PropertySortValidator(),
                new StatusTransitionService(event -> { }),
                imageRepository);
        service.setUserService(userService);
    }

    @Test
    void getById_returnsImagesStatusAndAgentContactPhone() {
        Property property = publishedProperty(10L, 1L, 2L);
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(propertyMapper.toResponse(property)).thenReturn(baseResponse(10L, 1L, 2L));

        PropertyImage img = new PropertyImage();
        img.setPropertyId(10L);
        img.setStoragePath("10/1.jpg");
        img.setThumbnailPath("10/1-thumb.jpg");
        img.setMimeType("image/jpeg");
        img.setFileSize(2048L);
        img.setDisplayOrder(0);
        img.setPrimary(true);
        when(imageRepository.findByPropertyIdAndArchivedFalseOrderByDisplayOrderAsc(10L))
                .thenReturn(List.of(img));
        when(userService.findById(2L)).thenReturn(Optional.of(User.builder().phone("+201009998888").build()));

        PropertyResponse res = service.getById(10L, null);

        assertEquals(PropertyStatus.PUBLISHED, res.status());
        assertEquals("+201009998888", res.contactPhone());
        assertEquals(1, res.images().size());
        assertEquals("/api/property-images/10/1.jpg", res.images().get(0).url());
    }

    @Test
    void getById_fallsBackToOwnerPhoneAndReturnsNullWhenUnavailable() {
        Property property = publishedProperty(11L, 1L, 2L);
        when(propertyRepository.findById(11L)).thenReturn(Optional.of(property));
        when(propertyMapper.toResponse(property)).thenReturn(baseResponse(11L, 1L, 2L));
        when(imageRepository.findByPropertyIdAndArchivedFalseOrderByDisplayOrderAsc(11L)).thenReturn(List.of());
        when(userService.findById(2L)).thenReturn(Optional.of(User.builder().phone("  ").build()));
        when(userService.findById(1L)).thenReturn(Optional.of(User.builder().phone("+201001112222").build()));

        PropertyResponse withOwnerPhone = service.getById(11L, null);
        assertEquals("+201001112222", withOwnerPhone.contactPhone());

        when(userService.findById(1L)).thenReturn(Optional.of(User.builder().phone(null).build()));
        PropertyResponse withoutPhone = service.getById(11L, null);
        assertNull(withoutPhone.contactPhone());
    }

    @Test
    void getById_throwsNotFoundForDraftViewedByAnonymous() {
        Property draft = publishedProperty(12L, 1L, null);
        draft.setStatus(PropertyStatus.DRAFT);
        when(propertyRepository.findById(12L)).thenReturn(Optional.of(draft));

        assertThrows(ResourceNotFoundException.class, () -> service.getById(12L, null));
    }

    private static Property publishedProperty(Long id, Long ownerId, Long agentId) {
        Property p = new Property() {
            @Override
            public Long getId() {
                return id;
            }
        };
        p.setOwnerId(ownerId);
        p.setAgentId(agentId);
        p.setStatus(PropertyStatus.PUBLISHED);
        return p;
    }

    private static PropertyResponse baseResponse(Long id, Long ownerId, Long agentId) {
        Instant now = Instant.now();
        return new PropertyResponse(
                id, ownerId, agentId, "Villa", "Desc", PropertyPurpose.RENT, 1L, 1L,
                new BigDecimal("10000"), Currency.EGP, 3, 2, new BigDecimal("180"),
                Set.of(), PropertyStatus.PUBLISHED, now, now);
    }
}
