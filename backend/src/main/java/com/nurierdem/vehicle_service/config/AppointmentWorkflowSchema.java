package com.nurierdem.vehicle_service.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class AppointmentWorkflowSchema implements ApplicationRunner {
    private final JdbcTemplate database;

    public AppointmentWorkflowSchema(JdbcTemplate database) {
        this.database = database;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        var migration = new ClassPathResource("db/appointment-workflow.sql");
        database.execute(migration.getContentAsString(StandardCharsets.UTF_8));
    }
}
