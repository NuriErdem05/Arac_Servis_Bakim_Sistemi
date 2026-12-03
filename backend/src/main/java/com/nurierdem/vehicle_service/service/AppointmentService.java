package com.nurierdem.vehicle_service.service;

import com.nurierdem.vehicle_service.dto.*;
import com.nurierdem.vehicle_service.entity.Appointment;
import com.nurierdem.vehicle_service.entity.AppointmentSlot;
import com.nurierdem.vehicle_service.entity.User;
import com.nurierdem.vehicle_service.entity.Vehicle;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import com.nurierdem.vehicle_service.repository.*;
import com.nurierdem.vehicle_service.service.AppointmentCalendar.Staff;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class AppointmentService {
    private static final List<AppointmentStatus> ACTIVE_STATUSES =
            List.of(
                    AppointmentStatus.PENDING,
                    AppointmentStatus.CONFIRMED
            );

    private final AppointmentRepository appointmentRepository;
    private final AppointmentSlotRepository slots;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final ServiceRecordRepository serviceRecordRepository;

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            AppointmentSlotRepository slots,
            VehicleRepository vehicleRepository,
            UserRepository userRepository,
            ServiceRecordRepository serviceRecordRepository
    ) {
        this.appointmentRepository = appointmentRepository;
        this.slots = slots;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.serviceRecordRepository = serviceRecordRepository;
    }

    @Transactional
    public AppointmentResponse createAppointment(
            CreateAppointmentRequest request
    ) {
        requirePositiveId(request.ownerId());
        requirePositiveId(request.vehicleId());

        Vehicle vehicle = vehicleRepository
                .findByIdAndOwner_IdAndArchivedFalse(
                        request.vehicleId(),
                        request.ownerId()
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Bu kullanıcıya ait aktif araç bulunamadı."
                ));

        appointmentRepository.lockSchedule();

        AppointmentSlot slot = chooseSlot(request);
        if (slots.vehicleBusy(vehicle.getId(), slot.getStartsAt(), slot.getEndsAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Aracın bu saatlerde başka bir randevusu var.");
        }

        Appointment appointment = new Appointment();
        appointment.setVehicle(vehicle);
        appointment.setSlot(slot);
        appointment.setAppointmentDateTime(slot.getStartsAt());
        appointment.setRequestDescription(
                request.requestDescription().trim()
        );
        appointment.setStatus(AppointmentStatus.PENDING);

        Appointment saved =
                appointmentRepository.saveAndFlush(appointment);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> getOwnerAppointments(
            Long ownerId,
            AppointmentStatus status
    ) {
        findUser(ownerId);

        List<Appointment> appointments = status == null
                ? appointmentRepository
                .findAllByVehicle_Owner_IdOrderByAppointmentDateTimeDescIdDesc(
                        ownerId
                )
                : appointmentRepository
                .findAllByVehicle_Owner_IdAndStatusOrderByAppointmentDateTimeDescIdDesc(
                        ownerId,
                        status
                );

        return appointments.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> getAssignedAppointments(
            Long staffId,
            AppointmentStatus status
    ) {
        findUser(staffId);

        List<Appointment> appointments = status == null
                ? appointmentRepository
                .findAllByAssignedStaff_IdOrderByAppointmentDateTimeDescIdDesc(
                        staffId
                )
                : appointmentRepository
                .findAllByAssignedStaff_IdAndStatusOrderByAppointmentDateTimeDescIdDesc(
                        staffId,
                        status
                );

        return appointments.stream()
                .filter(appointment -> appointment.getStatus() != AppointmentStatus.PENDING)
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> getServiceAppointments(
            AppointmentStatus status
    ) {
        List<Appointment> appointments = status == null
                ? appointmentRepository
                .findAllByOrderByAppointmentDateTimeDescIdDesc()
                : appointmentRepository
                .findAllByStatusOrderByAppointmentDateTimeDescIdDesc(
                        status
                );

        return appointments.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getServiceAppointment(Long id) {
        return toResponse(findAppointment(id));
    }

    @Transactional(readOnly = true)
    public List<Staff> getAssignableStaff(Long id) {
        Appointment appointment = findAppointment(id);
        if (!ACTIVE_STATUSES.contains(appointment.getStatus())) {
            return List.of();
        }

        LocalDateTime start = appointment.getAppointmentDateTime();
        if (appointment.getSlot() == null) {
            return userRepository.findAllByRoleAndArchivedFalseOrderByFullNameAscIdAsc(UserRole.STAFF)
                    .stream()
                    .filter(user -> !slots.staffBusy(user.getId(), id, start, start.plusMinutes(AppointmentCalendar.SLOT_MINUTES)))
                    .map(Staff::from)
                    .toList();
        }

        return slots.findAllByPublishedTrueAndStartsAtOrderByIdAsc(start).stream()
                .filter(slot -> isActiveStaff(slot.getStaff()))
                .filter(slot -> canUseSlot(appointment, slot))
                .map(slot -> Staff.from(slot.getStaff()))
                .toList();
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getOwnerAppointment(
            Long id,
            Long ownerId
    ) {
        requirePositiveId(ownerId);

        Appointment appointment = findAppointment(id);

        if (!appointment.getVehicle().getOwner().getId().equals(ownerId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Bu kullanıcıya ait randevu bulunamadı."
            );
        }

        return toResponse(appointment);
    }

    @Transactional
    public AppointmentResponse assignStaff(
            Long id,
            AssignAppointmentStaffRequest request
    ) {
        appointmentRepository.lockSchedule();

        Appointment appointment = findAppointment(id);

        if (!ACTIVE_STATUSES.contains(appointment.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Kapanmış randevunun personeli değiştirilemez."
            );
        }

        assignStaffTo(appointment, request.staffId());
        return toResponse(appointmentRepository.saveAndFlush(appointment));
    }

    private void assignStaffTo(Appointment appointment, Long staffId) {
        requirePositiveId(staffId);
        User staff = userRepository.findAccountForUpdate(staffId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kullanıcı bulunamadı."));
        if (!isActiveStaff(staff)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "İşlem için aktif bir personel hesabı seçin.");
        }

        LocalDateTime start = appointment.getAppointmentDateTime();
        AppointmentSlot heldSlot = appointment.getSlot();
        if (heldSlot == null) {
            if (slots.staffBusy(staffId, appointment.getId(), start, start.plusMinutes(AppointmentCalendar.SLOT_MINUTES))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Personelin bu saatte başka bir randevusu var.");
            }
        } else if (!staffId.equals(heldSlot.getStaff().getId())) {
            AppointmentSlot replacement = slots.findByStaff_IdAndPublishedTrueAndStartsAt(staffId, start)
                    .filter(slot -> canUseSlot(appointment, slot))
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.CONFLICT, "Yeni personelin takviminde aynı saatte boş randevu yok."));
            if (slots.occupied(replacement.getId())) {
                pendingHold(replacement).orElseThrow().setSlot(heldSlot);
            }
            appointment.setSlot(replacement);
        }
        appointment.setAssignedStaff(staff);
    }

    private boolean canUseSlot(Appointment appointment, AppointmentSlot slot) {
        AppointmentSlot heldSlot = appointment.getSlot();
        if (heldSlot.getId().equals(slot.getId()) || !slots.occupied(slot.getId())) {
            return true;
        }

        return appointment.getStatus() == AppointmentStatus.PENDING
                && heldSlot.isPublished() && isActiveStaff(heldSlot.getStaff())
                && pendingHold(slot).isPresent();
    }

    private Optional<Appointment> pendingHold(AppointmentSlot slot) {
        return appointmentRepository.findBySlot_IdAndStatusAndAssignedStaffIsNull(
                slot.getId(), AppointmentStatus.PENDING);
    }

    @Transactional
    public AppointmentResponse updateStatus(
            Long id,
            UpdateAppointmentStatusRequest request
    ) {
        appointmentRepository.lockSchedule();

        Appointment appointment = findAppointment(id);
        AppointmentStatus nextStatus = request.status();

        if (nextStatus == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Randevu durumu zorunludur."
            );
        }

        if (appointment.getStatus() == nextStatus) {
            if (request.staffId() != null && nextStatus == AppointmentStatus.CONFIRMED
                    && (appointment.getAssignedStaff() == null
                    || !request.staffId().equals(appointment.getAssignedStaff().getId()))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Randevu onaylanmış. Personel atamasını yenileyin.");
            }
            return toResponse(appointment);
        }

        boolean allowed = switch (appointment.getStatus()) {
            case PENDING ->
                    nextStatus == AppointmentStatus.CONFIRMED
                            || nextStatus == AppointmentStatus.CANCELLED;

            case CONFIRMED ->
                    nextStatus == AppointmentStatus.CANCELLED
                            || nextStatus == AppointmentStatus.COMPLETED;

            case CANCELLED, COMPLETED -> false;
        };

        if (!allowed) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Bu randevu durum değişikliğine izin verilmiyor."
            );
        }

        if (nextStatus == AppointmentStatus.CONFIRMED) {
            Long staffId = request.staffId();
            if (staffId == null && appointment.getAssignedStaff() != null) {
                staffId = appointment.getAssignedStaff().getId();
            }
            if (staffId == null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Onaylamadan önce personel atayın.");
            }
            assignStaffTo(appointment, staffId);
        }

        if (nextStatus == AppointmentStatus.COMPLETED
                && !serviceRecordRepository.existsByAppointment_Id(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Tamamlamadan önce servis kaydı oluşturun."
            );
        }

        appointment.setStatus(nextStatus);

        return toResponse(
                appointmentRepository.saveAndFlush(appointment)
        );
    }

    private Appointment findAppointment(Long id) {
        requirePositiveId(id);

        return appointmentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Randevu bulunamadı."
                ));
    }

    private User findUser(Long id) {
        requirePositiveId(id);

        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Kullanıcı bulunamadı."
                ));
    }

    private void requirePositiveId(Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Kimlik değeri pozitif olmalıdır."
            );
        }
    }

    private AppointmentSlot chooseSlot(CreateAppointmentRequest request) {
        List<AppointmentSlot> candidates;
        LocalDateTime start = request.appointmentDateTime();
        if (request.slotId() != null) {
            AppointmentSlot slot = slots.findById(request.slotId()).filter(AppointmentSlot::isPublished)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Seçilen saat artık açık değil."));
            if (start != null && !start.equals(slot.getStartsAt())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tarih ve seçilen saat uyuşmuyor.");
            }
            candidates = List.of(slot);
        } else {
            validateAppointmentTime(start);
            candidates = slots.findAllByPublishedTrueAndStartsAtOrderByIdAsc(start);
        }

        return candidates.stream()
                .filter(slot -> slot.getStartsAt().isAfter(LocalDateTime.now()) && !slots.occupied(slot.getId()))
                .filter(slot -> userRepository.findAccountForUpdate(slot.getStaff().getId())
                        .filter(this::isActiveStaff).isPresent())
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Seçilen saat artık müsait değil. Başka bir saat seçin."));
    }

    private boolean isActiveStaff(User user) {
        return user.getRole() == UserRole.STAFF && !user.isArchived();
    }

    private void validateAppointmentTime(LocalDateTime dateTime) {
        if (dateTime == null
                || !dateTime.isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Randevu gelecekte olmalıdır."
            );
        }

        if (dateTime.getSecond() != 0 || dateTime.getNano() != 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Randevu saatini saniye girmeden, saat ve dakika olarak seçin."
            );
        }
    }

    private AppointmentResponse toResponse(
            Appointment appointment
    ) {
        User staff = switch (appointment.getStatus()) {
            case CONFIRMED, COMPLETED -> appointment.getAssignedStaff();
            default -> null;
        };

        return new AppointmentResponse(
                appointment.getId(),
                appointment.getVehicle().getId(),
                appointment.getVehicle().getPlate(),
                appointment.getAppointmentDateTime(),
                appointment.getRequestDescription(),
                appointment.getStatus(),
                staff == null ? null : staff.getId(),
                staff == null ? null : staff.getFullName(),
                staff == null ? null : staff.getAccountNumber(),
                appointment.getSlot() == null ? null : appointment.getSlot().getId()
        );
    }
}
