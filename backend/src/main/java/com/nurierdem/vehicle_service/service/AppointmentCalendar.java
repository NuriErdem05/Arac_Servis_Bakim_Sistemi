package com.nurierdem.vehicle_service.service;

import com.nurierdem.vehicle_service.dto.AuthResponse.UserInfo;
import com.nurierdem.vehicle_service.entity.AppointmentSlot;
import com.nurierdem.vehicle_service.entity.User;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.repository.AppointmentRepository;
import com.nurierdem.vehicle_service.repository.AppointmentSlotRepository;
import com.nurierdem.vehicle_service.repository.UserRepository;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly = true)
public class AppointmentCalendar {
    public static final int SLOT_MINUTES = 30;
    private static final LocalTime OPENS_AT = LocalTime.of(9, 0);
    private static final LocalTime CLOSES_AT = LocalTime.of(18, 0);

    public record Period(@NotNull LocalDate day, @NotNull LocalTime start, @NotNull LocalTime end) {}
    public record Slot(Long id, Long staffId, String staffName, LocalDateTime start, LocalDateTime end, boolean busy) {}
    public record AvailableTime(LocalDateTime start, LocalDateTime end) {}
    public record Staff(Long id, String accountNumber, String name) {
        public static Staff from(User user) {
            return new Staff(user.getId(), user.getAccountNumber(), user.getFullName());
        }
    }

    private final AppointmentSlotRepository slots;
    private final AppointmentRepository appointments;
    private final UserRepository users;

    public AppointmentCalendar(AppointmentSlotRepository slots, AppointmentRepository appointments, UserRepository users) {
        this.slots = slots;
        this.appointments = appointments;
        this.users = users;
    }

    public List<AvailableTime> available() {
        return slots.available(LocalDateTime.now()).stream()
                .map(slot -> new AvailableTime(slot.getStartsAt(), slot.getEndsAt()))
                .distinct()
                .toList();
    }

    public List<Staff> staff(UserInfo operator) {
        if (operator.role() == UserRole.STAFF) {
            return List.of(new Staff(operator.id(), operator.accountNumber(), operator.fullName()));
        }
        requireCalendarAccess(operator, operator.id());
        return users.findAllByRoleAndArchivedFalseOrderByFullNameAscIdAsc(UserRole.STAFF)
                .stream().map(Staff::from).toList();
    }

    public List<Slot> calendar(UserInfo operator, Long staffId) {
        requireCalendarAccess(operator, staffId);
        return slots.findAllByStaff_IdAndPublishedTrueAndStartsAtAfterOrderByStartsAt(staffId, LocalDateTime.now())
                .stream().map(slot -> view(slot, slots.occupied(slot.getId()) || !slots.hasCapacity(slot.getId()))).toList();
    }

    @Transactional
    public void publish(UserInfo operator, Long staffId, Period period) {
        requireCalendarAccess(operator, staffId);
        LocalDateTime start = period.day().atTime(period.start());
        LocalDateTime end = period.day().atTime(period.end());
        if (!start.isAfter(LocalDateTime.now()) || !end.isAfter(start)) {
            throw new ResponseStatusException(BAD_REQUEST, "Gelecekte bir saat seçin. Bitiş, başlangıçtan sonra olmalıdır.");
        }
        if (!isBoundary(period.start()) || !isBoundary(period.end())
                || period.start().isBefore(OPENS_AT) || period.end().isAfter(CLOSES_AT)) {
            throw new ResponseStatusException(BAD_REQUEST, "09:00–18:00 arasında, 30 dakikalık dilimler seçin.");
        }

        appointments.lockSchedule();
        if (!start.isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(BAD_REQUEST, "Gelecekte bir başlangıç saati seçin.");
        }
        User staff = users.findAccountForUpdate(staffId)
                .filter(user -> user.getRole() == UserRole.STAFF && !user.isArchived())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Aktif personel bulunamadı."));
        if (slots.existsByStaff_IdAndPublishedTrueAndStartsAtLessThanAndEndsAtGreaterThan(staffId, end, start)) {
            throw new ResponseStatusException(CONFLICT, "Bu aralıkta personelin takviminde açık saat var.");
        }

        List<AppointmentSlot> periods = new ArrayList<>();
        for (LocalDateTime time = start; time.isBefore(end); time = time.plusMinutes(SLOT_MINUTES)) {
            AppointmentSlot slot = new AppointmentSlot();
            slot.setStaff(staff);
            slot.setStartsAt(time);
            slot.setEndsAt(time.plusMinutes(SLOT_MINUTES));
            periods.add(slot);
        }
        slots.saveAll(periods);
    }

    @Transactional
    public void withdraw(UserInfo operator, Long staffId, Long slotId) {
        requireCalendarAccess(operator, staffId);
        appointments.lockSchedule();
        AppointmentSlot slot = slots.findById(slotId)
                .filter(item -> item.isPublished() && item.getStaff().getId().equals(staffId))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Randevu saati bulunamadı."));
        if (slots.occupied(slotId) || !slots.hasCapacity(slotId)) {
            throw new ResponseStatusException(CONFLICT, "Randevu alınmış saat kapatılamaz.");
        }
        slot.setPublished(false);
    }

    private void requireCalendarAccess(UserInfo operator, Long staffId) {
        if (operator.role() != UserRole.ADMIN
                && (operator.role() != UserRole.STAFF || !operator.id().equals(staffId))) {
            throw new ResponseStatusException(FORBIDDEN, "Yalnızca kendi takviminizi yönetebilirsiniz.");
        }
    }

    private boolean isBoundary(LocalTime time) {
        return time.getMinute() % SLOT_MINUTES == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }

    private Slot view(AppointmentSlot slot, boolean busy) {
        User staff = slot.getStaff();
        return new Slot(slot.getId(), staff.getId(), staff.getFullName(), slot.getStartsAt(), slot.getEndsAt(), busy);
    }
}
