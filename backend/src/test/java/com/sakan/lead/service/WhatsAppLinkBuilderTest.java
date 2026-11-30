package com.sakan.lead.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.sakan.support.tags.UnitTest;

@UnitTest
class WhatsAppLinkBuilderTest {

    private final WhatsAppLinkBuilder builder = new WhatsAppLinkBuilder();

    @Test
    void buildsWaMeUrlAndEncodesArabicListingTitle() {
        String url = builder.build("+201001234567", "شقة في القاهرة");
        URI uri = URI.create(url);

        assertThat(uri.getScheme()).isEqualTo("https");
        assertThat(uri.getHost()).isEqualTo("wa.me");
        assertThat(uri.getPath()).isEqualTo("/201001234567");
        assertThat(URLDecoder.decode(uri.getRawQuery().substring("text=".length()), StandardCharsets.UTF_8))
                .contains("شقة في القاهرة");
    }

    @Test
    void rejectsPhoneNumbersThatAreNotE164() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> builder.build("01001234567", "Listing"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
