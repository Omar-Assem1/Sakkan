package com.sakan.common.security;
import com.sakan.auth.security.GoogleOAuthFailureHandler;
import com.sakan.auth.security.GoogleOAuthSuccessHandler;
import com.sakan.common.config.AdminSeedProperties;
import com.sakan.common.config.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({JwtProperties.class, AdminSeedProperties.class})
// TODO(SKN-18): added by M3 for SCRUM-94 so @PreAuthorize on ViewingSlotController is enforced.
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   RestAuthenticationEntryPoint entryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler,
                                                   JwtAuthenticationConverter jwtAuthenticationConverter,
                                                   CorsConfigurationSource corsConfigurationSource,
                                                   GoogleOAuthSuccessHandler googleOAuthSuccessHandler,
                                                   GoogleOAuthFailureHandler googleOAuthFailureHandler) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(entryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            .authorizeHttpRequests(auth -> auth
                // --- public ---
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/admin/login").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/google/exchange", "/api/auth/google/complete").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/leads").permitAll()
                .requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/property-images/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/locations/governorates", "/api/locations/cities",
                        "/api/locations/districts", "/api/locations/compounds").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/info").permitAll()

                // --- role rules, checked before body validation so wrong roles get 403, not 400 ---
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/properties/mine").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.POST, "/api/properties").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.PUT, "/api/properties/*").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.POST, "/api/properties/*/publish", "/api/properties/*/archive").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.POST, "/api/properties/*/slots").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.DELETE, "/api/properties/*/slots/*").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.POST, "/api/properties/*/images").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.PUT, "/api/properties/*/images/order").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.DELETE, "/api/properties/*/images/*").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.POST, "/api/viewings").hasAnyRole("BUYER_TENANT", "OWNER", "AGENT")
                .requestMatchers(HttpMethod.GET, "/api/viewings/my").hasAnyRole("BUYER_TENANT", "OWNER", "AGENT")
                .requestMatchers(HttpMethod.PATCH, "/api/viewings/*/confirm", "/api/viewings/*/complete").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.PATCH, "/api/viewings/*/cancel").hasAnyRole("BUYER_TENANT", "OWNER", "AGENT")
                .requestMatchers(HttpMethod.POST, "/api/maintenance/tickets").hasRole("BUYER_TENANT")
                .requestMatchers(HttpMethod.GET, "/api/maintenance/staff").hasAnyRole("OWNER", "AGENT", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/maintenance/tickets", "/api/maintenance/tickets/*", "/api/maintenance/tickets/*/history")
                        .hasAnyRole("BUYER_TENANT", "OWNER", "AGENT", "MAINTENANCE_STAFF", "ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/maintenance/tickets/*/assign").hasAnyRole("OWNER", "AGENT", "ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/maintenance/tickets/*/start", "/api/maintenance/tickets/*/resolve").hasRole("MAINTENANCE_STAFF")
                .requestMatchers(HttpMethod.GET, "/api/leads").hasAnyRole("OWNER", "AGENT")
                .requestMatchers(HttpMethod.PATCH, "/api/leads/*/status").hasAnyRole("OWNER", "AGENT")

                // --- public reads: exact patterns instead of GET /api/properties/** ---
                .requestMatchers(HttpMethod.GET, "/api/properties", "/api/properties/*", "/api/properties/*/images").permitAll()
                // TODO(SCRUM-65): confirm with M3 that slot listing is public (GET /api/properties/*/slots)
                .requestMatchers(HttpMethod.GET, "/api/properties/*/slots").permitAll()

                .requestMatchers("/actuator/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                .authenticationEntryPoint(entryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            .oauth2Login(oauth -> oauth
                .successHandler(googleOAuthSuccessHandler)
                .failureHandler(googleOAuthFailureHandler));

        return http.build();
    }

    /** Exact origins are supplied as a comma-separated environment-backed allow-list. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:http://localhost:4200}") String configuredOrigins) {
        List<String> allowedOrigins = Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .distinct()
                .toList();
        if (allowedOrigins.isEmpty() || allowedOrigins.contains("*")) {
            throw new IllegalArgumentException("CORS_ALLOWED_ORIGINS must contain one or more exact origins");
        }

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Requested-With"));
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** HS256 only: tokens signed with any other algorithm or key are rejected. */
    @Bean
    public JwtDecoder jwtDecoder(JwtProperties properties) {
        byte[] key = properties.secret().getBytes(StandardCharsets.UTF_8);
        return NimbusJwtDecoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    /** roles claim becomes ROLE_<name>, which SecurityContextCurrentUserProvider strips again. */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
