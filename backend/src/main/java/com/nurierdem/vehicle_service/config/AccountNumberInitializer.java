package com.nurierdem.vehicle_service.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@DependsOn("entityManagerFactory")
public class AccountNumberInitializer implements InitializingBean {
    private final JdbcTemplate database;
    private final TransactionTemplate transaction;

    public AccountNumberInitializer(JdbcTemplate database, PlatformTransactionManager transactionManager) {
        this.database = database;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public void afterPropertiesSet() throws IOException {
        String migration = new ClassPathResource("db/account-numbers.sql").getContentAsString(StandardCharsets.UTF_8);
        transaction.executeWithoutResult(status -> {
            database.execute("SELECT pg_advisory_xact_lock(73102)");
            database.execute(migration);
        });
    }
}
