package com.nurierdem.vehicle_service.repository;

import com.nurierdem.vehicle_service.entity.AppointmentSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AppointmentSlotRepository extends JpaRepository<AppointmentSlot, Long> {
    String OCCUPIED = """
            exists (select 1 from appointments a left join appointment_slots booked on booked.id = a.slot_id
                     where a.status in ('PENDING', 'CONFIRMED', 'COMPLETED')
                       and (coalesce(a.assigned_staff_id, booked.staff_id) is null
                            or coalesce(a.assigned_staff_id, booked.staff_id) = s.staff_id)
                       and a.appointment_date_time < s.ends_at
                       and coalesce(booked.ends_at, a.appointment_date_time + interval '30 minutes') > s.starts_at)
            """;

    @Query(value = """
            select s.* from appointment_slots s join users u on u.id = s.staff_id
             where s.published and s.starts_at > :now and u.role = 'STAFF' and not u.archived and not
            """ + OCCUPIED + " order by s.starts_at, s.staff_id", nativeQuery = true)
    List<AppointmentSlot> available(LocalDateTime now);

    @Query(value = "select " + OCCUPIED + " from appointment_slots s where s.id = :id", nativeQuery = true)
    boolean occupied(Long id);

    boolean existsByStaff_IdAndPublishedTrueAndStartsAtLessThanAndEndsAtGreaterThan(
            Long staffId, LocalDateTime end, LocalDateTime start);

    List<AppointmentSlot> findAllByStaff_IdAndPublishedTrueAndStartsAtAfterOrderByStartsAt(
            Long staffId, LocalDateTime now);

    List<AppointmentSlot> findAllByPublishedTrueAndStartsAtOrderByIdAsc(LocalDateTime startsAt);

    Optional<AppointmentSlot> findByStaff_IdAndPublishedTrueAndStartsAt(Long staffId, LocalDateTime startsAt);

    @Query(value = """
            select exists(select 1 from appointments a left join appointment_slots s on s.id = a.slot_id
                where a.vehicle_id = :vehicleId and a.status in ('PENDING','CONFIRMED','COMPLETED')
                and a.appointment_date_time < :endTime
                and coalesce(s.ends_at, a.appointment_date_time + interval '30 minutes') > :startTime)
            """, nativeQuery = true)
    boolean vehicleBusy(Long vehicleId, LocalDateTime startTime, LocalDateTime endTime);

    @Query(value = """
            select exists(select 1 from appointments a left join appointment_slots s on s.id = a.slot_id
                where coalesce(a.assigned_staff_id, s.staff_id) = :staffId and a.id <> :appointmentId
                and a.status in ('PENDING','CONFIRMED','COMPLETED')
                and a.appointment_date_time < :endTime
                and coalesce(s.ends_at, a.appointment_date_time + interval '30 minutes') > :startTime)
            """, nativeQuery = true)
    boolean staffBusy(Long staffId, Long appointmentId, LocalDateTime startTime, LocalDateTime endTime);
}
