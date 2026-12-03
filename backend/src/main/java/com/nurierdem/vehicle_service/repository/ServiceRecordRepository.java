package com.nurierdem.vehicle_service.repository;

import com.nurierdem.vehicle_service.entity.ServiceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.time.LocalDate;
import java.util.Optional;

public interface ServiceRecordRepository extends JpaRepository<ServiceRecord, Long> {
    List<ServiceRecord> findAllByOrderByServiceDateDescIdDesc();

    List<ServiceRecord>findAllByVehicle_IdOrderByServiceDateDescIdDesc(Long vehicleId);

    @Query(value = """
            select * from service_records
            where vehicle_id = :vehicleId
              and service_type = 'MAINTENANCE'
              and periodic_maintenance is not false
            order by service_date desc, mileage desc, id desc
            limit 1
            """, nativeQuery = true)
    Optional<ServiceRecord> findLatestPeriodicMaintenance(Long vehicleId);

    boolean existsByAppointment_Id(Long appointmentId);

    boolean existsByVehicle_IdAndServiceDateBeforeAndMileageGreaterThan(
            Long vehicleId, LocalDate serviceDate, Integer mileage);

    boolean existsByVehicle_IdAndServiceDateAfterAndMileageLessThan(
            Long vehicleId, LocalDate serviceDate, Integer mileage);
}
