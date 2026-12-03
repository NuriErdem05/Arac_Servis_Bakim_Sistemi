package com.nurierdem.vehicle_service.controller;

import com.nurierdem.vehicle_service.security.AccountAccess;
import com.nurierdem.vehicle_service.service.AppointmentCalendar;
import com.nurierdem.vehicle_service.service.AppointmentCalendar.AvailableTime;
import com.nurierdem.vehicle_service.service.AppointmentCalendar.Period;
import com.nurierdem.vehicle_service.service.AppointmentCalendar.Slot;
import com.nurierdem.vehicle_service.service.AppointmentCalendar.Staff;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/appointment-calendar")
public class AppointmentCalendarController {
    private final AppointmentCalendar calendar;
    private final AccountAccess access;

    public AppointmentCalendarController(AppointmentCalendar calendar, AccountAccess access) {
        this.calendar = calendar;
        this.access = access;
    }

    @GetMapping("/available")
    public ResponseEntity<List<AvailableTime>> available() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(calendar.available());
    }

    @GetMapping("/staff")
    public List<Staff> staff() {
        return calendar.staff(access.current().user());
    }

    @GetMapping("/staff/{staffId}/slots")
    public List<Slot> slots(@PathVariable("staffId") Long staffId) {
        return calendar.calendar(access.current().user(), staffId);
    }

    @PostMapping("/staff/{staffId}/slots")
    @ResponseStatus(HttpStatus.CREATED)
    public void publish(@PathVariable("staffId") Long staffId, @Valid @RequestBody Period period) {
        calendar.publish(access.current().user(), staffId, period);
    }

    @DeleteMapping("/staff/{staffId}/slots/{slotId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@PathVariable("staffId") Long staffId, @PathVariable("slotId") Long slotId) {
        calendar.withdraw(access.current().user(), staffId, slotId);
    }
}
