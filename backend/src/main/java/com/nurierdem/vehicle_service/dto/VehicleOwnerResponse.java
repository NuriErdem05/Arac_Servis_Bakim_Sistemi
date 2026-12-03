package com.nurierdem.vehicle_service.dto;

import com.nurierdem.vehicle_service.entity.User;
import com.nurierdem.vehicle_service.enums.UserRole;

public record VehicleOwnerResponse(Long id, String accountNumber, String fullName, String email, UserRole role) {
    public static VehicleOwnerResponse from(User user) {
        return new VehicleOwnerResponse(user.getId(), user.getAccountNumber(), user.getFullName(), user.getEmail(), user.getRole());
    }
}
