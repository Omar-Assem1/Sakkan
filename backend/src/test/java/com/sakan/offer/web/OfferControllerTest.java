package com.sakan.offer.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.sakan.common.domain.Currency;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.security.CurrentUserProvider;
import com.sakan.offer.dto.CreateOfferRequest;
import com.sakan.offer.dto.OfferResponse;
import com.sakan.offer.domain.OfferStatus;
import com.sakan.offer.service.OfferService;
import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class OfferControllerTest {

    private static final AuthenticatedUser BUYER =
            new AuthenticatedUser(7L, Set.of(AuthenticatedUser.BUYER_TENANT));
    private static final String VALID_BODY = """
            {
              "propertyId": 10,
              "amount": 125000.00,
              "currency": "EGP",
              "message": "Interested"
            }
            """;

    @Mock private OfferService offerService;
    @Mock private CurrentUserProvider currentUser;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new OfferController(offerService, currentUser))
                .setValidator(validator)
                .build();
    }

    @Test
    void createOffer_returns201AndLocation() throws Exception {
        when(currentUser.require()).thenReturn(BUYER);
        when(offerService.createOffer(any(CreateOfferRequest.class), eq(BUYER))).thenReturn(response());

        mvc.perform(post("/api/offers").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/offers/42"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.buyerId").value(7))
                .andExpect(jsonPath("$.currency").value("EGP"));
    }

    @Test
    void createOffer_rejectsNonPositiveAmountBeforeCallingService() throws Exception {
        mvc.perform(post("/api/offers").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY.replace("125000.00", "0")))
                .andExpect(status().isBadRequest());

        verify(offerService, never()).createOffer(any(), any());
    }

    @Test
    void createOffer_rejectsMissingCurrencyBeforeCallingService() throws Exception {
        mvc.perform(post("/api/offers").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY.replace("\"currency\": \"EGP\",", "")))
                .andExpect(status().isBadRequest());

        verify(offerService, never()).createOffer(any(), any());
    }

    private static OfferResponse response() {
        Instant now = Instant.parse("2026-11-29T10:00:00Z");
        return new OfferResponse(42L, 10L, 7L, new BigDecimal("125000.00"), Currency.EGP,
                "Interested", OfferStatus.PENDING, now.plusSeconds(604800), now, now);
    }
}
