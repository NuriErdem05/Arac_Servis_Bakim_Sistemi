package com.nurierdem.vehicle_service.service;

import com.nurierdem.vehicle_service.dto.CreateServiceRecordRequest;
import com.nurierdem.vehicle_service.dto.AuthResponse.UserInfo;
import com.nurierdem.vehicle_service.dto.ServiceRecordResponse;
import com.nurierdem.vehicle_service.entity.*;
import com.nurierdem.vehicle_service.enums.ServiceType;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import com.nurierdem.vehicle_service.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@Service
public class ServiceRecordService {
    private final VehicleService vehicleService;
    private final ServiceRecordRepository serviceRecordRepository;
    private final VehicleRepository vehicleRepository;
    private final AppointmentRepository appointmentRepository;
    private final UserRepository userRepository;

    public ServiceRecordService(
            ServiceRecordRepository serviceRecordRepository,
            VehicleRepository vehicleRepository,
            AppointmentRepository appointmentRepository,
            UserRepository userRepository,
            VehicleService vehicleService
    ) {
        this.serviceRecordRepository = serviceRecordRepository;
        this.vehicleRepository = vehicleRepository;
        this.appointmentRepository = appointmentRepository;
        this.userRepository = userRepository;
        this.vehicleService = vehicleService;
    }

    @Transactional
    public ServiceRecordResponse createServiceRecord(CreateServiceRecordRequest request) {
        return createRecord(request);
    }

    @Transactional
    public ServiceRecordResponse createServiceRecordForManagement(CreateServiceRecordRequest request) {
        return createRecord(request);
    }

    private ServiceRecordResponse createRecord(CreateServiceRecordRequest request) {
        appointmentRepository.lockSchedule();
        User staff = findUser(request.performedById());
        if (staff.getRole() != UserRole.STAFF || staff.isArchived()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "İşlem için aktif personel seçin.");
        }
        Vehicle vehicle = vehicleRepository.findActiveByIdForUpdate(request.vehicleId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
        Appointment appointment = findEligibleAppointment(request, staff);
        validateDetails(vehicle, request, appointment, null);

        ServiceRecord record = new ServiceRecord();
        record.setVehicle(vehicle);
        record.setAppointment(appointment);
        record.setPerformedBy(staff);
        applyDetails(record, request);

        if (vehicle.getReportedMileage() == null && vehicle.getCurrentMileage() > serviceRecordRepository.maxMileage(vehicle.getId(), 0L)) {
            vehicle.setReportedMileage(vehicle.getCurrentMileage());
        }
        vehicle.setCurrentMileage(Math.max(vehicle.getCurrentMileage(), request.mileage()));
        if (appointment != null) {
            appointment.setStatus(AppointmentStatus.COMPLETED);
        }
        try {
            return toResponse(serviceRecordRepository.saveAndFlush(record));
        } catch (DataIntegrityViolationException failure) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Servis kaydı mevcut verilerle çakışıyor.", failure);
        }
    }

    @Transactional
    public ServiceRecordResponse updateRecord(Long id, CreateServiceRecordRequest request, UserInfo operator) {
        appointmentRepository.lockSchedule();
        ServiceRecord record = findRecord(id, operator);
        Long vehicleId = record.getVehicle().getId();
        Appointment appointment = record.getAppointment();
        Long appointmentId = appointment == null ? null : appointment.getId();
        if (!vehicleId.equals(request.vehicleId()) || !Objects.equals(appointmentId, request.appointmentId())
                || !record.getPerformedBy().getId().equals(request.performedById())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aracı, bağlı randevuyu ve işlemi yapan kişiyi değiştiremezsiniz.");
        }
        Vehicle vehicle = vehicleRepository.findActiveByIdForUpdate(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
        validateDetails(vehicle, request, appointment, id);
        int otherMileage = serviceRecordRepository.maxMileage(vehicleId, id);
        if (vehicle.getReportedMileage() == null && vehicle.getCurrentMileage() > Math.max(record.getMileage(), otherMileage)) {
            vehicle.setReportedMileage(vehicle.getCurrentMileage());
        }
        applyDetails(record, request);
        int reported = vehicle.getReportedMileage() == null ? 0 : vehicle.getReportedMileage();
        vehicle.setCurrentMileage(Math.max(reported, Math.max(otherMileage, request.mileage())));
        return toResponse(serviceRecordRepository.saveAndFlush(record));
    }

    @Transactional
    public void deleteRecord(Long id, UserInfo operator) {
        appointmentRepository.lockSchedule();
        ServiceRecord record = findRecord(id, operator);
        Long vehicleId = record.getVehicle().getId();
        Vehicle vehicle = vehicleRepository.findActiveByIdForUpdate(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
        Appointment appointment = record.getAppointment();
        if (appointment != null) {
            if (appointment.getStatus() != AppointmentStatus.COMPLETED
                    || !appointment.getVehicle().getId().equals(vehicleId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Bağlı randevunun bilgileri servis kaydıyla uyuşmuyor.");
            }
            if (appointment.getArrivedAt() != null
                    && appointmentRepository.existsByVehicle_IdAndStatus(vehicleId, AppointmentStatus.ARRIVED)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Araç için başka bir servis kabulü açık.");
            }
            if (appointment.getAssignedStaff() != null && appointment.getAssignedStaff().isArchived()) {
                appointment.setAssignedStaff(null);
            }
            appointment.setStatus(appointment.getArrivedAt() == null
                    ? AppointmentStatus.CONFIRMED : AppointmentStatus.ARRIVED);
        }
        int remainingMileage = serviceRecordRepository.maxMileage(vehicleId, id);
        Integer reported = vehicle.getReportedMileage();
        int baseline = reported == null ? vehicle.getCurrentMileage() : reported;
        vehicle.setCurrentMileage(Math.max(baseline, remainingMileage));
        serviceRecordRepository.delete(record);
    }

    private void applyDetails(ServiceRecord record, CreateServiceRecordRequest request) {
        record.setServiceType(request.serviceType());
        record.setPeriodicMaintenance(Boolean.TRUE.equals(request.periodicMaintenance()));
        record.setServiceDate(request.serviceDate());
        record.setMileage(request.mileage());
        record.setReplacedParts(request.replacedParts() == null ? null : request.replacedParts().trim());
        record.setDescription(request.description().trim());
        record.setCost(request.cost());
    }

    @Transactional(readOnly = true)
    public List<ServiceRecordResponse> getAllServiceRecords(UserInfo operator) {
        List<ServiceRecord> rows = operator.role() == UserRole.STAFF
                ? serviceRecordRepository.findAllByPerformedBy_IdOrderByServiceDateDescIdDesc(operator.id())
                : serviceRecordRepository.findAllByOrderByServiceDateDescIdDesc();
        return rows.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ServiceRecordResponse getRecord(Long id, UserInfo operator) {
        return toResponse(findRecord(id, operator));
    }

    private ServiceRecord findRecord(Long id, UserInfo operator) {
        return serviceRecordRepository.findById(id)
                .filter(record -> operator.role() == UserRole.ADMIN || record.getPerformedBy().getId().equals(operator.id()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Servis kaydı bulunamadı."));
    }

    @Transactional(readOnly = true)
    public List<ServiceRecordResponse> getServiceHistory(Long vehicleId) {
        findVehicle(vehicleId);
        return getHistory(vehicleId);
    }

    @Transactional(readOnly = true)
    public List<ServiceRecordResponse> getOwnerHistory(Long vehicleId, Long ownerId) {
        requirePositiveId(ownerId);
        Vehicle vehicle = findVehicle(vehicleId);
        if (!vehicle.getOwner().getId().equals(ownerId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Bu kullanıcıya ait araç bulunamadı.");
        }
        return getHistory(vehicleId);
    }

    @Transactional(readOnly = true)
    public List<ServiceRecordResponse> getStaffHistory(Long vehicleId, Long staffId) {
        findUser(staffId);
        Vehicle vehicle = findVehicle(vehicleId);
        if (!vehicleService.canViewStaffHistory(vehicle, staffId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Bu araç görev kapsamınızda değil.");
        }
        return getHistory(vehicleId);
    }

    private Appointment findEligibleAppointment(CreateServiceRecordRequest request, User staff) {
        if (request.appointmentId() == null) {
            if (appointmentRepository.existsByVehicle_IdAndStatus(request.vehicleId(), AppointmentStatus.ARRIVED)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Bu aracın servis kabulü var. Kaydı kabul edilen randevuya bağlayın.");
            }
            return null;
        }

        Appointment appointment = appointmentRepository.findById(request.appointmentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Randevu bulunamadı."));
        if (!appointment.getVehicle().getId().equals(request.vehicleId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Randevu ile araç eşleşmiyor.");
        }
        if (appointment.getAssignedStaff() == null || !appointment.getAssignedStaff().getId().equals(staff.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "İşlemi yapan kişi randevuya atanmış olmalıdır.");
        }
        if (serviceRecordRepository.existsByAppointment_Id(appointment.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bu randevu için servis kaydı zaten bulunuyor.");
        }
        if (appointment.getStatus() != AppointmentStatus.CONFIRMED && appointment.getStatus() != AppointmentStatus.ARRIVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Servis kaydı yalnızca onaylı randevuya bağlanabilir.");
        }
        if (appointment.getAppointmentDateTime().toLocalDate().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Randevu gününden önce servis kaydı oluşturulamaz.");
        }
        return appointment;
    }

    private void validateDetails(Vehicle vehicle, CreateServiceRecordRequest request, Appointment appointment, Long recordId) {
        if (Boolean.TRUE.equals(request.periodicMaintenance()) && request.serviceType() != ServiceType.MAINTENANCE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Periyodik bakım için işlem türü bakım olmalıdır.");
        }
        LocalDate date = request.serviceDate();
        Integer mileage = request.mileage();
        if (date == null || date.isAfter(LocalDate.now()) || mileage == null || mileage < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "İşlem tarihi veya kilometre geçersiz.");
        }
        if (appointment != null) {
            LocalDate earliestServiceDate = appointment.getArrivedAt() == null
                    ? appointment.getAppointmentDateTime().toLocalDate()
                    : appointment.getArrivedAt().toLocalDate();
            if (date.isBefore(earliestServiceDate)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "İşlem tarihi randevu gününden önce olamaz.");
            }
        }
        if (recordId == null && date.isEqual(LocalDate.now()) && mileage < vehicle.getCurrentMileage()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bugünkü işlem kilometresi mevcut kilometreden küçük olamaz.");
        }
        Long excludedId = recordId == null ? 0L : recordId;
        boolean earlierHigher = serviceRecordRepository.existsByVehicle_IdAndIdNotAndServiceDateBeforeAndMileageGreaterThan(
                vehicle.getId(), excludedId, date, mileage);
        boolean laterLower = serviceRecordRepository.existsByVehicle_IdAndIdNotAndServiceDateAfterAndMileageLessThan(
                vehicle.getId(), excludedId, date, mileage);
        if (earlierHigher || laterLower) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kilometre, servis geçmişinin tarih sırasıyla çelişiyor.");
        }
    }

    private List<ServiceRecordResponse> getHistory(Long vehicleId) {
        return serviceRecordRepository.findAllByVehicle_IdOrderByServiceDateDescIdDesc(vehicleId)
                .stream().map(this::toResponse).toList();
    }

    private Vehicle findVehicle(Long id) {
        requirePositiveId(id);
        return vehicleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Araç bulunamadı."));
    }

    private User findUser(Long id) {
        requirePositiveId(id);
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kullanıcı bulunamadı."));
    }

    private void requirePositiveId(Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kimlik değeri pozitif olmalıdır.");
        }
    }

    private ServiceRecordResponse toResponse(ServiceRecord record) {
        return new ServiceRecordResponse(
                record.getId(), record.getVehicle().getId(), record.getVehicle().getPlate(),
                record.getAppointment() == null ? null : record.getAppointment().getId(),
                record.getPerformedBy().getId(), record.getPerformedBy().getFullName(),
                record.getServiceType(), record.getServiceDate(), record.getMileage(),
                record.getReplacedParts(), record.getDescription(), record.getCost(),
                record.getPeriodicMaintenance());
    }
}
