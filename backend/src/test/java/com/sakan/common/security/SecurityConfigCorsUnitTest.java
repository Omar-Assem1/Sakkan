package com.sakan.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.sakan.support.tags.RegressionTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

@RegressionTest
class SecurityConfigCorsUnitTest {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    void parsesCommaSeparatedOriginsTrimsWhitespaceAndRemovesDuplicates() {
        var source = securityConfig.corsConfigurationSource(
                " http://allowed.example, ,https://second.example,http://allowed.example ");
        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/properties"));

        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins()).containsExactly("http://allowed.example", "https://second.example");
    }

    @Test
    void rejectsEmptyAndWildcardOriginLists() {
        assertThatIllegalArgumentException().isThrownBy(() -> securityConfig.corsConfigurationSource(" , "));
        assertThatIllegalArgumentException().isThrownBy(() -> securityConfig.corsConfigurationSource("*"));
    }
}
