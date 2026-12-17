package com.tayyar.auth;

import com.tayyar.user.UserRepository;

import jakarta.servlet.DispatcherType;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.*;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfigurationSource;

import java.time.Clock;
import java.util.*;

@Configuration
@EnableMethodSecurity
@EnableScheduling
@EnableConfigurationProperties(IdentityProperties.class)
public class IdentitySecurityConfiguration {
    @Bean
    Clock identityClock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder(
                "bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
    }

    @Bean
    CsrfTokenRepository csrfRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SecurityContextRepository securityContexts() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(CsrfTokenRepository csrf) {
        return new CompositeSessionAuthenticationStrategy(
                List.of(
                        new ChangeSessionIdAuthenticationStrategy(),
                        new CsrfAuthenticationStrategy(csrf)));
    }

    @Bean
    SecurityFilterChain identitySecurity(
            HttpSecurity http,
            UserRepository users,
            IdentityProperties properties,
            Clock clock,
            SecurityErrorWriter errors,
            SecurityContextRepository contexts,
            CsrfTokenRepository csrf,
            Environment environment,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors)
            throws Exception {
        http.securityContext(
                        context ->
                                context.securityContextRepository(contexts)
                                        .requireExplicitSave(true))
                .csrf(config -> config.csrfTokenRepository(csrf))
                .cors(config -> config.configurationSource(cors))
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(policy -> policy.policy(ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .preload(true)))
                .requestCache(cache -> cache.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(
                        rules ->
                                rules.dispatcherTypeMatchers(DispatcherType.ERROR)
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/actuator/health/liveness",
                                                "/actuator/health/readiness")
                                        .permitAll()
                                        .requestMatchers("/actuator/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/health",
                                                "/api/v1/discovery/**",
                                                "/api/v1/auth/csrf")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/auth/registrations",
                                                "/api/v1/auth/session")
                                        .permitAll()
                                        .requestMatchers("/api/v1/users/me/addresses/**")
                                        .hasRole("CUSTOMER")
                                        .requestMatchers("/api/v1/cart", "/api/v1/cart/**")
                                        .hasRole("CUSTOMER")
                                        .requestMatchers("/api/v1/checkout", "/api/v1/checkout/quote")
                                        .hasRole("CUSTOMER")
                                        .requestMatchers("/api/v1/orders/**")
                                        .hasRole("CUSTOMER")
                                        .requestMatchers("/api/v1/favorites/**")
                                        .hasRole("CUSTOMER")
                                        .requestMatchers("/api/v1/admin/reviews/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers("/api/v1/restaurant-orders/**")
                                        .hasAnyRole("RESTAURANT_OWNER", "RESTAURANT_STAFF")
                                        .requestMatchers("/api/v1/restaurant-operations/**")
                                        .hasAnyRole("RESTAURANT_OWNER", "RESTAURANT_STAFF")
                                        .requestMatchers(
                                                "/api/v1/admin/drivers/**",
                                                "/api/v1/admin/delivery-assignments/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers("/api/v1/driver/**")
                                        .hasRole("DRIVER")
                                        .requestMatchers(
                                                "/api/v1/admin/cities/**",
                                                "/api/v1/admin/delivery-zones/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers(HttpMethod.GET, "/api/v1/geography/**")
                                        .hasAnyRole("CUSTOMER", "RESTAURANT_OWNER", "ADMIN")
                                        .requestMatchers(
                                                HttpMethod.GET, "/api/v1/branches/*/serviceability")
                                        .hasRole("CUSTOMER")
                                        .requestMatchers(HttpMethod.GET, "/api/v1/users/me")
                                        .authenticated()
                                        .requestMatchers("/api/v1/admin-mfa/**")
                                        .authenticated()
                                        .requestMatchers(HttpMethod.POST, "/api/v1/staff-invitations/acceptance")
                                        .authenticated()
                                        .requestMatchers("/api/v1/notifications/**")
                                        .authenticated()
                                        .requestMatchers("/api/v1/admin/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers(
                                                "/api/v1/admin/restaurant-applications/**",
                                                "/api/v1/admin/restaurants/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers("/api/v1/restaurant-applications/**")
                                        .hasAnyRole("CUSTOMER", "ADMIN")
                                        .requestMatchers("/api/v1/restaurants/**")
                                        .hasAnyRole("RESTAURANT_OWNER", "ADMIN")
                                        .anyRequest()
                                        .denyAll())
                .exceptionHandling(
                        errorsConfig ->
                                errorsConfig
                                        .authenticationEntryPoint(
                                                (request, response, error) ->
                                                        errors.write(
                                                                request,
                                                                response,
                                                                401,
                                                                "AUTHENTICATION_REQUIRED",
                                                                "Authentication is required"))
                                        .accessDeniedHandler(
                                                (request, response, error) ->
                                                        errors.write(
                                                                request,
                                                                response,
                                                                403,
                                                                error instanceof CsrfException
                                                                        ? "CSRF_INVALID"
                                                                        : "ACCESS_DENIED",
                                                                error instanceof CsrfException
                                                                        ? "CSRF token is missing or"
                                                                                + " invalid"
                                                                        : "Access denied")))
                .logout(
                        logout ->
                                logout.logoutRequestMatcher(
                                                PathPatternRequestMatcher.withDefaults()
                                                        .matcher(
                                                                HttpMethod.DELETE,
                                                                "/api/v1/auth/session"))
                                        .invalidateHttpSession(true)
                                        .clearAuthentication(true)
                                        .deleteCookies("SESSION")
                                        .logoutSuccessHandler(
                                                (request, response, auth) ->
                                                        response.setStatus(204)))
                .addFilterAfter(
                        new SessionValidityFilter(users, properties, clock, errors,
                                environment.matchesProfiles("production", "admin-mfa")),
                        SecurityContextHolderFilter.class);
        return http.build();
    }
}
