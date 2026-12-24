package com.nurierdem.vehicle_service.controller;

import com.nurierdem.vehicle_service.dto.CreateVehicleRequest;
import com.nurierdem.vehicle_service.dto.MaintenancePlanResponse;
import com.nurierdem.vehicle_service.dto.UpdateMileageRequest;
import com.nurierdem.vehicle_service.dto.UpdateVehicleRequest;
import com.nurierdem.vehicle_service.dto.VehicleOwnerResponse;
import com.nurierdem.vehicle_service.dto.VehicleCatalogItem;
import com.nurierdem.vehicle_service.dto.VehicleResponse;
import com.nurierdem.vehicle_service.security.AccountAccess;
import com.nurierdem.vehicle_service.service.VehicleService;
import com.nurierdem.vehicle_service.service.MaintenancePlanService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {
    private final AccountAccess access;
    private final VehicleService vehicleService;
    private final MaintenancePlanService maintenancePlanService;

    public VehicleController(VehicleService vehicleService, MaintenancePlanService maintenancePlanService, AccountAccess access) {
        this.access = access;
        this.vehicleService = vehicleService;
        this.maintenancePlanService = maintenancePlanService;
    }

    @PostMapping
    public ResponseEntity<VehicleResponse> createVehicle(@Valid @RequestBody CreateVehicleRequest request){
        VehicleResponse response = vehicleService.createVehicle(request, access.current().user());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping({"", "/", "/service", "/service/"})
    public List<VehicleResponse> getVehicles(@RequestParam(value = "ownerId", required = false) Long ownerId) {
        if (ownerId != null) {
            access.requireSelf(ownerId);
            return vehicleService.getVehiclesByOwner(ownerId);
        }
        return vehicleService.getVisibleVehicles(access.current().user());
    }

    @GetMapping({"/{id:[0-9]+}", "/{id:[0-9]+}/", "/service/{id:[0-9]+}", "/service/{id:[0-9]+}/"})
    public VehicleResponse getVehicleById(@PathVariable("id") Long id,
            @RequestParam(value = "ownerId", required = false) Long ownerId) {
        if (ownerId != null) {
            access.requireSelf(ownerId);
            return vehicleService.getVehicleById(id, ownerId);
        }
        var operator = access.current().user();
        return switch (operator.role()) {
            case ADMIN -> vehicleService.getServiceVehicle(id);
            case STAFF -> vehicleService.getStaffVehicle(id, operator.id());
            case USER -> vehicleService.getVehicleById(id, operator.id());
        };
    }

    @GetMapping("/service/catalog")
    public List<VehicleCatalogItem> getStaffCatalog() {
        return vehicleService.getStaffCatalog(access.current().user().id());
    }

    @GetMapping("/service/catalog/{id:[0-9]+}")
    public VehicleResponse getStaffCatalogVehicle(@PathVariable("id") Long id) {
        return vehicleService.getStaffCatalogVehicle(id, access.current().user().id());
    }

    @GetMapping("/owners")
    public ResponseEntity<List<VehicleOwnerResponse>> getVehicleOwners() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(vehicleService.getVehicleOwners(access.current().user()));
    }

    @GetMapping("/service/lookup")
    public VehicleResponse lookupServiceVehicle(@RequestParam("plate") String plate) {
        return vehicleService.lookupServiceVehicle(plate, access.current().user());
    }

    @GetMapping("/service/{id}/maintenance-plan")
    public MaintenancePlanResponse getServiceMaintenancePlan(@PathVariable("id") Long id) {
        return maintenancePlanService.getServicePlan(id);
    }

    @PutMapping("/{id:[0-9]+}/mileage")
    public VehicleResponse updateMileage(@PathVariable("id") Long id, @Valid @RequestBody UpdateMileageRequest request) {
        return vehicleService.updateMileage(id, request.currentMileage().intValueExact(), access.current().user());
    }

    @PutMapping("/service/{id}")
    public VehicleResponse updateServiceVehicle(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateVehicleRequest request) {
        return vehicleService.updateServiceVehicle(id, request);
    }

    @GetMapping("/{id}/maintenance-plan")
    public MaintenancePlanResponse getOwnerMaintenancePlan(
            @PathVariable("id") Long id, @RequestParam("ownerId") Long ownerId) {
        access.requireSelf(ownerId);
        return maintenancePlanService.getOwnerPlan(id, ownerId);
    }

    @PutMapping("/{id}")
    public VehicleResponse updateVehicle(@PathVariable("id") Long id, @RequestParam("ownerId") Long ownerId, @Valid @RequestBody UpdateVehicleRequest request){
        access.requireSelf(ownerId);
        return vehicleService.updateVehicle(id,ownerId,request);
    }

    @DeleteMapping("/{id:[0-9]+}")
    public ResponseEntity<Void> deleteVehicle(@PathVariable("id") Long id) {
        vehicleService.deleteVehicle(id, access.current().user());
        return ResponseEntity.noContent().build();
    }
}
