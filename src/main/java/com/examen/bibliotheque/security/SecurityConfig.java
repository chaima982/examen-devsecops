package com.examen.bibliotheque.security;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/**
 * Configuration de securite (OWASP A01 Broken Access Control, A07 Identification and Authentication Failures).
 *
 * <ul>
 *   <li>Lecture du catalogue : publique</li>
 *   <li>Emprunter / rendre : role USER ou ADMIN</li>
 *   <li>Ajouter / supprimer un livre : role ADMIN</li>
 *   <li>/actuator/health : public (health check Docker) ; /actuator/prometheus : MONITORING ou ADMIN ;
 *       autres endpoints actuator : ADMIN</li>
 *   <li>Toute autre URL : refusee (deny by default)</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(SecurityUsersProperties.class)
public class SecurityConfig {

    public static final String ADMIN = "ADMIN";
    public static final String USER = "USER";
    public static final String MONITORING = "MONITORING";

    private static final String LIVRES = "/api/livres";
    private static final String LIVRE = "/api/livres/*";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // API REST sans etat : l'authentification Basic est envoyee a chaque requete
                // (pas de cookie de session), il n'y a donc pas de risque CSRF.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", LIVRES, LIVRE).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/prometheus").hasAnyRole(MONITORING, ADMIN)
                        .requestMatchers("/actuator/**").hasRole(ADMIN)
                        .requestMatchers(HttpMethod.POST, LIVRE + "/emprunter", LIVRE + "/rendre")
                        .hasAnyRole(USER, ADMIN)
                        .requestMatchers(HttpMethod.POST, LIVRES).hasRole(ADMIN)
                        .requestMatchers(HttpMethod.DELETE, LIVRE).hasRole(ADMIN)
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults())
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"))
                        .frameOptions(f -> f.deny())
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000))
                        .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER)));
        return http.build();
    }

    /** Mots de passe hashes avec BCrypt (prefixe {bcrypt}). */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** Comptes charges depuis les variables d'environnement, jamais depuis le code. */
    @Bean
    public UserDetailsService userDetailsService(SecurityUsersProperties props, PasswordEncoder encoder) {
        return new InMemoryUserDetailsManager(
                compte(props.admin(), encoder, ADMIN),
                compte(props.user(), encoder, USER),
                compte(props.monitoring(), encoder, MONITORING));
    }

    private static UserDetails compte(SecurityUsersProperties.Compte c, PasswordEncoder encoder, String role) {
        return User.withUsername(c.username())
                .password(encoder.encode(c.password()))
                .roles(role)
                .build();
    }
}
