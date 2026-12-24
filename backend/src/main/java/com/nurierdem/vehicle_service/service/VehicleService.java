package com.nurierdem.vehicle_service.service;

import com.nurierdem.vehicle_service.dto.AuthResponse.UserInfo;
import com.nurierdem.vehicle_service.dto.CreateVehicleRequest;
import com.nurierdem.vehicle_service.dto.VehicleOwnerResponse;
import com.nurierdem.vehicle_service.dto.VehicleCatalogItem;
import com.nurierdem.vehicle_service.dto.VehicleResponse;
import com.nurierdem.vehicle_service.entity.User;
import com.nurierdem.vehicle_service.entity.Vehicle;
import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.repository.AppointmentRepository;
import com.nurierdem.vehicle_service.repository.ServiceRecordRepository;
import com.nurierdem.vehicle_service.repository.UserRepository;
import com.nurierdem.vehicle_service.repository.VehicleRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.nurierdem.vehicle_service.dto.UpdateVehicleRequest;

import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Locale;

@Service
public class VehicleService {
    private static final List<AppointmentStatus> STAFF_ASSIGNMENT_STATUSES = List.of(
            AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.ARRIVED, AppointmentStatus.COMPLETED);

    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final ServiceRecordRepository serviceRecords;
    private final AppointmentRepository appointments;

    public VehicleService(VehicleRepository vehicleRepository, UserRepository userRepository,
                          AppointmentRepository appointments, ServiceRecordRepository serviceRecords) {
        this.serviceRecords = serviceRecords;
        this.appointments = appointments;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<VehicleOwnerResponse> getVehicleOwners(UserInfo operator) {
        return userRepository.findAllByArchivedFalseOrderByFullNameAscIdAsc()
                .stream()
                .filter(owner -> canRegisterFor(operator, owner))
                .map(VehicleOwnerResponse::from)
                .toList();
    }

    @Transactional
    public VehicleResponse createVehicle(CreateVehicleRequest request, UserInfo operator) {
        if (operator.role() == UserRole.USER && !operator.id().equals(request.ownerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bu hesap adına araç ekleyemezsiniz.");
        }

        User owner = userRepository.findAccountForUpdate(request.ownerId())
                .filter(account -> !account.isArchived())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Araç sahibi bulunamadı."));

        if (!canRegisterFor(operator, owner)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bu hesap adına araç ekleyemezsiniz.");
        }

        String normalizedPlate = request.plate().replace(" ","").toUpperCase(Locale.ROOT);

        if (vehicleRepository.existsByPlate(normalizedPlate)){
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bu plaka zaten kayıtlı.");
        }

        if (request.modelYear() > Year.now().getValue()+1){
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Model yılı gelecek yıldan büyük olamaz.");
        }

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        if (operator.role() == UserRole.STAFF) {
            vehicle.setRegisteredByStaff(userRepository.getReferenceById(operator.id()));
        }
        vehicle.setPlate(normalizedPlate);
        vehicle.setRegistrationNumber(request.registrationNumber().replace(" ", "").toUpperCase(Locale.ROOT));
        vehicle.setBrand(request.brand().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setModelYear(request.modelYear());
        vehicle.setFuelType(request.fuelType());
        vehicle.setEngineInfo(request.engineInfo() == null ? null : request.engineInfo().trim());
        recordMileage(vehicle, request.currentMileage());

        try {
            Vehicle savedVehicle = vehicleRepository.saveAndFlush(vehicle);
            return toDetailResponse(savedVehicle, null);
        }catch (DataIntegrityViolationException exception){
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Araç kaydı mevcut verilerle çakışıyor.", exception);
        }
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> getVisibleVehicles(UserInfo operator) {
        return switch (operator.role()) {
            case USER -> getVehiclesByOwner(operator.id());
            case ADMIN -> serviceList(vehicleRepository.findAllByArchivedFalseOrderByIdDesc(), operator);
            case STAFF -> serviceList(vehicleRepository.findVisibleToStaff(operator.id(), STAFF_ASSIGNMENT_STATUSES), operator);
        };
    }

    @Transactional(readOnly = true)
    public List<VehicleCatalogItem> getStaffCatalog(Long staffId) {
        return vehicleRepository.findStaffCatalog(staffId, STAFF_ASSIGNMENT_STATUSES);
    }

    @Transactional(readOnly = true)
    public VehicleResponse getStaffCatalogVehicle(Long id, Long staffId) {
        Vehicle vehicle = findServiceVehicle(id);
        boolean history = canViewStaffHistory(vehicle, staffId);
        User registeredBy = vehicle.getRegisteredByStaff();
        if (history || registeredBy != null && registeredBy.getId().equals(staffId)) {
            return toDetailResponse(vehicle, history);
        }
        return new VehicleResponse(vehicle.getId(), null, vehicle.getPlate(), vehicle.getBrand(),
                vehicle.getModel(), vehicle.getModelYear(), vehicle.getFuelType(), vehicle.getEngineInfo(),
                vehicle.getCurrentMileage(), latestReadingDate(vehicle),
                new VehicleResponse.Owner(vehicle.getOwner().getFullName(), null),
                null, false, null);
    }

    private List<VehicleResponse> serviceList(List<Vehicle> vehicles, UserInfo operator) {
        return vehicles.stream().map(vehicle -> toResponse(vehicle, null, null, null,
                AppointmentService.canCreateFor(operator, vehicle.getOwner()), null)).toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse getServiceVehicle(Long id) {
        return toDetailResponse(findServiceVehicle(id), null);
    }

    Vehicle findServiceVehicle(Long id) {
        requirePositiveVehicleId(id);
        return vehicleRepository.findByIdAndArchivedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
    }

    @Transactional(readOnly = true)
    public VehicleResponse lookupServiceVehicle(String plate, UserInfo operator) {
        String normalized = plate.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        Vehicle vehicle = vehicleRepository.findByPlateAndArchivedFalse(normalized)
                .filter(item -> !item.getOwner().isArchived())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
        User owner = vehicle.getOwner();
        return toResponse(vehicle, new VehicleResponse.Owner(owner.getFullName(), owner.getAccountNumber()),
                null, null, AppointmentService.canCreateFor(operator, owner), null);
    }

    @Transactional(readOnly = true)
    public VehicleResponse getStaffVehicle(Long id, Long staffId) {
        requirePositiveVehicleId(id);
        Vehicle vehicle = vehicleRepository.findVisibleToStaffById(id, staffId, STAFF_ASSIGNMENT_STATUSES)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Bu araç görev kapsamınızda değil."));
        return toDetailResponse(vehicle, canViewStaffHistory(vehicle, staffId));
    }

    boolean canViewStaffHistory(Vehicle vehicle, Long staffId) {
        return !vehicle.isArchived() && (vehicle.getOwner().getId().equals(staffId)
                || appointments.existsByVehicle_IdAndAssignedStaff_IdAndStatusIn(
                        vehicle.getId(), staffId, STAFF_ASSIGNMENT_STATUSES));
    }

    @Transactional
    public VehicleResponse updateServiceVehicle(Long id, UpdateVehicleRequest request) {
        requirePositiveVehicleId(id);
        return applyUpdate(findServiceVehicleForUpdate(id), request);
    }

    private Vehicle findServiceVehicleForUpdate(Long id) {
        return vehicleRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> getVehiclesByOwner(Long ownerId){
        if (ownerId == null || ownerId <= 0){
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Araç sahibi kimliği pozitif olmalıdır.");
        }

        if (!userRepository.existsById(ownerId)){
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Araç sahibi bulunamadı.");
        }

        return  vehicleRepository
                .findAllByOwner_IdAndArchivedFalseOrderByIdDesc(ownerId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse getVehicleById(Long id, Long ownerId){
        Vehicle vehicle = findActiveVehicle(id, ownerId);
        return toDetailResponse(vehicle, null);
    }

    @Transactional
    public VehicleResponse updateVehicle(Long id, Long ownerId, UpdateVehicleRequest request){
        Vehicle vehicle = findActiveVehicleForUpdate(id, ownerId);
        return applyUpdate(vehicle, request);
    }

    @Transactional
    public void deleteVehicle(Long id, UserInfo operator) {
        requirePositiveVehicleId(id);
        appointments.lockSchedule();
        Vehicle vehicle = switch (operator.role()) {
            case ADMIN, STAFF -> findServiceVehicleForUpdate(id);
            case USER -> findActiveVehicleForUpdate(id, operator.id());
        };
        if (serviceRecords.existsByVehicle_Id(id) || appointments.existsByVehicle_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Araca bağlı randevu veya servis kaydı var. Geçmişi korumak için araç silinemiyor.");
        }
        vehicleRepository.delete(vehicle);
    }

    @Transactional
    public VehicleResponse updateMileage(Long id, int mileage, UserInfo operator) {
        requirePositiveVehicleId(id);
        Vehicle vehicle = operator.role() == UserRole.ADMIN
                ? findServiceVehicleForUpdate(id)
                : findActiveVehicleForUpdate(id, operator.id());
        recordMileage(vehicle, mileage);
        return toDetailResponse(vehicle, operator.role() == UserRole.STAFF ? Boolean.TRUE : null);
    }

    private void recordMileage(Vehicle vehicle, int mileage) {
        if (vehicle.getCurrentMileage() != null && mileage < vehicle.getCurrentMileage()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kilometre mevcut değerden küçük olamaz.");
        }
        vehicle.setReportedMileage(mileage);
        vehicle.setReportedMileageDate(LocalDate.now());
        vehicle.setCurrentMileage(mileage);
    }

    private boolean canRegisterFor(UserInfo operator, User owner) {
        if (operator.id().equals(owner.getId())) {
            return true;
        }
        return switch (operator.role()) {
            case ADMIN -> owner.getRole() == UserRole.STAFF || owner.getRole() == UserRole.USER;
            case STAFF -> owner.getRole() == UserRole.USER;
            case USER -> false;
        };
    }

    private VehicleResponse applyUpdate(Vehicle vehicle, UpdateVehicleRequest request) {
        String normalizedPlate = request.plate()
                .replace(" ", "")
                .toUpperCase(Locale.ROOT);

        if (vehicleRepository.existsByPlateAndIdNot(normalizedPlate, vehicle.getId())){
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bu plaka başka bir araçta kayıtlı.");
        }

        if (request.modelYear() > Year.now().getValue()+1){
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Model yılı gelecek yıldan büyük olamaz.");
        }

        vehicle.setPlate(normalizedPlate);
        vehicle.setRegistrationNumber(request.registrationNumber().replace(" ", "").toUpperCase(Locale.ROOT));
        vehicle.setBrand(request.brand().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setModelYear(request.modelYear());
        vehicle.setFuelType(request.fuelType());
        vehicle.setEngineInfo(request.engineInfo() == null ? null : request.engineInfo().trim());
        if (!request.currentMileage().equals(vehicle.getCurrentMileage())) {
            recordMileage(vehicle, request.currentMileage());
        }

        try {
            Vehicle updatedVehicle = vehicleRepository.saveAndFlush(vehicle);
            return toDetailResponse(updatedVehicle, null);
        }catch (DataIntegrityViolationException exception){
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Araç güncellemesi mevcut verilerle çakışıyor.", exception);
        }
    }

    Vehicle findActiveVehicle(Long id, Long ownerId){
        if (id == null || ownerId == null || id <= 0 || ownerId <= 0){
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Araç ve kullanıcı kimlikleri pozitif olmalıdır.");
        }

        return vehicleRepository
                .findByIdAndOwner_IdAndArchivedFalse(id, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bu kullanıcıya ait aktif araç bulunamadı."));
    }


    private Vehicle findActiveVehicleForUpdate(Long id, Long ownerId) {
        if (id == null || ownerId == null || id <= 0 || ownerId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Araç ve kullanıcı kimlikleri pozitif olmalıdır.");
        }
        return vehicleRepository.findActiveByIdForUpdate(id)
                .filter(vehicle -> vehicle.getOwner().getId().equals(ownerId))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Bu kullanıcıya ait aktif araç bulunamadı."));
    }

    private void requirePositiveVehicleId(Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Araç kimliği pozitif olmalıdır.");
        }
    }

    private VehicleResponse toResponse(Vehicle vehicle){
        return toResponse(vehicle, null, null, null, null, null);
    }

    private VehicleResponse toDetailResponse(Vehicle vehicle, Boolean canViewHistory) {
        User owner = vehicle.getOwner();
        return toResponse(vehicle, new VehicleResponse.Owner(owner.getFullName(), owner.getAccountNumber()),
                vehicle.getRegistrationNumber(), canViewHistory, null, latestReadingDate(vehicle));
    }

    private LocalDate latestReadingDate(Vehicle vehicle) {
        LocalDate manual = vehicle.getCurrentMileage().equals(vehicle.getReportedMileage())
                ? vehicle.getReportedMileageDate() : null;
        if (LocalDate.now().equals(manual)) {
            return manual;
        }
        return serviceRecords.latestMileageDate(vehicle.getId(), vehicle.getCurrentMileage())
                .filter(date -> manual == null || date.isAfter(manual))
                .orElse(manual);
    }

    private VehicleResponse toResponse(Vehicle vehicle, VehicleResponse.Owner owner,
                                       String registrationNumber, Boolean canViewHistory, Boolean canCreateAppointment,
                                       LocalDate mileageUpdatedOn) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getOwner().getId(),
                vehicle.getPlate(),
                vehicle.getBrand(),
                vehicle.getModel(),
                vehicle.getModelYear(),
                vehicle.getFuelType(),
                vehicle.getEngineInfo(),
                vehicle.getCurrentMileage(), mileageUpdatedOn,
                owner, registrationNumber, canViewHistory, canCreateAppointment
        );
    }
}
