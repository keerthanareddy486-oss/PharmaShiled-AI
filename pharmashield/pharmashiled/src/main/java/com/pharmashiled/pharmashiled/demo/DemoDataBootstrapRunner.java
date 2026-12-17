package com.pharmashiled.pharmashiled.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
@ConditionalOnProperty(prefix = "pharmashield.demo-data", name = "enabled", havingValue = "true")
public class DemoDataBootstrapRunner implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(DemoDataBootstrapRunner.class);
    private final DemoDataSeeder seeder;
    private final boolean dryRun;

    public DemoDataBootstrapRunner(
            DemoDataSeeder seeder,
            @Value("${pharmashield.demo-data.dry-run:true}") boolean dryRun
    ) {
        this.seeder = seeder;
        this.dryRun = dryRun;
    }

    @Override
    public void run(ApplicationArguments args) {
        DemoDataSeeder.SeedResult result = seeder.run(dryRun);
        LOGGER.info("{} demo data plan: patients create={}, skip={}; researchers create={}, skip={}; reports create={}, skip={}.",
                dryRun ? "Dry run" : "Completed",
                result.patientsToCreate(), result.patientsToSkip(),
                result.researchersToCreate(), result.researchersToSkip(),
                result.reportsToCreate(), result.reportsToSkip());
    }
}
