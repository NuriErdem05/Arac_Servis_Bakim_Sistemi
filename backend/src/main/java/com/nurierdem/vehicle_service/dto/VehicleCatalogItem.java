package com.nurierdem.vehicle_service.dto;

import com.nurierdem.vehicle_service.enums.FuelType;

public record VehicleCatalogItem(
        Long id,
        String plate,
        String brand,
        String model,
        Integer modelYear,
        boolean own,
        boolean canViewDetails,
        Integer currentMileage,
        String ownerName,
        FuelType fuelType
) {}
