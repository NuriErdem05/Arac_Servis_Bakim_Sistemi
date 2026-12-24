package com.nurierdem.vehicle_service.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nurierdem.vehicle_service.enums.FuelType;

import java.time.LocalDate;

public record VehicleResponse(
        Long id,
        Long ownerId,
        String plate,
        String brand,
        String model,
        Integer modelYear,
        FuelType fuelType,
        String engineInfo,
        Integer currentMileage,
        @JsonInclude(JsonInclude.Include.NON_NULL) LocalDate mileageUpdatedOn,
        @JsonInclude(JsonInclude.Include.NON_NULL) Owner owner,
        @JsonInclude(JsonInclude.Include.NON_NULL) String registrationNumber,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean canViewHistory,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean canCreateAppointment
) {
    public record Owner(String fullName, String accountNumber) {}
}
