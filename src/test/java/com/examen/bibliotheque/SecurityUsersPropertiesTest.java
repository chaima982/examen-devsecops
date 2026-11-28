package com.examen.bibliotheque;

import com.examen.bibliotheque.security.SecurityUsersProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** L'application doit refuser de demarrer si un mot de passe manque ou est trop court (fail fast). */
class SecurityUsersPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(SecurityUsersProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                    "app.security.admin.username=admin",
                    "app.security.user.username=lecteur",
                    "app.security.monitoring.username=prometheus");

    @Test
    void demarreAvecDesMotsDePasseValides() {
        runner.withPropertyValues(
                        "app.security.admin.password=" + "a".repeat(12),
                        "app.security.user.password=" + "b".repeat(12),
                        "app.security.monitoring.password=" + "c".repeat(12))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(SecurityUsersProperties.class).admin().toString())
                            .doesNotContain("aaaa");
                });
    }

    @Test
    void refuseDeDemarrerSansMotDePasse() {
        runner.withPropertyValues(
                        "app.security.admin.password=",
                        "app.security.user.password=" + "b".repeat(12),
                        "app.security.monitoring.password=" + "c".repeat(12))
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void refuseUnMotDePasseTropCourt() {
        runner.withPropertyValues(
                        "app.security.admin.password=court",
                        "app.security.user.password=" + "b".repeat(12),
                        "app.security.monitoring.password=" + "c".repeat(12))
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}
