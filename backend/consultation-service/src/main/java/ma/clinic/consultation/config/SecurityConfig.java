package ma.clinic.consultation.config;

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
                        // Clinical content, prescriptions, lab requests, validation, amendment and previews: doctor only
                        .requestMatchers("/api/consultations/*/clinical", "/api/consultations/*/prescription",
                                "/api/consultations/*/lab-request", "/api/consultations/*/validate",
                                "/api/consultations/*/amend", "/api/consultations/*/amendments",
                                "/api/consultations/*/documents/**").hasRole("DOCTOR")
                        // Measurements: the patient reads only his own summary; the history is for the doctor
                        .requestMatchers(HttpMethod.GET, "/api/observations/mine/summary").hasRole("PATIENT")
                        .requestMatchers("/api/observations/**", "/api/observations").hasRole("DOCTOR")
                        .requestMatchers("/api/consultations/*/observation").hasRole("DOCTOR")
                        // Laboratory catalogue: doctor/assistant read, administrator manages
                        .requestMatchers(HttpMethod.GET, "/api/lab-catalogue").hasAnyRole("DOCTOR", "ASSISTANT", "ADMIN")
                        .requestMatchers("/api/lab-catalogue/**").hasRole("ADMIN")
                        // Stored documents: access rule per document is checked again in the controller
                        .requestMatchers(HttpMethod.GET, "/api/documents/mine").hasRole("PATIENT")
                        .requestMatchers(HttpMethod.GET, "/api/documents/**", "/api/documents")
                        .hasAnyRole("DOCTOR", "ASSISTANT", "PATIENT")
                        // Doctors and assistants can read the visit history
                        .requestMatchers(HttpMethod.GET, "/api/consultations/**").hasAnyRole("DOCTOR", "ASSISTANT")
                        // Only the doctor records, edits or deletes a consultation (the diagnosis is his decision)
                        .requestMatchers("/api/consultations/**").hasRole("DOCTOR")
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
