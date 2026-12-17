package com.pharmashiled.pharmashiled.config;

import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
@ConditionalOnProperty(
        prefix = "pharmashield.auth.bootstrap-admin",
        name = "enabled",
        havingValue = "true"
)
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final String fullName;
    private final String email;
    private final String username;
    private final String password;

    public AdminBootstrapRunner(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            @Value("${pharmashield.auth.bootstrap-admin.full-name}") String fullName,
            @Value("${pharmashield.auth.bootstrap-admin.email}") String email,
            @Value("${pharmashield.auth.bootstrap-admin.username}") String username,
            @Value("${pharmashield.auth.bootstrap-admin.password}") String password
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.fullName = fullName;
        this.email = email;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (appUserRepository.countByRole(AppRole.ADMIN) > 0) {
            LOGGER.info("Administrator bootstrap skipped because an administrator already exists.");
            return;
        }
        if (fullName.isBlank() || email.isBlank() || username.isBlank() || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(
                    "Admin bootstrap is enabled but its environment values are incomplete or invalid."
            );
        }

        AppUser admin = new AppUser(
                fullName.trim(),
                email.trim().toLowerCase(Locale.ROOT),
                username.trim().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(password),
                AppRole.ADMIN
        );
        appUserRepository.saveAndFlush(admin);
        LOGGER.info("Initial administrator account created from environment configuration.");
    }
}
