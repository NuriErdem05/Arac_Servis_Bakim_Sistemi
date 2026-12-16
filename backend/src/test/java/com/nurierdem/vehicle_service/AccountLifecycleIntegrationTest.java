package com.nurierdem.vehicle_service;

import com.nurierdem.vehicle_service.entity.User;
import com.nurierdem.vehicle_service.enums.UserRole;
import com.nurierdem.vehicle_service.repository.AppointmentRepository;
import com.nurierdem.vehicle_service.repository.AppointmentSlotRepository;
import com.nurierdem.vehicle_service.dto.AuthResponse.UserInfo;
import com.nurierdem.vehicle_service.repository.ServiceRecordRepository;
import com.nurierdem.vehicle_service.repository.UserRepository;
import com.nurierdem.vehicle_service.repository.VehicleRepository;
import com.nurierdem.vehicle_service.service.JwtService;
import com.nurierdem.vehicle_service.service.AppointmentCalendar;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfSystemProperty(named = "test.db.url", matches = "jdbc:postgresql://127\\.0\\.0\\.1:.*")
@SpringBootTest(properties = {
        "spring.datasource.url=${test.db.url}", "spring.datasource.username=backend_test",
        "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.open-in-view=false",
        "APP_JWT_SECRET=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class AccountLifecycleIntegrationTest {
    private static final String PASSWORD = "Deneme-Parola-78!";
    private final JsonMapper json = JsonMapper.builder().build();
    @Autowired WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") Filter springSecurity;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate database;
    @Autowired VehicleRepository vehicles;
    @Autowired AppointmentRepository appointments;
    @Autowired AppointmentSlotRepository slots;
    @Autowired AppointmentCalendar calendar;
    @Autowired ServiceRecordRepository serviceRecords;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService tokens;
    MockMvc api;
    User admin;

    @BeforeEach
    void setup() {
        serviceRecords.deleteAll();
        appointments.deleteAll();
        slots.deleteAll();
        vehicles.deleteAll();
        users.deleteAll();
        admin = new User();
        admin.setFullName("Deneme Yönetici");
        admin.setEmail("admin@example.test");
        admin.setRole(UserRole.ADMIN);
        admin.setPasswordHash(encoder.encode(PASSWORD));
        admin = users.saveAndFlush(admin);
        api = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurity).build();
    }

    @Test
    void registrationForcesCustomerRoleAndDuplicateEmailsKeepTheExistingAccount() throws Exception {
        api.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content("""
                {"fullName":"Ece Arslan","email":"Ece@Example.test","password":"Deneme-Parola-78!","role":"ADMIN"}
                """)).andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        assertThat(users.findByEmail("ece@example.test")).isPresent();

        api.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content("""
                {"fullName":"Yeni kişi","email":"ECE@EXAMPLE.test","password":"Baska-Parola-78!"}
                """)).andExpect(status().isConflict());
        assertThat(users.count()).isEqualTo(2);

        String customer = login("ECE@example.test", PASSWORD);
        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("ece@example.test"));
        api.perform(get("/api/vehicles").param("ownerId", admin.getId().toString())
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))).andExpect(status().isForbidden());
        api.perform(get("/api/vehicles/service").header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isForbidden());
        api.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isForbidden());
        api.perform(post("/api/users").header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(APPLICATION_JSON).content(accountBody("STAFF"))).andExpect(status().isForbidden());
        api.perform(post("/api/users").contentType(APPLICATION_JSON).content(accountBody("USER")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void temporaryPasswordCreatesRestrictedSessionThenReplacesItWithNormalStaffSession() throws Exception {
        String adminToken = bearer(login(admin.getEmail(), PASSWORD));
        api.perform(post("/api/users").header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(APPLICATION_JSON).content(accountBody("ADMIN"))).andExpect(status().isBadRequest());

        JsonNode managed = body(api.perform(post("/api/users").header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(APPLICATION_JSON).content(accountBody("STAFF"))).andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store")).andReturn());
        String temporary = managed.get("temporaryPassword").asString();
        Long staffId = managed.get("user").get("id").asLong();
        String pendingToken = bearer(login("staff@example.test", temporary));
        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, pendingToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mustChangePassword").value(true));
        api.perform(get("/api/appointments/assigned").param("staffId", staffId.toString())
                .header(HttpHeaders.AUTHORIZATION, pendingToken)).andExpect(status().isForbidden());

        JsonNode renewed = body(api.perform(post("/api/users/{id}/temporary-password", staffId)
                .header(HttpHeaders.AUTHORIZATION, adminToken)).andExpect(status().isOk()).andReturn());
        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, pendingToken))
                .andExpect(status().isUnauthorized());
        String currentPendingToken = bearer(login("staff@example.test", renewed.get("temporaryPassword").asString()));
        api.perform(post("/api/auth/change-password").header(HttpHeaders.AUTHORIZATION, currentPendingToken)
                .contentType(APPLICATION_JSON).content("{\"password\":\"Yedi123\"}"))
                .andExpect(status().isBadRequest());
        JsonNode activated = body(api.perform(post("/api/auth/change-password")
                .header(HttpHeaders.AUTHORIZATION, currentPendingToken).contentType(APPLICATION_JSON)
                .content("{\"password\":\"Sekiz12!\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.mustChangePassword").value(false)).andReturn());

        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, currentPendingToken))
                .andExpect(status().isUnauthorized());
        api.perform(get("/api/appointments/assigned").param("staffId", staffId.toString())
                .header(HttpHeaders.AUTHORIZATION, bearer(activated.get("accessToken").asString())))
                .andExpect(status().isOk());
        api.perform(get("/api/appointments/assigned").param("staffId", admin.getId().toString())
                .header(HttpHeaders.AUTHORIZATION, bearer(activated.get("accessToken").asString())))
                .andExpect(status().isForbidden());
        api.perform(post("/api/users/{id}/temporary-password", staffId).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    void adminCanCreateCustomerAndCurrentDatabaseRoleControlsAuthorization() throws Exception {
        String signedAsAdmin = bearer(tokens.createAccessToken(admin));
        api.perform(post("/api/users").header(HttpHeaders.AUTHORIZATION, signedAsAdmin)
                .contentType(APPLICATION_JSON).content(accountBody("USER")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.user.role").value("USER"));
        api.perform(get("/api/appointments/service").header(HttpHeaders.AUTHORIZATION, signedAsAdmin))
                .andExpect(status().isOk());

        admin.setRole(UserRole.USER);
        users.saveAndFlush(admin);
        api.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, signedAsAdmin))
                .andExpect(status().isForbidden());
        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, signedAsAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void ownerReadsMaintenanceAndDeletingOwnerPreservesTheVehicleAndRecords() throws Exception {
        User owner = saveAccount("owner@example.test", UserRole.USER);
        User other = saveAccount("other@example.test", UserRole.USER);
        User staff = saveAccount("staff@example.test", UserRole.STAFF);
        String adminToken = bearer(tokens.createAccessToken(admin));
        String ownerToken = bearer(login(owner.getEmail(), PASSWORD));
        String otherToken = bearer(tokens.createAccessToken(other));
        long vehicleId = body(api.perform(post("/api/vehicles")
                .header(HttpHeaders.AUTHORIZATION, ownerToken).contentType(APPLICATION_JSON)
                .content("""
                        {"ownerId":%d,"plate":"58ABC123","brand":"Renault","model":"Clio",
                         "modelYear":2022,"fuelType":"GASOLINE","currentMileage":45000,"registrationNumber":"AB123456"}
                        """.formatted(owner.getId())))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        LocalDateTime appointmentTime = LocalDate.now().plusDays(2).atTime(10, 0);
        calendar.publish(UserInfo.from(admin), staff.getId(), new AppointmentCalendar.Period(
                appointmentTime.toLocalDate(), appointmentTime.toLocalTime(), appointmentTime.plusMinutes(30).toLocalTime()));
        long appointmentId = body(api.perform(post("/api/appointments")
                .header(HttpHeaders.AUTHORIZATION, ownerToken).contentType(APPLICATION_JSON)
                .content("""
                        {"vehicleId":%d,"ownerId":%d,"appointmentDateTime":"%s","requestDescription":"Periyodik bakım"}
                        """.formatted(vehicleId, owner.getId(), appointmentTime)))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        api.perform(post("/api/service-records/service")
                .header(HttpHeaders.AUTHORIZATION, adminToken).contentType(APPLICATION_JSON)
                .content("""
                        {"vehicleId":%d,"performedById":%d,"serviceType":"MAINTENANCE",
                         "serviceDate":"%s","mileage":46000,"description":"Yağ bakımı","cost":800}
                        """.formatted(vehicleId, staff.getId(), LocalDate.now())))
                .andExpect(status().isCreated());

        api.perform(get("/api/vehicles/{id}/service-records", vehicleId)
                .param("ownerId", owner.getId().toString()).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].description").value("Yağ bakımı"))
                .andExpect(jsonPath("$[0].mileage").value(46000));
        api.perform(get("/api/vehicles/{id}/service-records", vehicleId)
                .param("ownerId", other.getId().toString()).header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isNotFound());
        api.perform(get("/api/vehicles/{id}/service-records", vehicleId)
                .param("ownerId", owner.getId().toString()).header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isForbidden());
        api.perform(delete("/api/users/{id}", owner.getId()).header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isForbidden());
        api.perform(delete("/api/users/{id}", admin.getId()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isForbidden());
        api.perform(delete("/api/users/{id}", owner.getId()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNoContent());
        api.perform(delete("/api/users/{id}", owner.getId()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNoContent());
        api.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.email == 'owner@example.test')]").isEmpty());
        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isUnauthorized());
        api.perform(post("/api/auth/login").contentType(APPLICATION_JSON)
                .content(json.createObjectNode().put("email", owner.getEmail()).put("password", PASSWORD).toString()))
                .andExpect(status().isUnauthorized());
        api.perform(post("/api/users/{id}/temporary-password", owner.getId()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNotFound());
        api.perform(get("/api/vehicles/{id}/service-records/service", vehicleId)
                .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].description").value("Yağ bakımı"));
        api.perform(get("/api/appointments/service/{id}", appointmentId)
                .header(HttpHeaders.AUTHORIZATION, adminToken)).andExpect(status().isOk());
        assertThat(users.findById(owner.getId()).orElseThrow().isArchived()).isTrue();
    }

    @Test
    void profilesRequireCurrentPasswordAndAllRolesCanChangeItToEightCharacters() throws Exception {
        User customer = saveAccount("profile-customer@example.test", UserRole.USER);
        User staff = saveAccount("profile-staff@example.test", UserRole.STAFF);
        for (User account : new User[]{admin, staff, customer}) {
            String token = bearer(tokens.createAccessToken(account));
            api.perform(post("/api/auth/profile/password").header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(APPLICATION_JSON).content(passwordChange(PASSWORD, "Yedi123")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.newPassword").exists());
            api.perform(post("/api/auth/profile/password").header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(APPLICATION_JSON).content(passwordChange("Yanlış", "Sekiz12!")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Mevcut şifre hatalı."));
            String newToken = body(api.perform(post("/api/auth/profile/password")
                    .header(HttpHeaders.AUTHORIZATION, token).contentType(APPLICATION_JSON)
                    .content(passwordChange(PASSWORD, "Sekiz12!")))
                    .andExpect(status().isOk()).andReturn()).get("accessToken").asString();
            api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isUnauthorized());
            api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(newToken)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.role").value(account.getRole().name()));
            login(account.getEmail(), "Sekiz12!");
        }
    }

    @Test
    void eightCharacterRegistrationAndCustomerSelfClosureAreScopedToTheSignedInAccount() throws Exception {
        String email = "self-close@example.test";
        api.perform(post("/api/auth/register").contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Test\",\"email\":\"" + email + "\",\"password\":\"Yedi123\"}"))
                .andExpect(status().isBadRequest());
        api.perform(post("/api/auth/register").contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Test\",\"email\":\"" + email + "\",\"password\":\"Sekiz12!\"}"))
                .andExpect(status().isCreated());
        User customer = users.findByEmail(email).orElseThrow();
        User staff = saveAccount("staff-protected@example.test", UserRole.STAFF);
        String customerToken = bearer(login(email, "Sekiz12!"));

        api.perform(post("/api/auth/close-account").header(HttpHeaders.AUTHORIZATION, customerToken)
                .contentType(APPLICATION_JSON).content("{\"currentPassword\":\"Yanlış\"}"))
                .andExpect(status().isBadRequest());
        assertThat(users.findById(customer.getId()).orElseThrow().isArchived()).isFalse();
        for (User protectedAccount : new User[]{admin, staff}) {
            api.perform(post("/api/auth/close-account")
                    .header(HttpHeaders.AUTHORIZATION, bearer(tokens.createAccessToken(protectedAccount)))
                    .contentType(APPLICATION_JSON).content("{\"currentPassword\":\"" + PASSWORD + "\"}"))
                    .andExpect(status().isForbidden());
        }

        api.perform(post("/api/auth/close-account").header(HttpHeaders.AUTHORIZATION, customerToken)
                .contentType(APPLICATION_JSON).content("{\"currentPassword\":\"Sekiz12!\",\"id\":" + staff.getId() + "}"))
                .andExpect(status().isNoContent());
        assertThat(users.findById(customer.getId()).orElseThrow().isArchived()).isTrue();
        assertThat(users.findById(staff.getId()).orElseThrow().isArchived()).isFalse();
        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, customerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void calendarCapacityIsIndependentOfAssignmentAndStaffRunsTheWorkflow() throws Exception {
        User owner = saveAccount("calendar-owner@example.test", UserRole.USER);
        User staff = saveAccount("calendar-staff@example.test", UserRole.STAFF);
        User colleague = saveAccount("calendar-other@example.test", UserRole.STAFF);
        String adminToken = bearer(tokens.createAccessToken(admin));
        String ownerToken = bearer(tokens.createAccessToken(owner));
        String staffToken = bearer(tokens.createAccessToken(staff));
        String colleagueToken = bearer(tokens.createAccessToken(colleague));
        String day = LocalDate.now().plusDays(2).toString();
        String period = """
                {"day":"%s","start":"10:00","end":"11:00"}
                """.formatted(day);
        String staffPath = "/api/appointment-calendar/staff/{id}/slots";
        String available = "/api/appointment-calendar/available";
        String assignable = "/api/appointments/service/{id}/assignable-staff";
        String appointmentStatus = "/api/appointments/{id}/status";

        api.perform(get(available).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        api.perform(get("/api/appointment-calendar/staff").header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(staff.getId()));
        api.perform(post(staffPath, staff.getId()).header(HttpHeaders.AUTHORIZATION, ownerToken)
                .contentType(APPLICATION_JSON).content(period)).andExpect(status().isForbidden());
        api.perform(post(staffPath, colleague.getId()).header(HttpHeaders.AUTHORIZATION, staffToken)
                .contentType(APPLICATION_JSON).content(period)).andExpect(status().isForbidden());
        api.perform(post(staffPath, staff.getId()).header(HttpHeaders.AUTHORIZATION, staffToken)
                .contentType(APPLICATION_JSON).content(period.replace("10:00", "03:00")))
                .andExpect(status().isBadRequest());
        api.perform(post(staffPath, staff.getId()).header(HttpHeaders.AUTHORIZATION, staffToken)
                .contentType(APPLICATION_JSON).content(period)).andExpect(status().isCreated());
        api.perform(post(staffPath, staff.getId()).header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(APPLICATION_JSON).content(period)).andExpect(status().isConflict());
        api.perform(post(staffPath, colleague.getId()).header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(APPLICATION_JSON).content(period)).andExpect(status().isCreated());

        api.perform(get(available).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].start").value(day + "T10:00:00"))
                .andExpect(jsonPath("$[0].id").doesNotExist())
                .andExpect(jsonPath("$[0].staffId").doesNotExist())
                .andExpect(jsonPath("$[0].staffName").doesNotExist());
        long slotId = body(api.perform(get(staffPath, staff.getId()).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andReturn()).get(0).get("id").asLong();
        long colleagueSlot = body(api.perform(get(staffPath, colleague.getId()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk()).andReturn()).get(0).get("id").asLong();
        String vehicle = """
                {"ownerId":%d,"plate":"%s","brand":"Renault","model":"Clio",
                 "modelYear":2022,"fuelType":"GASOLINE","currentMileage":45000,"registrationNumber":"AB123456"}
                """;
        long vehicleId = body(api.perform(post("/api/vehicles").header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content(vehicle.formatted(owner.getId(), "58CAL123")))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        long secondVehicleId = body(api.perform(post("/api/vehicles").header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content(vehicle.formatted(owner.getId(), "58CAL124")))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        String booking = """
                {"ownerId":%d,"vehicleId":%d,"appointmentDateTime":"%s","requestDescription":"Bakım"}
                """;
        String start = day + "T10:00:00";
        long id = body(api.perform(post("/api/appointments").header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content(booking.formatted(owner.getId(), vehicleId, start)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignedStaffId").doesNotExist())
                .andExpect(jsonPath("$.assignedStaffName").doesNotExist())
                .andExpect(jsonPath("$.slotId").value(slotId))
                .andExpect(jsonPath("$.status").value("PENDING")).andReturn()).get("id").asLong();
        api.perform(post("/api/appointments").header(HttpHeaders.AUTHORIZATION, ownerToken)
                .contentType(APPLICATION_JSON).content(booking.formatted(owner.getId(), vehicleId, start)))
                .andExpect(status().isConflict());
        api.perform(get(available).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        api.perform(delete(staffPath + "/{slotId}", staff.getId(), slotId)
                        .header(HttpHeaders.AUTHORIZATION, staffToken)).andExpect(status().isConflict());
        long secondId = body(api.perform(post("/api/appointments").header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content(booking.formatted(owner.getId(), secondVehicleId, start)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.slotId").value(colleagueSlot))
                .andReturn()).get("id").asLong();
        api.perform(get(available).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].start").value(day + "T10:30:00"));
        api.perform(get("/api/appointments/assigned").header(HttpHeaders.AUTHORIZATION, colleagueToken)
                        .param("staffId", colleague.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        String vehicleDetail = "/api/vehicles/service/{id}";
        api.perform(get(vehicleDetail, vehicleId).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.fullName").value(owner.getFullName()))
                .andExpect(jsonPath("$.owner.accountNumber").value(owner.getAccountNumber()));
        api.perform(get("/api/vehicles/{id}", vehicleId).header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .param("ownerId", owner.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.owner.fullName").value(owner.getFullName()));
        api.perform(get(vehicleDetail, vehicleId).header(HttpHeaders.AUTHORIZATION, colleagueToken))
                .andExpect(status().isForbidden());
        api.perform(get(assignable, id).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isForbidden());
        api.perform(get("/api/appointments/service").header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        api.perform(put(appointmentStatus, id).header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());
        api.perform(put(appointmentStatus, id).header(HttpHeaders.AUTHORIZATION, staffToken)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assignedStaffId").value(staff.getId()));
        api.perform(get(assignable, id).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        api.perform(put("/api/appointments/{id}/staff", id).header(HttpHeaders.AUTHORIZATION, staffToken)
                        .contentType(APPLICATION_JSON).content("{\"staffId\":" + colleague.getId() + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.slotId").value(slotId))
                .andExpect(jsonPath("$.assignedStaffId").value(colleague.getId()));
        api.perform(get(vehicleDetail, vehicleId).header(HttpHeaders.AUTHORIZATION, colleagueToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.fullName").value(owner.getFullName()))
                .andExpect(jsonPath("$.owner.accountNumber").value(owner.getAccountNumber()));
        api.perform(get(vehicleDetail, vehicleId).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isForbidden());
        api.perform(get("/api/vehicles/service").header(HttpHeaders.AUTHORIZATION, colleagueToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(vehicleId));
        api.perform(get(vehicleDetail, secondVehicleId).header(HttpHeaders.AUTHORIZATION, colleagueToken))
                .andExpect(status().isForbidden());
        api.perform(put(vehicleDetail, vehicleId).header(HttpHeaders.AUTHORIZATION, colleagueToken))
                .andExpect(status().isForbidden());
        api.perform(get("/api/appointments/{id}", id).header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .param("ownerId", owner.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assignedStaffName").value(colleague.getFullName()));
        api.perform(get("/api/appointments/assigned").header(HttpHeaders.AUTHORIZATION, colleagueToken)
                        .param("staffId", colleague.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        api.perform(put(appointmentStatus, secondId).header(HttpHeaders.AUTHORIZATION, staffToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\",\"staffId\":" + colleague.getId() + "}"))
                .andExpect(status().isConflict());
        api.perform(get("/api/appointments/service/{id}", secondId).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.assignedStaffId").doesNotExist());
        String moved = "{\"appointmentDateTime\":\"" + day + "T10:30:00\"}";
        api.perform(put("/api/appointments/{id}/time", secondId).header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content(moved))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.appointmentDateTime").value(day + "T10:30:00"));
        api.perform(put(appointmentStatus, secondId).header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk());
        api.perform(delete("/api/users/{id}", colleague.getId()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNoContent());
        api.perform(get("/api/appointments/service/{id}", id).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.assignedStaffId").doesNotExist()).andExpect(jsonPath("$.slotId").value(slotId));
        api.perform(get(available).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].start").value(day + "T10:30:00"));
    }

    @Test
    void staffBooksConfirmedForCustomerAndCorrectsOnlyOwnWalkInRecord() throws Exception {
        User owner = saveAccount("booking-owner@example.test", UserRole.USER);
        User unrelated = saveAccount("unrelated-owner@example.test", UserRole.USER);
        User staff = saveAccount("service-operator@example.test", UserRole.STAFF);
        User colleague = saveAccount("service-colleague@example.test", UserRole.STAFF);
        String adminToken = bearer(tokens.createAccessToken(admin));
        String staffToken = bearer(tokens.createAccessToken(staff));
        String ownerToken = bearer(tokens.createAccessToken(owner));
        long vehicleId = createListVehicle(adminToken, owner.getId(), "58JOB123");
        var time = LocalDate.now().plusDays(2).atTime(10, 0);
        calendar.publish(UserInfo.from(staff), staff.getId(), new AppointmentCalendar.Period(
                time.toLocalDate(), time.toLocalTime(), time.plusMinutes(30).toLocalTime()));
        api.perform(get("/api/vehicles/service/lookup").param("plate", "58 job 123")
                        .header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(vehicleId));
        String reservation = """
                {"ownerId":%d,"vehicleId":%d,"appointmentDateTime":"%s","requestDescription":"Bakım","confirmed":true}
                """.formatted(owner.getId(), vehicleId, time);
        api.perform(post("/api/appointments").header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(APPLICATION_JSON).content(reservation)).andExpect(status().isForbidden());
        long id = body(api.perform(post("/api/appointments").header(HttpHeaders.AUTHORIZATION, staffToken)
                        .contentType(APPLICATION_JSON).content(reservation))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.assignedStaffId").value(staff.getId())).andReturn()).get("id").asLong();
        api.perform(put("/api/appointments/{id}/status", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokens.createAccessToken(unrelated)))
                        .contentType(APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isNotFound());

        String job = """
                {"vehicleId":%d,"performedById":%d,"serviceType":"REPAIR","serviceDate":"%s",
                 "mileage":56000,"description":"Fren kontrolü","cost":100}
                """.formatted(vehicleId, staff.getId(), LocalDate.now());
        long recordId = body(api.perform(post("/api/service-records").header(HttpHeaders.AUTHORIZATION, staffToken)
                        .contentType(APPLICATION_JSON).content(job))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.appointmentId").isEmpty())
                .andReturn()).get("id").asLong();
        api.perform(put("/api/service-records/service/{id}", recordId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokens.createAccessToken(colleague)))
                        .contentType(APPLICATION_JSON).content(job)).andExpect(status().isNotFound());
        api.perform(put("/api/service-records/service/{id}", recordId).header(HttpHeaders.AUTHORIZATION, staffToken)
                        .contentType(APPLICATION_JSON).content(job.replace("56000", "55500")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mileage").value(55500));
    }

    @Test
    void staffVehicleListAndDetailUseTheSameScope() throws Exception {
        User staff = saveAccount("list-staff@example.test", UserRole.STAFF);
        User customer = saveAccount("list-owner@example.test", UserRole.USER);
        String staffToken = bearer(tokens.createAccessToken(staff));
        String adminToken = bearer(tokens.createAccessToken(admin));
        String base = "/api/vehicles/service";
        long own = createListVehicle(adminToken, staff.getId(), "58LST101");
        long created = createListVehicle(staffToken, customer.getId(), "58LST102");
        long unrelated = createListVehicle(adminToken, customer.getId(), "58LST103");
        var result = api.perform(get(base).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(created)).andExpect(jsonPath("$[1].id").value(own))
                .andReturn();
        assertThat(body(result).get(0).has("registrationNumber")).isFalse();
        api.perform(get(base + "/{id}", created).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrationNumber").value("AB123456"))
                .andExpect(jsonPath("$.canViewHistory").value(false));
        api.perform(get(base + "/{id}", unrelated).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isForbidden());
        api.perform(get(base).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
        database.update("update vehicles set archived=true where id=?", created);
        api.perform(get(base).header(HttpHeaders.AUTHORIZATION, staffToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    private long createListVehicle(String token, long owner, String plate) throws Exception {
        String request = """
                {"ownerId":%d,"plate":"%s","brand":"Toyota","model":"Corolla","modelYear":2020,
                 "fuelType":"GASOLINE","currentMileage":50000,"registrationNumber":"ab 123456"}
                """.formatted(owner, plate);
        return body(api.perform(post("/api/vehicles").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
    }

    @Test
    void registrationNumberIsRequiredAndLegacyVehiclesCanBeCompleted() throws Exception {
        User customer = saveAccount("document-owner@example.test", UserRole.USER);
        String token = bearer(tokens.createAccessToken(customer));
        var payload = json.createObjectNode().put("ownerId", customer.getId()).put("plate", "58BLG101")
                .put("brand", "Toyota").put("model", "Corolla").put("modelYear", 2020)
                .put("fuelType", "GASOLINE").put("currentMileage", 50000);
        api.perform(post("/api/vehicles").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content(payload.toString())).andExpect(status().isBadRequest());
        long id = createListVehicle(token, customer.getId(), "58BLG101");
        database.update("update vehicles set registration_number=null where id=?", id);
        String detail = "/api/vehicles/{id}";
        String owner = customer.getId().toString();
        api.perform(get(detail, id).param("ownerId", owner).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrationNumber").doesNotExist());
        payload.remove("ownerId");
        for (String invalid : new String[] {"   ", "AB#42"}) {
            payload.put("registrationNumber", invalid);
            api.perform(put(detail, id).param("ownerId", owner).header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(APPLICATION_JSON).content(payload.toString())).andExpect(status().isBadRequest());
        }
        payload.put("registrationNumber", "cd 000321");
        api.perform(put(detail, id).param("ownerId", owner).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content(payload.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrationNumber").value("CD000321"));
        assertThat(vehicles.findById(id).orElseThrow().getRegistrationNumber()).isEqualTo("CD000321");
    }

    @Test
    void accountNumbersKeepTheirRolePrefixBeyondFourDigits() throws Exception {
        User staff = saveAccount("number-staff@example.test", UserRole.STAFF);
        assertThat(admin.getAccountNumber()).matches("1[0-9]{3,}");
        assertThat(staff.getAccountNumber()).matches("2[0-9]{3,}");
        database.queryForObject("SELECT setval('customer_account_number_seq', 998)", Long.class);

        api.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content("""
                {"fullName":"Numara Testi","email":"number-first@example.test","password":"Deneme-Parola-78!"}
                """)).andExpect(status().isCreated()).andExpect(jsonPath("$.accountNumber").value("3999"));
        api.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content("""
                {"fullName":"Sınır Testi","email":"number-next@example.test","password":"Deneme-Parola-78!"}
                """)).andExpect(status().isCreated()).andExpect(jsonPath("$.accountNumber").value("31000"));

        User previous = users.findByEmail("number-first@example.test").orElseThrow();
        String adminToken = bearer(tokens.createAccessToken(admin));
        api.perform(delete("/api/users/{id}", previous.getId()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNoContent());
        User next = saveAccount("number-third@example.test", UserRole.USER);
        assertThat(next.getAccountNumber()).isEqualTo("31001");
        assertThat(users.findById(previous.getId()).orElseThrow().getAccountNumber()).isEqualTo("3999");

        String customerToken = bearer(login("number-next@example.test", PASSWORD));
        api.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, customerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accountNumber").value("31000"));
    }

    private String passwordChange(String currentPassword, String newPassword) {
        return json.createObjectNode().put("currentPassword", currentPassword).put("newPassword", newPassword).toString();
    }

    private User saveAccount(String email, UserRole role) {
        User user = new User();
        user.setFullName(role.name());
        user.setEmail(email);
        user.setRole(role);
        user.setPasswordHash(encoder.encode(PASSWORD));
        return users.saveAndFlush(user);
    }

    private String accountBody(String role) {
        return """
                {"fullName":"Deneme Hesabı","email":"staff@example.test","role":"%s"}
                """.formatted(role);
    }

    private String login(String email, String password) throws Exception {
        return body(api.perform(post("/api/auth/login").contentType(APPLICATION_JSON)
                .content(json.createObjectNode().put("email", email).put("password", password).toString()))
                .andExpect(status().isOk()).andReturn()).get("accessToken").asString();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
