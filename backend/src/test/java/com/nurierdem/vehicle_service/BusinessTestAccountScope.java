package com.nurierdem.vehicle_service;

import com.nurierdem.vehicle_service.dto.AuthResponse.UserInfo;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.security.AccountAccess;
import com.nurierdem.vehicle_service.security.AccountPrincipal;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
class BusinessTestAccountScope {
    @Bean
    @Primary
    AccountAccess businessTestAccountAccess() {
        return new AccountAccess() {
            @Override
            public AccountPrincipal current() {
                return new AccountPrincipal(new UserInfo(0L, "1000", "Test Yönetici", "admin@example.test",
                        UserRole.ADMIN, false, true), 0);
            }

            @Override public void requireSelf(Long id) { }
            @Override public void requireSelfOrAdmin(Long id) { }
        };
    }
}
