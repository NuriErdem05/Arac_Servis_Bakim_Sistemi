package com.nurierdem.vehicle_service.repository;

import com.nurierdem.vehicle_service.entity.ServiceRecord;
import org.springframework.data.repository.query.Param;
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
    Optional<ServiceRecord> findLatestPeriodicMaintenance(@Param("vehicleId") Long vehicleId);

    @Query("""
            select max(r.serviceDate) from ServiceRecord r
            where r.vehicle.id = :vehicleId and r.mileage = :mileage
            """)
    Optional<LocalDate> latestMileageDate(@Param("vehicleId") Long vehicleId, @Param("mileage") int mileage);

    boolean existsByVehicle_Id(Long vehicleId);

    boolean existsByAppointment_Id(Long appointmentId);

    List<ServiceRecord> findAllByPerformedBy_IdOrderByServiceDateDescIdDesc(Long staffId);

    @Query("select coalesce(max(r.mileage), 0) from ServiceRecord r where r.vehicle.id = :vehicleId and r.id <> :excludedId")
    int maxMileage(Long vehicleId, Long excludedId);

    boolean existsByVehicle_IdAndIdNotAndServiceDateBeforeAndMileageGreaterThan(
            Long vehicleId, Long excludedId, LocalDate serviceDate, Integer mileage);

    boolean existsByVehicle_IdAndIdNotAndServiceDateAfterAndMileageLessThan(
            Long vehicleId, Long excludedId, LocalDate serviceDate, Integer mileage);
}
