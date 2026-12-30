package com.swen3.batch_service;

import com.swen3.batch_service.config.BatchProperties;
import com.swen3.batch_service.job.BatchJob;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Starts the whole application against an in-memory database; the schedule is switched off ("-"). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:context-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.batch.cron=-",
        "app.batch.input-dir=./target/context-test/input"
})
class BatchServiceApplicationTests {

    @Autowired
    private BatchJob batchJob;

    @Autowired
    private BatchProperties properties;

    @Test
    void contextLoadsAndBindsTheConfiguration() {
        assertThat(batchJob).isNotNull();
        assertThat(properties.inputDir().normalize()).isEqualTo(Path.of("target/context-test/input"));
        assertThat(properties.filePattern()).isEqualTo("access-log-*.xml");
        assertThat(properties.minFileAge()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.deleteProcessed()).isFalse();
    }

    @Test
    void runWithoutInputFolderDoesNothing() {
        assertThat(batchJob.run().total()).isZero();
    }
}
