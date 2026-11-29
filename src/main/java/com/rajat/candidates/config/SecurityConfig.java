package com.rajat.candidates.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * HTTP Basic authentication with two roles:
 * <ul>
 *   <li>VIEWER: can read and search candidates</li>
 *   <li>ADMIN: can also create, update and delete</li>
 * </ul>
 * Anything not listed below is denied by default.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(SecurityUsersProperties.class)
public class SecurityConfig {

    private static final String CANDIDATES = "/api/v1/candidates/**";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        SecurityErrorHandler errorHandler = new SecurityErrorHandler();
        http
                // The API is stateless and authenticates with the Authorization header, not cookies,
                // so there is no session for a CSRF attack to ride on.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs/**", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, CANDIDATES).hasAnyRole("VIEWER", "ADMIN")
                        .requestMatchers(CANDIDATES).hasRole("ADMIN")
                        .anyRequest().denyAll())
                .httpBasic(basic -> basic.authenticationEntryPoint(errorHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(errorHandler)
                        .accessDeniedHandler(errorHandler));
        return http.build();
    }

    @Bean
    public UserDetailsService userDetailsService(SecurityUsersProperties users, PasswordEncoder passwordEncoder) {
        return new InMemoryUserDetailsManager(
                User.withUsername(users.admin().username())
                        .password(passwordEncoder.encode(users.admin().password()))
                        .roles("ADMIN")
                        .build(),
                User.withUsername(users.viewer().username())
                        .password(passwordEncoder.encode(users.viewer().password()))
                        .roles("VIEWER")
                        .build());
    }

    /** BCrypt by default: passwords are only kept as salted hashes in memory. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
