package com.marvin.onboarding_backend.config;

import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * DataSeeder runs once on every app startup.
 * Creates the default ADMIN user if they don't already exist in the DB.
 *
 * Safe to run multiple times — checks before creating.
 *
 * File location: config/DataSeeder.java
 */
@Configuration
public class DataSeeder {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository,
                      BCryptPasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @PostConstruct
    public void seed() {

        // ── Create ADMIN user if not exists ──────────────────────
        if (userRepository.findByUsername("admin").isEmpty()) {
            String hashedPassword = passwordEncoder.encode("admin123");
            User admin = new User("admin", hashedPassword, "ADMIN");
            userRepository.save(admin);
            System.out.println("✅ Admin user created — username: admin | password: admin123");
        } else {
            System.out.println("✅ Admin user already exists — skipping creation");
        }
    }
}