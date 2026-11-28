package com.examen.bibliotheque;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests de securite : 401 sans authentification, 403 sans les droits,
 * et presence des en-tetes de securite HTTP.
 */
class SecurityTest extends AbstractSecuredTest {

    private static final String LIVRE_JSON = "{\"titre\":\"Candide\",\"auteur\":\"Voltaire\",\"annee\":1759}";

    @Autowired
    private MockMvc mvc;

    @Nested
    class SansAuthentification {

        @Test
        void lectureDuCataloguePublique() throws Exception {
            mvc.perform(get("/api/livres")).andExpect(status().isOk());
            mvc.perform(get("/api/livres/1")).andExpect(status().isOk());
        }

        @Test
        void healthCheckPublic() throws Exception {
            mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        }

        @Test
        void ajouterRetourne401() throws Exception {
            mvc.perform(post("/api/livres").contentType(MediaType.APPLICATION_JSON).content(LIVRE_JSON))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", containsString("Basic")));
        }

        @Test
        void supprimerRetourne401() throws Exception {
            mvc.perform(delete("/api/livres/1")).andExpect(status().isUnauthorized());
        }

        @Test
        void emprunterRetourne401() throws Exception {
            mvc.perform(post("/api/livres/1/emprunter")).andExpect(status().isUnauthorized());
        }

        @Test
        void metriquesRetournent401() throws Exception {
            mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        }

        @Test
        void urlInconnueRefusee() throws Exception {
            mvc.perform(get("/api/admin")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class MauvaisIdentifiants {

        @Test
        void mauvaisMotDePasseRetourne401() throws Exception {
            mvc.perform(delete("/api/livres/1").with(httpBasic(ADMIN, "mauvais-mot-de-passe")))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void utilisateurInconnuRetourne401() throws Exception {
            mvc.perform(delete("/api/livres/1").with(httpBasic("pirate", ADMIN_PASSWORD)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class SansLesDroits {

        @Test
        void lecteurNePeutPasAjouter() throws Exception {
            mvc.perform(post("/api/livres").with(lecteur())
                            .contentType(MediaType.APPLICATION_JSON).content(LIVRE_JSON))
                    .andExpect(status().isForbidden());
        }

        @Test
        void lecteurNePeutPasSupprimer() throws Exception {
            mvc.perform(delete("/api/livres/1").with(lecteur())).andExpect(status().isForbidden());
        }

        @Test
        void lecteurNePeutPasLireLesMetriques() throws Exception {
            mvc.perform(get("/actuator/prometheus").with(lecteur())).andExpect(status().isForbidden());
        }

        @Test
        void comptePrometheusNePeutPasModifier() throws Exception {
            mvc.perform(delete("/api/livres/1").with(prometheus())).andExpect(status().isForbidden());
            mvc.perform(post("/api/livres/1/emprunter").with(prometheus())).andExpect(status().isForbidden());
        }
    }

    @Nested
    class AvecLesDroits {

        @Test
        void adminPeutAjouter() throws Exception {
            mvc.perform(post("/api/livres").with(admin())
                            .contentType(MediaType.APPLICATION_JSON).content(LIVRE_JSON))
                    .andExpect(status().isCreated());
        }

        @Test
        void prometheusPeutLireLesMetriques() throws Exception {
            mvc.perform(get("/actuator/prometheus").with(prometheus())).andExpect(status().isOk());
        }
    }

    @Nested
    class EnTetesDeSecurite {

        @Test
        void enTetesPresents() throws Exception {
            mvc.perform(get("/api/livres"))
                    .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                    .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"))
                    .andExpect(header().string("Cache-Control", containsString("no-store")));
        }

        @Test
        void hstsEnvoyeEnHttps() throws Exception {
            // HSTS n'est envoye que sur une connexion HTTPS (comportement normal du navigateur/standard)
            mvc.perform(get("/api/livres").secure(true))
                    .andExpect(header().string("Strict-Transport-Security",
                            "max-age=31536000 ; includeSubDomains"));
        }
    }
}
