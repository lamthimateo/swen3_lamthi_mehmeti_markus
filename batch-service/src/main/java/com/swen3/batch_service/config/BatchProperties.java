package com.swen3.batch_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Settings of the batch job (prefix {@code app.batch}). Everything an operator may want to change
 * without touching code is here: schedule, folders and file name pattern.
 *
 * @param cron            Spring cron expression of the daily run ("-" disables the schedule)
 * @param zone            time zone in which the cron expression is evaluated
 * @param inputDir        folder the external systems write their files to
 * @param archiveDir      processed files are moved here (unless {@code deleteProcessed})
 * @param errorDir        files that are not valid access logs are moved here
 * @param filePattern     glob pattern of the files to process, e.g. {@code access-log-*.xml}
 * @param deleteProcessed delete processed files instead of archiving them
 * @param minFileAge      files modified more recently than this are skipped (they may still be written)
 * @param runOnStartup    run the job once right after startup, in addition to the schedule
 */
@ConfigurationProperties(prefix = "app.batch")
public record BatchProperties(
        @DefaultValue("0 0 1 * * *") String cron,
        @DefaultValue("Europe/Vienna") String zone,
        @DefaultValue("./batch-data/input") Path inputDir,
        @DefaultValue("./batch-data/archive") Path archiveDir,
        @DefaultValue("./batch-data/error") Path errorDir,
        @DefaultValue("access-log-*.xml") String filePattern,
        @DefaultValue("false") boolean deleteProcessed,
        @DefaultValue("5s") Duration minFileAge,
        @DefaultValue("false") boolean runOnStartup) {
}
