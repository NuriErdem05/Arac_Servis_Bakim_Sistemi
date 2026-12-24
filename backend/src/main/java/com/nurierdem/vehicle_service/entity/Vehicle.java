package com.nurierdem.vehicle_service.entity;

import com.nurierdem.vehicle_service.enums.FuelType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Column(name = "reported_mileage")
    private Integer reportedMileage;

    @Column(name = "reported_mileage_date")
    private LocalDate reportedMileageDate;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registered_by_staff_id")
    private User registeredByStaff;

    @Column(name = "registration_number", length = 32)
    private String registrationNumber;

    @Column(nullable = false, unique = true, length = 20)
    private String plate;

    @Column(nullable = false, length = 100)
    private String brand;

    @Column(nullable = false, length = 100)
    private String model;

    @Column(name = "model_year", nullable = false)
    private Integer modelYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "fuel_type", nullable = false, length = 20)
    private FuelType fuelType;

    @Column(name = "engine_info", length = 150)
    private String engineInfo;

    @Column(name = "current_mileage", nullable = false)
    private Integer currentMileage;

    @Column(nullable = false)
    private boolean archived = false;

    public Vehicle(){}
}
