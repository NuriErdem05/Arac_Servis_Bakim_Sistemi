package com.nurierdem.vehicle_service.dto;

import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateAppointmentStatusRequest(
        @NotNull(message = "Randevu durumu zorunludur.")
        AppointmentStatus status,
        @Positive(message = "Geçerli bir personel seçin.")
        Long staffId
) {
    public UpdateAppointmentStatusRequest(AppointmentStatus status) {
        this(status, null);
    }
}
