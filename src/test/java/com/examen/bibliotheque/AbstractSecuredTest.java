package com.examen.bibliotheque;

import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

/**
 * Base des tests d'integration : les mots de passe sont generes aleatoirement a chaque execution,
 * aucun secret n'est stocke dans le depot (Gitleaks reste propre).
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability
abstract class AbstractSecuredTest {

    static final String ADMIN = "admin";
    static final String LECTEUR = "lecteur";
    static final String PROMETHEUS = "prometheus";

    static final String ADMIN_PASSWORD = UUID.randomUUID().toString();
    static final String LECTEUR_PASSWORD = UUID.randomUUID().toString();
    static final String PROMETHEUS_PASSWORD = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void comptes(DynamicPropertyRegistry registry) {
        registry.add("app.security.admin.username", () -> ADMIN);
        registry.add("app.security.admin.password", () -> ADMIN_PASSWORD);
        registry.add("app.security.user.username", () -> LECTEUR);
        registry.add("app.security.user.password", () -> LECTEUR_PASSWORD);
        registry.add("app.security.monitoring.username", () -> PROMETHEUS);
        registry.add("app.security.monitoring.password", () -> PROMETHEUS_PASSWORD);
    }

    static RequestPostProcessor admin() {
        return httpBasic(ADMIN, ADMIN_PASSWORD);
    }

    static RequestPostProcessor lecteur() {
        return httpBasic(LECTEUR, LECTEUR_PASSWORD);
    }

    static RequestPostProcessor prometheus() {
        return httpBasic(PROMETHEUS, PROMETHEUS_PASSWORD);
    }
}
