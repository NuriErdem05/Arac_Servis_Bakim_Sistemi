package com.nurierdem.vehicle_service.service;

import com.nurierdem.vehicle_service.dto.AuthResponse.UserInfo;
import com.nurierdem.vehicle_service.dto.CreateVehicleRequest;
import com.nurierdem.vehicle_service.dto.VehicleOwnerResponse;
import com.nurierdem.vehicle_service.dto.VehicleResponse;
import com.nurierdem.vehicle_service.entity.User;
import com.nurierdem.vehicle_service.entity.Vehicle;
import com.nurierdem.vehicle_service.enums.AppointmentStatus;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.repository.AppointmentRepository;
import com.nurierdem.vehicle_service.repository.UserRepository;
import com.nurierdem.vehicle_service.repository.VehicleRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.nurierdem.vehicle_service.dto.UpdateVehicleRequest;

import java.time.Year;
import java.util.List;
import java.util.Locale;

@Service
public class VehicleService {
    private static final List<AppointmentStatus> STAFF_ASSIGNMENT_STATUSES = List.of(
            AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.ARRIVED, AppointmentStatus.COMPLETED);

    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;

    private final AppointmentRepository appointments;

    public VehicleService(VehicleRepository vehicleRepository, UserRepository userRepository,
                          AppointmentRepository appointments) {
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
        vehicle.setCurrentMileage(request.currentMileage());
        vehicle.setReportedMileage(request.currentMileage());

        try {
            Vehicle savedVehicle = vehicleRepository.saveAndFlush(vehicle);
            return toDetailResponse(savedVehicle, null);
        }catch (DataIntegrityViolationException exception){
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Araç kaydı mevcut verilerle çakışıyor.", exception);
        }
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> getServiceVehicles() {
        return vehicleRepository.findAllByArchivedFalseOrderByIdDesc()
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse getServiceVehicle(Long id) {
        requirePositiveVehicleId(id);
        Vehicle vehicle = vehicleRepository.findByIdAndArchivedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
        return toDetailResponse(vehicle, null);
    }

    @Transactional(readOnly = true)
    public VehicleResponse lookupServiceVehicle(String plate) {
        String normalized = plate.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        Vehicle vehicle = vehicleRepository.findByPlateAndArchivedFalse(normalized)
                .filter(item -> !item.getOwner().isArchived())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
        User owner = vehicle.getOwner();
        return toResponse(vehicle, new VehicleResponse.Owner(owner.getFullName(), owner.getAccountNumber()), null, null);
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> getStaffVehicles(Long staffId) {
        return vehicleRepository.findVisibleToStaff(staffId, STAFF_ASSIGNMENT_STATUSES)
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse getStaffVehicle(Long id, Long staffId) {
        requirePositiveVehicleId(id);
        Vehicle vehicle = vehicleRepository.findVisibleToStaffById(id, staffId, STAFF_ASSIGNMENT_STATUSES)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Bu araç görev kapsamınızda değil."));
        boolean canViewHistory = appointments.existsByVehicle_IdAndAssignedStaff_IdAndStatusIn(
                id, staffId, STAFF_ASSIGNMENT_STATUSES);
        return toDetailResponse(vehicle, canViewHistory);
    }

    @Transactional
    public VehicleResponse updateServiceVehicle(Long id, UpdateVehicleRequest request) {
        requirePositiveVehicleId(id);
        Vehicle vehicle = vehicleRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Aktif araç bulunamadı."));
        return applyUpdate(vehicle, request);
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

        if (request.currentMileage() < vehicle.getCurrentMileage()){
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kilometre mevcut değerden küçük olamaz.");
        }

        vehicle.setPlate(normalizedPlate);
        vehicle.setRegistrationNumber(request.registrationNumber().replace(" ", "").toUpperCase(Locale.ROOT));
        vehicle.setBrand(request.brand().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setModelYear(request.modelYear());
        vehicle.setFuelType(request.fuelType());
        vehicle.setEngineInfo(request.engineInfo() == null ? null : request.engineInfo().trim());
        if (request.currentMileage() > vehicle.getCurrentMileage()) {
            vehicle.setReportedMileage(request.currentMileage());
        }
        vehicle.setCurrentMileage(request.currentMileage());

        try {
            Vehicle updatedVehicle = vehicleRepository.saveAndFlush(vehicle);
            return toDetailResponse(updatedVehicle, null);
        }catch (DataIntegrityViolationException exception){
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Araç güncellemesi mevcut verilerle çakışıyor.", exception);
        }
    }

    private Vehicle findActiveVehicle(Long id, Long ownerId){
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
        return toResponse(vehicle, null, null, null);
    }

    private VehicleResponse toDetailResponse(Vehicle vehicle, Boolean canViewHistory) {
        User owner = vehicle.getOwner();
        return toResponse(vehicle, new VehicleResponse.Owner(owner.getFullName(), owner.getAccountNumber()),
                vehicle.getRegistrationNumber(), canViewHistory);
    }

    private VehicleResponse toResponse(Vehicle vehicle, VehicleResponse.Owner owner,
                                       String registrationNumber, Boolean canViewHistory) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getOwner().getId(),
                vehicle.getPlate(),
                vehicle.getBrand(),
                vehicle.getModel(),
                vehicle.getModelYear(),
                vehicle.getFuelType(),
                vehicle.getEngineInfo(),
                vehicle.getCurrentMileage(),
                owner, registrationNumber, canViewHistory
        );
    }
}
