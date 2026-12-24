package com.nurierdem.vehicle_service.config;

import com.nurierdem.vehicle_service.security.AccountJwtAuthenticationConverter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, AccountJwtAuthenticationConverter accounts,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        AuthenticationEntryPoint unauthorized = (request, response, failure) ->
                errors.resolveException(request, response, null, failure);
        AccessDeniedHandler forbidden = (request, response, failure) ->
                errors.resolveException(request, response, null, failure);
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(routes -> routes
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/auth/change-password").hasRole("PASSWORD_CHANGE")
                        .requestMatchers(HttpMethod.POST, "/api/auth/profile/password").hasAnyRole("ADMIN", "STAFF", "USER")
                        .requestMatchers(HttpMethod.POST, "/api/auth/close-account").hasRole("USER")
                        .requestMatchers(HttpMethod.GET, "/api/vehicles", "/api/vehicles/",
                                "/api/vehicles/{id:[0-9]+}", "/api/vehicles/{id:[0-9]+}/")
                                .hasAnyRole("ADMIN", "STAFF", "USER")
                        .requestMatchers(HttpMethod.GET, "/api/vehicles/service", "/api/vehicles/service/",
                                "/api/vehicles/service/lookup", "/api/vehicles/service/{id:[0-9]+}",
                                "/api/vehicles/service/{id:[0-9]+}/", "/api/appointments/service/**")
                                .hasAnyRole("ADMIN", "STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/vehicles/service/catalog",
                                "/api/vehicles/service/catalog/{id:[0-9]+}").hasRole("STAFF")
                        .requestMatchers(HttpMethod.DELETE, "/api/vehicles/{id:[0-9]+}", "/api/appointments/{id:[0-9]+}")
                                .hasAnyRole("ADMIN", "STAFF", "USER")
                        .requestMatchers(HttpMethod.PUT, "/api/appointments/{id}/staff").hasAnyRole("ADMIN", "STAFF")
                        .requestMatchers(HttpMethod.PUT, "/api/appointments/{id}/status",
                                "/api/appointments/{id}/time").hasAnyRole("ADMIN", "STAFF", "USER")
                        .requestMatchers("/api/service-records/service/{id}").hasAnyRole("ADMIN", "STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/service-records/service").hasAnyRole("ADMIN", "STAFF")
                        .requestMatchers("/api/users", "/api/users/**",
                                "/api/vehicles/service/**",
                                "/api/service-records/service",
                                "/api/vehicles/{id}/service-records/service").hasRole("ADMIN")
                        .requestMatchers("/api/appointments/assigned",
                                "/api/service-records",
                                "/api/vehicles/{id}/service-records/assigned").hasRole("STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/appointment-calendar/available").hasAnyRole("ADMIN", "STAFF", "USER")
                        .requestMatchers("/api/appointment-calendar/**").hasAnyRole("ADMIN", "STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/vehicles/owners").hasAnyRole("ADMIN", "STAFF")
                        .requestMatchers(HttpMethod.PUT, "/api/vehicles/{id:[0-9]+}/mileage")
                                .hasAnyRole("ADMIN", "STAFF", "USER")
                        .requestMatchers(HttpMethod.POST, "/api/vehicles").hasAnyRole("ADMIN", "STAFF", "USER")
                        .requestMatchers(HttpMethod.POST, "/api/appointments").hasAnyRole("USER", "STAFF", "ADMIN")
                        .requestMatchers("/api/vehicles/**", "/api/appointments/**").hasRole("USER")
                        .anyRequest().denyAll())
                .exceptionHandling(errorsConfig -> errorsConfig
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .oauth2ResourceServer(server -> server
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(accounts)))
                .build();
    }
}
