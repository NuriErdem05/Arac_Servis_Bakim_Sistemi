package com.nurierdem.vehicle_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CloseAccountRequest(
        @NotBlank(message = "Mevcut şifre zorunludur.")
        @Size(max = 72, message = "Mevcut şifre en fazla 72 karakter olabilir.") String currentPassword
) {
}
