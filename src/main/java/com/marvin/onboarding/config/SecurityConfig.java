package com.marvin.onboarding.config;

import com.marvin.onboarding.repository.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final UserRepository userRepository;

    public SecurityConfig(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return username -> userRepository.findByUsername(username)
                .map(user -> org.springframework.security.core.userdetails.User
                        .withUsername(user.getUsername())
                        .password(user.getPassword())
                        .authorities(user.getRole())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException(
                        "User not found: " + username));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth

                        // ── Public — frontend static files ─────────────────────────
                        .requestMatchers("/", "/index.html", "/login.html",
                                "/static/**", "/*.js", "/*.css", "/*.ico")
                        .permitAll()

                        // ── Public — signup ─────────────────────────────────────────
                        .requestMatchers("/auth/**").permitAll()

                        // ── Public — chat ───────────────────────────────────────────
                        .requestMatchers("/chat/**").permitAll()

                        // ── Public — secure visual RAG image streaming ──────────────
                        .requestMatchers("/api/images/**").permitAll()

                        // ── ADMIN only — admin panel ────────────────────────────────
                        .requestMatchers("/admin/**").hasAuthority("ADMIN")

                        // ── ADMIN only — document ingestion API ────────────────────
                        .requestMatchers("/api/documents/**").hasAuthority("ADMIN")

                        // ── Everything else — must be authenticated ─────────────────
                        .anyRequest().authenticated()
                )
                .httpBasic(basic -> {})
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(401);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"error\": \"Unauthorized\"}");
                        })
                );

        return http.build();
    }
}
