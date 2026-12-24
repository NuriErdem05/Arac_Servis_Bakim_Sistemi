package com.nurierdem.vehicle_service.repository;

import com.nurierdem.vehicle_service.dto.VehicleCatalogItem;
import com.nurierdem.vehicle_service.entity.Vehicle;
import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle,Long> {
    @EntityGraph(attributePaths = "owner")
    List<Vehicle> findAllByArchivedFalseOrderByIdDesc();

    Optional<Vehicle> findByIdAndArchivedFalse(Long id);

    String STAFF_SCOPE = """
            v.archived = false and (
                v.owner.id = :staffId or v.registeredByStaff.id = :staffId or exists (
                    select a.id from Appointment a where a.vehicle = v
                        and a.assignedStaff.id = :staffId and a.status in :statuses
                )
            )
            """;

    @Query("select new com.nurierdem.vehicle_service.dto.VehicleCatalogItem("
            + "v.id, v.plate, v.brand, v.model, v.modelYear, "
            + "case when v.owner.id = :staffId then true else false end, "
            + "case when " + STAFF_SCOPE + " then true else false end, v.currentMileage, v.owner.fullName, v.fuelType) "
            + "from Vehicle v where v.archived = false order by v.id desc")
    List<VehicleCatalogItem> findStaffCatalog(@Param("staffId") Long staffId,
                                             @Param("statuses") List<AppointmentStatus> statuses);

    @Query("select v from Vehicle v join fetch v.owner where " + STAFF_SCOPE + " order by v.id desc")
    List<Vehicle> findVisibleToStaff(@Param("staffId") Long staffId,
                                     @Param("statuses") List<AppointmentStatus> statuses);

    @Query("select v from Vehicle v join fetch v.owner where v.id = :id and " + STAFF_SCOPE)
    Optional<Vehicle> findVisibleToStaffById(@Param("id") Long id, @Param("staffId") Long staffId,
                                             @Param("statuses") List<AppointmentStatus> statuses);

    List<Vehicle> findAllByOwner_IdAndArchivedFalseOrderByIdDesc(Long ownerId);

    Optional<Vehicle> findByIdAndOwner_IdAndArchivedFalse(Long id, Long ownerId);

    Optional<Vehicle> findByPlateAndArchivedFalse(String plate);

    boolean existsByPlate(String plate);
    boolean existsByPlateAndIdNot(String plate, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id and v.archived = false")
    Optional<Vehicle> findActiveByIdForUpdate(@Param("id") Long id);
}
