package com.marvin.onboarding_backend.config;

import com.marvin.onboarding_backend.repository.UserRepository;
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

    // ✅ BCrypt encoder bean — used everywhere for hashing & verification
    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // ✅ Load user from DB for Spring Security authentication
    @Bean
    public UserDetailsService userDetailsService() {
        return username -> userRepository.findByUsername(username)
                .map(user -> {
                    System.out.println("🔐 Loading user: " + user.getUsername()
                            + " | role in DB: " + user.getRole());

                    var springUser = org.springframework.security.core.userdetails.User
                            .withUsername(user.getUsername())
                            .password(user.getPassword())
                            .authorities(user.getRole())
                            .build();

                    System.out.println("🔐 Authorities assigned: " + springUser.getAuthorities());
                    return springUser;
                })
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Disable CSRF for REST APIs (stateless)
                .csrf(csrf -> csrf.disable())

                // Stateless session — no server-side session storage
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth
                        // ✅ Public — frontend static files
                        .requestMatchers("/", "/index.html", "/login.html", "/static/**",
                                "/*.js", "/*.css", "/*.ico").permitAll()

                        // ✅ Public — auth endpoints
                        .requestMatchers("/auth/**").permitAll()

                        // ✅ Public — chat endpoint (user identity handled inside ChatService)
                        .requestMatchers("/chat/**").permitAll()

                        // 🔒 Admin only
                        .requestMatchers("/admin/**").hasAuthority("ADMIN")

                        // 🔒 Everything else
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
