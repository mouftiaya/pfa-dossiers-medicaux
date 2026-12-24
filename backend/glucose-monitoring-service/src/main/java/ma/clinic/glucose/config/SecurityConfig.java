package ma.clinic.glucose.config;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${jwt.secret}")
    private String secret;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Lets Spring return proper 400/404 error bodies instead of a masked 403
                        .requestMatchers("/error").permitAll()
                        // Service-to-service calls (ai-service): the controller checks the X-Internal-Key header
                        .requestMatchers("/internal/**").permitAll()
                        // Patients: only their own data (patientId always comes from the token)
                        .requestMatchers("/api/glucose/me/**").hasRole("PATIENT")
                        // Doctors: aggregated summary (no individual value) and targets
                        .requestMatchers("/api/glucose/patients/*/summary").hasRole("DOCTOR")
                        .requestMatchers("/api/glucose/patients/*/range-report").hasRole("DOCTOR")
                        .requestMatchers(HttpMethod.PUT, "/api/glucose/patients/*/target").hasRole("DOCTOR")
                        // Assistants may read the targets only, never the measurements
                        .requestMatchers(HttpMethod.GET, "/api/glucose/patients/*/target")
                                .hasAnyRole("DOCTOR", "ASSISTANT")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder() {
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    /** Turns the "role" claim of the token (e.g. DOCTOR) into the authority ROLE_DOCTOR. */
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
