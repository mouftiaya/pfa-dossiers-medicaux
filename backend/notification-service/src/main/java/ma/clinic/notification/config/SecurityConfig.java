package ma.clinic.notification.config;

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
                        // Internal endpoints: protected by the X-Internal-Key header, checked in the controller
                        .requestMatchers("/internal/**").permitAll()
                        // Only assistants record actions on an alert
                        .requestMatchers(HttpMethod.POST, "/api/alerts/*/actions").hasRole("ASSISTANT")
                        // Only assistants delete alerts
                        .requestMatchers(HttpMethod.DELETE, "/api/alerts/*").hasRole("ASSISTANT")
                        // Only assistants prepare and send the e-mail to the patient
                        .requestMatchers(HttpMethod.GET, "/api/alerts/*/email-draft").hasRole("ASSISTANT")
                        .requestMatchers(HttpMethod.POST, "/api/alerts/*/send-email").hasRole("ASSISTANT")
                        // Doctors and assistants mark alerts as read / unread
                        .requestMatchers(HttpMethod.PATCH, "/api/alerts/*/read", "/api/alerts/*/unread").hasAnyRole("DOCTOR", "ASSISTANT")
                        .requestMatchers(HttpMethod.POST, "/api/alerts/read-all").hasAnyRole("DOCTOR", "ASSISTANT")
                        // Doctors and assistants can read alerts
                        .requestMatchers(HttpMethod.GET, "/api/alerts/**").hasAnyRole("DOCTOR", "ASSISTANT")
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
