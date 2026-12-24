package com.nurierdem.vehicle_service;

import com.nurierdem.vehicle_service.entity.*;
import com.nurierdem.vehicle_service.enums.*;
import com.nurierdem.vehicle_service.repository.*;
import com.nurierdem.vehicle_service.service.JwtService;
import com.nurierdem.vehicle_service.service.MaintenancePlanService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.UUID;

import static com.nurierdem.vehicle_service.enums.AppointmentStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfSystemProperty(named = "test.db.url", matches = "jdbc:postgresql://127[.]0[.]0[.]1:[0-9]{1,5}/vehicle_service_test")
@SpringBootTest(properties = {"spring.jpa.hibernate.ddl-auto=update", "spring.jpa.open-in-view=false",
        "APP_JWT_SECRET=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="})
class RecordDeletionIntegrationTest {
    private static final String URL = System.getProperty("test.db.url");
    private static final String USER = System.getenv().getOrDefault("SCENARIO_DB_USER", "backend_test");
    private static final String PASSWORD = System.getenv().getOrDefault("SCENARIO_DB_PASSWORD", "");
    private static final String SCHEMA = "deletion_" + UUID.randomUUID().toString().replace("-", "");

    @Autowired UserRepository users;
    @Autowired VehicleRepository vehicles;
    @Autowired AppointmentRepository appointments;
    @Autowired AppointmentSlotRepository slots;
    @Autowired ServiceRecordRepository records;
    @Autowired MaintenancePlanService plans;
    @Autowired JwtService tokens;
    private MockMvc api;
    private User owner, staff, admin;
    private Vehicle vehicle;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) throws Exception {
        execute("CREATE SCHEMA " + SCHEMA);
        registry.add("spring.datasource.url", () -> URL + "?currentSchema=" + SCHEMA);
        registry.add("spring.datasource.username", () -> USER);
        registry.add("spring.datasource.password", () -> PASSWORD);
    }

    @AfterAll
    static void cleanup() throws Exception {
        execute("DROP SCHEMA " + SCHEMA + " CASCADE");
    }

    private static void execute(String sql) throws Exception {
        try (var connection = DriverManager.getConnection(URL, USER, PASSWORD);
             var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @BeforeEach
    void setup(@Autowired WebApplicationContext context,
               @Autowired @Qualifier("springSecurityFilterChain") Filter security) {
        api = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        owner = account(UserRole.USER);
        staff = account(UserRole.STAFF);
        admin = account(UserRole.ADMIN);
        vehicle = new Vehicle();
        vehicle.setOwner(owner);
        vehicle.setPlate("58ABC" + owner.getId());
        vehicle.setBrand("Test");
        vehicle.setModel("Sedan");
        vehicle.setModelYear(2020);
        vehicle.setFuelType(FuelType.GASOLINE);
        vehicle.setCurrentMileage(10000);
        vehicle.setReportedMileage(10000);
        vehicle = vehicles.saveAndFlush(vehicle);
    }

    @Test
    void customerCanOnlyRemoveOwnUnusedVehicle() throws Exception {
        String path = "/api/vehicles/" + vehicle.getId();
        api.perform(delete(path)).andExpect(status().isUnauthorized());
        remove(account(UserRole.USER), path + "?ownerId=" + owner.getId(), 404);
        remove(owner, path, 204);
        assertThat(vehicles.existsById(vehicle.getId())).isFalse();
        remove(owner, path, 404);
    }

    @Test
    void staffCanRemoveUnassignedVehiclesWithoutGainingAccessToPrivateDetails() throws Exception {
        vehicle.setRegistrationNumber("AB123456");
        vehicle.setEngineInfo("1.6");
        vehicle.setReportedMileageDate(LocalDate.now());
        vehicles.saveAndFlush(vehicle);
        String catalog = "/api/vehicles/service/catalog";
        String token = "Bearer " + tokens.createAccessToken(staff);
        String path = "/api/vehicles/" + vehicle.getId();
        api.perform(get(catalog).header("Authorization", "Bearer " + tokens.createAccessToken(owner)))
                .andExpect(status().isForbidden());
        api.perform(get(catalog).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(vehicle.getId()))
                .andExpect(jsonPath("$[0].canViewDetails").value(false))
                .andExpect(jsonPath("$[0].currentMileage").value(10000))
                .andExpect(jsonPath("$[0].ownerName").value(owner.getFullName()))
                .andExpect(jsonPath("$[0].fuelType").value("GASOLINE"))
                .andExpect(jsonPath("$[0].ownerId").doesNotExist())
                .andExpect(jsonPath("$[0].registrationNumber").doesNotExist());
        String detail = catalog + "/" + vehicle.getId();
        api.perform(get(detail).header("Authorization", "Bearer " + tokens.createAccessToken(owner)))
                .andExpect(status().isForbidden());
        api.perform(get(detail).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(vehicle.getId()))
                .andExpect(jsonPath("$.owner.fullName").value(owner.getFullName()))
                .andExpect(jsonPath("$.owner.accountNumber").doesNotExist())
                .andExpect(jsonPath("$.ownerId").doesNotExist())
                .andExpect(jsonPath("$.fuelType").value("GASOLINE"))
                .andExpect(jsonPath("$.engineInfo").value("1.6"))
                .andExpect(jsonPath("$.currentMileage").value(10000))
                .andExpect(jsonPath("$.mileageUpdatedOn").value(LocalDate.now().toString()))
                .andExpect(jsonPath("$.registrationNumber").doesNotExist())
                .andExpect(jsonPath("$.canViewHistory").value(false));
        api.perform(get(path).header("Authorization", token)).andExpect(status().isForbidden());
        remove(staff, path, 204);
        assertThat(vehicles.existsById(vehicle.getId())).isFalse();
    }

    @Test
    void staffCatalogKeepsZeroMileageAndRespectsRegistrationAndHistoryScope() throws Exception {
        vehicle.setCurrentMileage(0);
        vehicle.setReportedMileage(0);
        vehicle.setRegisteredByStaff(staff);
        vehicle.setRegistrationNumber("CD123456");
        vehicles.saveAndFlush(vehicle);
        String path = "/api/vehicles/service/catalog/" + vehicle.getId();
        String token = "Bearer " + tokens.createAccessToken(staff);
        api.perform(get(path).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentMileage").value(0))
                .andExpect(jsonPath("$.registrationNumber").value("CD123456"))
                .andExpect(jsonPath("$.canViewHistory").value(false));
        appointment(CONFIRMED);
        api.perform(get(path).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canViewHistory").value(true));
        vehicle.setArchived(true);
        vehicles.saveAndFlush(vehicle);
        api.perform(get(path).header("Authorization", token)).andExpect(status().isNotFound());
    }

    @Test
    void staffCanRemoveAnAdminVehicleButCannotEraseLinkedHistory() throws Exception {
        vehicle.setOwner(admin);
        vehicles.saveAndFlush(vehicle);
        String path = "/api/vehicles/" + vehicle.getId();
        Appointment row = appointment(PENDING);
        remove(staff, path, 409);
        remove(staff, "/api/appointments/" + row.getId(), 204);
        ServiceRecord service = record(null, 13000);
        remove(staff, path, 409);
        assertThat(records.existsById(service.getId())).isTrue();
        remove(staff, "/api/service-records/service/" + service.getId(), 204);
        remove(staff, path, 204);
    }

    @Test
    void deletingPendingRequestReleasesSlotAndUnblocksVehicle() throws Exception {
        Appointment row = appointment(PENDING);
        AppointmentSlot slot = new AppointmentSlot();
        slot.setStaff(staff);
        slot.setStartsAt(LocalDate.now().plusDays(5).atTime(10, 0));
        slot.setEndsAt(slot.getStartsAt().plusMinutes(30));
        row.setSlot(slots.saveAndFlush(slot));
        row.setAppointmentDateTime(slot.getStartsAt());
        appointments.saveAndFlush(row);
        String path = "/api/appointments/" + row.getId();
        remove(admin, "/api/vehicles/" + vehicle.getId(), 409);
        remove(account(UserRole.USER), path, 404);
        assertThat(slots.hasCapacity(slot.getId())).isFalse();
        remove(owner, path, 204);
        assertThat(slots.hasCapacity(slot.getId())).isTrue();
        remove(admin, "/api/vehicles/" + vehicle.getId(), 204);
    }

    @Test
    void confirmedAndAcceptedVisitsRequireCancellation() throws Exception {
        for (var state : new AppointmentStatus[]{CONFIRMED, ARRIVED}) {
            Appointment row = appointment(state);
            String path = "/api/appointments/" + row.getId();
            remove(admin, path, 409);
            row.setStatus(CANCELLED);
            appointments.saveAndFlush(row);
            remove(staff, path, 204);
            assertThat(appointments.existsById(row.getId())).isFalse();
        }
        String missed = "/api/appointments/" + appointment(NO_SHOW).getId();
        remove(owner, missed, 403);
        remove(admin, missed, 204);
    }

    @Test
    void onlyPerformingStaffOrAdminCanDeleteAndRestoreMaintenanceHistory() throws Exception {
        ServiceRecord first = record(null, 12000);
        ServiceRecord last = record(null, 16000);
        String path = "/api/service-records/service/" + last.getId();
        remove(owner, path, 403);
        remove(account(UserRole.STAFF), path, 404);
        remove(admin, "/api/vehicles/" + vehicle.getId(), 409);
        remove(staff, path, 204);
        assertThat(plans.getServicePlan(vehicle.getId()).schedule().lastMaintenanceMileage()).isEqualTo(12000);
        assertThat(vehicles.findById(vehicle.getId()).orElseThrow().getCurrentMileage()).isEqualTo(12000);
        remove(admin, "/api/service-records/service/" + first.getId(), 204);
        assertThat(plans.getServicePlan(vehicle.getId()).schedule()).isNull();
        assertThat(vehicles.findById(vehicle.getId()).orElseThrow().getCurrentMileage()).isEqualTo(10000);
    }

    @Test
    void deletingLinkedRecordRestoresVisitAndPreservesReportedMileage() throws Exception {
        Appointment row = appointment(COMPLETED);
        ServiceRecord item = record(row, 14000);
        vehicle.setCurrentMileage(15500);
        vehicle.setReportedMileage(15500);
        vehicles.saveAndFlush(vehicle);
        remove(admin, "/api/appointments/" + row.getId(), 409);
        assertThat(records.existsById(item.getId())).isTrue();
        remove(admin, "/api/service-records/service/" + item.getId(), 204);
        assertThat(appointments.findById(row.getId()).orElseThrow().getStatus()).isEqualTo(CONFIRMED);
        assertThat(vehicles.findById(vehicle.getId()).orElseThrow().getCurrentMileage()).isEqualTo(15500);
    }

    @Test
    void restoringAcceptedVehicleCannotCreateTwoOpenAdmissions() throws Exception {
        Appointment row = appointment(COMPLETED);
        row.setArrivedAt(row.getAppointmentDateTime());
        appointments.saveAndFlush(row);
        String path = "/api/service-records/service/" + record(row, 15000).getId();
        Appointment other = appointment(ARRIVED);
        remove(admin, path, 409);
        assertThat(records.existsByAppointment_Id(row.getId())).isTrue();
        other.setStatus(CANCELLED);
        appointments.saveAndFlush(other);
        remove(staff, path, 204);
        assertThat(appointments.findById(row.getId()).orElseThrow().getStatus()).isEqualTo(ARRIVED);
    }

    private void remove(User user, String path, int expected) throws Exception {
        api.perform(delete(path).header("Authorization", "Bearer " + tokens.createAccessToken(user)))
                .andExpect(status().is(expected));
    }

    private User account(UserRole role) {
        User user = new User();
        user.setRole(role);
        user.setFullName(role.name());
        user.setEmail(UUID.randomUUID() + "@example.test");
        user.setPasswordHash(UUID.randomUUID().toString());
        return users.saveAndFlush(user);
    }

    private Appointment appointment(AppointmentStatus status) {
        Appointment row = new Appointment();
        row.setVehicle(vehicle);
        row.setStatus(status);
        row.setRequestDescription("Maintenance");
        row.setAppointmentDateTime(LocalDate.now().minusDays(1).atTime(9, 0));
        if (status != PENDING) row.setAssignedStaff(staff);
        return appointments.saveAndFlush(row);
    }

    private ServiceRecord record(Appointment row, int mileage) {
        ServiceRecord item = new ServiceRecord();
        item.setVehicle(vehicle);
        item.setPerformedBy(staff);
        item.setServiceDate(LocalDate.now());
        item.setServiceType(ServiceType.MAINTENANCE);
        item.setPeriodicMaintenance(true);
        item.setMileage(mileage);
        item.setDescription("Maintenance");
        item.setCost(BigDecimal.TEN);
        item.setAppointment(row);
        vehicle.setCurrentMileage(mileage);
        vehicles.saveAndFlush(vehicle);
        return records.saveAndFlush(item);
    }
}
