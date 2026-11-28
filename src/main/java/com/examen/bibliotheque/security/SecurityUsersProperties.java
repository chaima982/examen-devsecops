package com.examen.bibliotheque.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Comptes de l'application, lus depuis app.security.* (alimentes par les variables
 * d'environnement APP_*_USERNAME / APP_*_PASSWORD).
 * L'application refuse de demarrer si un mot de passe manque ou fait moins de 12 caracteres.
 */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record SecurityUsersProperties(
        @NotNull @Valid Compte admin,
        @NotNull @Valid Compte user,
        @NotNull @Valid Compte monitoring) {

    public record Compte(
            @NotBlank String username,
            @NotBlank @Size(min = 12, message = "le mot de passe doit faire au moins 12 caracteres") String password) {

        /** Ne jamais afficher le mot de passe dans les logs. */
        @Override
        public String toString() {
            return "Compte[username=" + username + ", password=****]";
        }
    }
}
