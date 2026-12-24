package com.nurierdem.vehicle_service.service;

import com.nurierdem.vehicle_service.dto.*;
import com.nurierdem.vehicle_service.dto.AuthResponse.UserInfo;
import com.nurierdem.vehicle_service.entity.Appointment;
import com.nurierdem.vehicle_service.entity.AppointmentSlot;
import com.nurierdem.vehicle_service.entity.User;
import com.nurierdem.vehicle_service.entity.Vehicle;
import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.repository.*;
import com.nurierdem.vehicle_service.service.AppointmentCalendar.Staff;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static com.nurierdem.vehicle_service.enums.AppointmentStatus.*;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly = true)
public class AppointmentService {

    private final AppointmentRepository appointments;
    private final AppointmentSlotRepository slots;
    private final VehicleRepository vehicles;
    private final UserRepository users;
    private final ServiceRecordRepository serviceRecords;

    public AppointmentService(AppointmentRepository appointments, AppointmentSlotRepository slots,
                              VehicleRepository vehicles, UserRepository users,
                              ServiceRecordRepository serviceRecords) {
        this.serviceRecords = serviceRecords;
        this.appointments = appointments;
        this.slots = slots;
        this.vehicles = vehicles;
        this.users = users;
    }

    static boolean canCreateFor(UserInfo operator, User owner) {
        return !owner.isArchived() && (operator.id().equals(owner.getId()) || canConfirmOnCreation(operator, owner));
    }

    private static boolean canConfirmOnCreation(UserInfo operator, User owner) {
        return operator.role() == UserRole.ADMIN
                || operator.role() == UserRole.STAFF && owner.getRole() == UserRole.USER;
    }

    @Transactional
    public AppointmentResponse createAppointment(CreateAppointmentRequest request) {
        return createAppointment(request, null);
    }

    @Transactional
    public AppointmentResponse createAppointment(CreateAppointmentRequest request, UserInfo operator) {
        appointments.lockSchedule();
        User owner = users.findAccountForUpdate(request.ownerId())
                .filter(user -> !user.isArchived())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Aktif araç sahibi bulunamadı."));
        if (operator != null && !canCreateFor(operator, owner)) {
            throw new ResponseStatusException(FORBIDDEN, "Bu hesap adına randevu oluşturamazsınız.");
        }
        if (Boolean.TRUE.equals(request.confirmed()) && (operator == null || !canConfirmOnCreation(operator, owner))) {
            throw new ResponseStatusException(FORBIDDEN, "Bu talebi servis ekibi onaylamalıdır.");
        }
        Vehicle vehicle = vehicles.findByIdAndOwner_IdAndArchivedFalse(request.vehicleId(), owner.getId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Bu kullanıcıya ait aktif araç bulunamadı."));
        Appointment appointment = new Appointment();
        appointment.setVehicle(vehicle);
        appointment.setRequestDescription(request.requestDescription().trim());
        AppointmentSlot slot = reserveSlot(appointment, request.appointmentDateTime(), request.slotId());
        appointment.setSlot(slot);
        appointment.setAppointmentDateTime(slot.getStartsAt());
        if (Boolean.TRUE.equals(request.confirmed())) {
            approve(appointment, null);
        }
        return toResponse(appointments.saveAndFlush(appointment));
    }

    public List<AppointmentResponse> getOwnerAppointments(Long ownerId, AppointmentStatus status) {
        requirePositiveId(ownerId);
        if (!users.existsById(ownerId)) {
            throw new ResponseStatusException(NOT_FOUND, "Kullanıcı bulunamadı.");
        }
        return responses(appointments.findAllByVehicle_Owner_IdOrderByAppointmentDateTimeDescIdDesc(ownerId), status);
    }

    public List<AppointmentResponse> getAssignedAppointments(Long staffId, AppointmentStatus status) {
        return responses(appointments.findAllByAssignedStaff_IdOrderByAppointmentDateTimeDescIdDesc(staffId), status)
                .stream().filter(item -> item.status() != PENDING && item.status() != EXPIRED).toList();
    }

    public List<AppointmentResponse> getServiceAppointments(AppointmentStatus status) {
        return responses(appointments.findAllByOrderByAppointmentDateTimeDescIdDesc(), status);
    }

    public AppointmentResponse getServiceAppointment(Long id) {
        return toResponse(findAppointment(id));
    }

    public AppointmentResponse getOwnerAppointment(Long id, Long ownerId) {
        Appointment appointment = findAppointment(id);
        if (!appointment.getVehicle().getOwner().getId().equals(ownerId)) {
            throw new ResponseStatusException(NOT_FOUND, "Bu kullanıcıya ait randevu bulunamadı.");
        }
        return toResponse(appointment);
    }

    public List<Staff> getAssignableStaff(Long id) {
        Appointment appointment = findAppointment(id);
        if (!List.of(CONFIRMED, ARRIVED).contains(appointment.getStatus())) {
            return List.of();
        }
        return availableStaff(appointment).map(Staff::from).toList();
    }

    @Transactional
    public AppointmentResponse assignStaff(Long id, AssignAppointmentStaffRequest request) {
        appointments.lockSchedule();
        Appointment appointment = findAppointment(id);
        if (!List.of(CONFIRMED, ARRIVED).contains(appointment.getStatus())) {
            throw new ResponseStatusException(CONFLICT, "Personel yalnızca onaylanan randevuya atanabilir.");
        }
        assignStaffTo(appointment, request.staffId());
        return toResponse(appointments.saveAndFlush(appointment));
    }

    @Transactional
    public AppointmentResponse reschedule(Long id, LocalDateTime start, UserInfo operator) {
        appointments.lockSchedule();
        Appointment appointment = findAppointment(id);
        requireAccess(appointment, operator);
        if (!List.of(PENDING, CONFIRMED).contains(appointment.getStatus())) {
            throw new ResponseStatusException(CONFLICT, "Bu randevunun saati değiştirilemez.");
        }
        if (start != null && start.equals(appointment.getAppointmentDateTime()) && start.isAfter(LocalDateTime.now())) {
            return toResponse(appointment);
        }
        AppointmentSlot slot = reserveSlot(appointment, start, null);
        appointment.setSlot(slot);
        appointment.setAppointmentDateTime(slot.getStartsAt());
        appointment.setAssignedStaff(null);
        boolean needsApproval = operator.role() == UserRole.USER || operator.role() == UserRole.STAFF
                && operator.id().equals(appointment.getVehicle().getOwner().getId());
        if (needsApproval) {
            appointment.setStatus(PENDING);
        } else if (appointment.getStatus() == CONFIRMED) {
            approve(appointment, null);
        }
        return toResponse(appointments.saveAndFlush(appointment));
    }

    @Transactional
    public AppointmentResponse updateStatus(Long id, UpdateAppointmentStatusRequest request) {
        return updateStatus(id, request, null);
    }

    @Transactional
    public AppointmentResponse updateStatus(Long id, UpdateAppointmentStatusRequest request, UserInfo operator) {
        appointments.lockSchedule();
        Appointment appointment = findAppointment(id);
        requireAccess(appointment, operator);
        AppointmentStatus next = request.status();
        AppointmentStatus current = appointment.getStatus();
        boolean owner = operator != null && operator.id().equals(appointment.getVehicle().getOwner().getId());
        if (operator != null && (operator.role() == UserRole.USER && (next != CANCELLED || current == ARRIVED)
                || operator.role() == UserRole.STAFF && owner && next == CONFIRMED)) {
            throw new ResponseStatusException(FORBIDDEN, "Bu randevu durumu için yetkiniz yok.");
        }
        if (current == next) {
            return toResponse(appointment);
        }
        LocalDateTime now = LocalDateTime.now();
        boolean allowed = switch (current) {
            case PENDING -> next == CANCELLED || next == CONFIRMED && appointment.getAppointmentDateTime().isAfter(now);
            case CONFIRMED -> next == CANCELLED
                    || next == NO_SHOW && now.isAfter(appointment.getAppointmentDateTime());
            case ARRIVED -> next == CANCELLED;
            default -> false;
        };
        if (!allowed) {
            throw new ResponseStatusException(CONFLICT, "Bu randevu için seçilen durum değişikliği yapılamaz.");
        }
        if (next == CONFIRMED) {
            approve(appointment, request.staffId());
        } else {
            appointment.setStatus(next);
        }
        return toResponse(appointments.saveAndFlush(appointment));
    }

    @Transactional
    public void deleteAppointment(Long id, UserInfo operator) {
        appointments.lockSchedule();
        Appointment appointment = findAppointment(id);
        requireAccess(appointment, operator);
        AppointmentStatus status = appointment.getStatus();
        if (status == COMPLETED || serviceRecords.existsByAppointment_Id(id)) {
            throw new ResponseStatusException(CONFLICT, "Servis kaydı bulunan veya tamamlanmış randevu silinemez.");
        }
        if (status == CONFIRMED || status == ARRIVED) {
            throw new ResponseStatusException(CONFLICT, "Randevuyu silmeden önce iptal edin.");
        }
        if (status == NO_SHOW && operator.role() == UserRole.USER) {
            throw new ResponseStatusException(FORBIDDEN, "Gelmeme kaydını yalnızca servis ekibi silebilir.");
        }
        appointments.delete(appointment);
    }

    private void requireAccess(Appointment appointment, UserInfo operator) {
        if (operator != null && operator.role() == UserRole.USER
                && !operator.id().equals(appointment.getVehicle().getOwner().getId())) {
            throw new ResponseStatusException(NOT_FOUND, "Bu kullanıcıya ait randevu bulunamadı.");
        }
    }

    private void approve(Appointment appointment, Long staffId) {
        if (staffId == null) {
            User slotStaff = appointment.getSlot() == null ? null : appointment.getSlot().getStaff();
            staffId = slotStaff != null && isActiveStaff(slotStaff) && !staffBusy(appointment, slotStaff)
                    ? slotStaff.getId()
                    : availableStaff(appointment).findFirst().map(User::getId)
                        .orElseThrow(() -> new ResponseStatusException(CONFLICT, "Bu saatte atanabilecek personel bulunamadı."));
        }
        assignStaffTo(appointment, staffId);
        appointment.setStatus(CONFIRMED);
    }

    private Stream<User> availableStaff(Appointment appointment) {
        return users.findAllByRoleAndArchivedFalseOrderByFullNameAscIdAsc(UserRole.STAFF)
                .stream().filter(staff -> !staffBusy(appointment, staff));
    }

    private boolean staffBusy(Appointment appointment, User staff) {
        Long excludedId = appointment.getId() == null ? 0L : appointment.getId();
        LocalDateTime start = appointment.getAppointmentDateTime();
        LocalDateTime end = appointment.getSlot() == null ? start.plusMinutes(AppointmentCalendar.SLOT_MINUTES) : appointment.getSlot().getEndsAt();
        return appointments.staffBusy(staff.getId(), start, end, excludedId);
    }

    private void assignStaffTo(Appointment appointment, Long staffId) {
        User staff = users.findAccountForUpdate(staffId).filter(this::isActiveStaff)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Aktif personel bulunamadı."));
        if (staffBusy(appointment, staff)) {
            throw new ResponseStatusException(CONFLICT, "Personelin bu saatte başka bir randevusu var.");
        }
        appointment.setAssignedStaff(staff);
    }

    private AppointmentSlot reserveSlot(Appointment appointment, LocalDateTime start, Long slotId) {
        List<AppointmentSlot> candidates;
        if (slotId == null) {
            if (start == null || !start.isAfter(LocalDateTime.now())) {
                throw new ResponseStatusException(BAD_REQUEST, "Gelecekte açık bir randevu saati seçin.");
            }
            if (start.getSecond() != 0 || start.getNano() != 0) {
                throw new ResponseStatusException(BAD_REQUEST, "Saniye içermeyen bir randevu saati seçin.");
            }
            candidates = slots.findAllByPublishedTrueAndStartsAtOrderByIdAsc(start);
        } else {
            AppointmentSlot slot = slots.findById(slotId).filter(AppointmentSlot::isPublished)
                    .orElseThrow(() -> new ResponseStatusException(CONFLICT, "Seçilen saat artık açık değil."));
            if (start != null && !start.equals(slot.getStartsAt())) {
                throw new ResponseStatusException(BAD_REQUEST, "Tarih ve seçilen saat uyuşmuyor.");
            }
            candidates = List.of(slot);
        }
        AppointmentSlot seat = candidates.stream()
                .filter(slot -> slot.getStartsAt().isAfter(LocalDateTime.now()) && isActiveStaff(slot.getStaff()))
                .filter(slot -> !slots.occupied(slot.getId()) && slots.hasCapacity(slot.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(CONFLICT, "Seçilen saatin kapasitesi dolu veya saat kapalı."));
        if (slots.vehicleBusy(appointment.getVehicle().getId(), seat.getStartsAt(), seat.getEndsAt(), appointment.getId() == null ? 0L : appointment.getId())) {
            throw new ResponseStatusException(CONFLICT, "Aracın bu saatte başka bir randevusu var.");
        }
        return seat;
    }

    private boolean isActiveStaff(User user) {
        return user.getRole() == UserRole.STAFF && !user.isArchived();
    }

    private void requirePositiveId(Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(BAD_REQUEST, "Kimlik değeri pozitif olmalıdır.");
        }
    }

    private Appointment findAppointment(Long id) {
        requirePositiveId(id);
        return appointments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Randevu bulunamadı."));
    }

    private List<AppointmentResponse> responses(List<Appointment> rows, AppointmentStatus status) {
        return rows.stream()
                .filter(item -> status != ARRIVED && status != NO_SHOW || item.getStatus() == status)
                .map(this::toResponse)
                .filter(item -> status == null || status == ARRIVED || status == NO_SHOW || item.status() == status)
                .toList();
    }

    private AppointmentResponse toResponse(Appointment appointment) {
        AppointmentStatus status = appointment.getStatus();
        if (status == PENDING && !appointment.getAppointmentDateTime().isAfter(LocalDateTime.now())) {
            status = EXPIRED;
        }
        boolean noShow = status == NO_SHOW;
        if (status == ARRIVED) status = CONFIRMED;
        if (noShow) status = CANCELLED;
        User staff = status == CONFIRMED || status == COMPLETED ? appointment.getAssignedStaff() : null;
        return new AppointmentResponse(
                appointment.getId(), appointment.getVehicle().getId(), appointment.getVehicle().getPlate(),
                appointment.getAppointmentDateTime(), appointment.getRequestDescription(), status,
                staff == null ? null : staff.getId(), staff == null ? null : staff.getFullName(),
                staff == null ? null : staff.getAccountNumber(),
                appointment.getSlot() == null ? null : appointment.getSlot().getId(),
                appointment.getVehicle().getOwner().getId(), appointment.getArrivedAt(), noShow);
    }
}
