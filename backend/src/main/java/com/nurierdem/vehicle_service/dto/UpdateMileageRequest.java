package com.nurierdem.vehicle_service.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record UpdateMileageRequest(
        @NotNull(message = "Kilometre girin.")
        @PositiveOrZero(message = "Kilometre negatif olamaz.")
        @Digits(integer = 10, fraction = 0, message = "Kilometreyi tam sayı olarak girin.")
        @Max(value = Integer.MAX_VALUE, message = "Kilometre değeri çok büyük.")
        BigDecimal currentMileage
) {}
