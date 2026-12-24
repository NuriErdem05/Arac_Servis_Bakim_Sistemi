package com.nurierdem.vehicle_service.repository;

import com.nurierdem.vehicle_service.entity.Appointment;
import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface AppointmentRepository
        extends JpaRepository<Appointment, Long> {

    List<Appointment>
    findAllByVehicle_Owner_IdOrderByAppointmentDateTimeDescIdDesc(
            Long ownerId
    );

    List<Appointment>
    findAllByVehicle_Owner_IdAndStatusOrderByAppointmentDateTimeDescIdDesc(
            Long ownerId,
            AppointmentStatus status
    );

    List<Appointment>
    findAllByAssignedStaff_IdOrderByAppointmentDateTimeDescIdDesc(
            Long staffId
    );

    List<Appointment>
    findAllByAssignedStaff_IdAndStatusOrderByAppointmentDateTimeDescIdDesc(
            Long staffId,
            AppointmentStatus status
    );

    List<Appointment>
    findAllByOrderByAppointmentDateTimeDescIdDesc();

    List<Appointment>
    findAllByStatusOrderByAppointmentDateTimeDescIdDesc(
            AppointmentStatus status
    );

    List<Appointment> findAllByAssignedStaff_IdAndStatusIn(Long staffId, Collection<AppointmentStatus> statuses);

    List<Appointment> findAllByVehicle_Owner_IdAndStatusIn(Long ownerId, Collection<AppointmentStatus> statuses);

    @Query(value = """
            select exists(select 1 from appointments a left join appointment_slots s on s.id = a.slot_id
                where a.assigned_staff_id = :staffId and a.status in ('CONFIRMED', 'ARRIVED', 'COMPLETED')
                and a.id <> :excludedId
                and a.appointment_date_time < :endTime
                and coalesce(s.ends_at, a.appointment_date_time + interval '30 minutes') > :startTime)
            """, nativeQuery = true)
    boolean staffBusy(Long staffId, LocalDateTime startTime, LocalDateTime endTime, Long excludedId);

    boolean existsByVehicle_Id(Long vehicleId);

    boolean existsByVehicle_IdAndStatus(Long vehicleId, AppointmentStatus status);

    boolean existsByVehicle_IdAndAssignedStaff_IdAndStatusIn(
            Long vehicleId,
            Long staffId,
            Collection<AppointmentStatus> statuses
    );

    @Query(
            value = "SELECT 1 FROM pg_advisory_xact_lock(73101)",
            nativeQuery = true
    )
    Integer lockSchedule();
}
