package com.swen3.batch_service.job;

/**
 * Result of one run of the job.
 *
 * @param imported   files whose entries were stored
 * @param duplicates files with content that was imported before (archived, nothing stored)
 * @param rejected   files that are not valid access logs (moved to the error folder)
 * @param failed     files that could not be handled now (e.g. database down); they stay in the input folder
 */
public record RunSummary(int imported, int duplicates, int rejected, int failed) {

    public static final RunSummary NONE = new RunSummary(0, 0, 0, 0);

    public int total() {
        return imported + duplicates + rejected + failed;
    }
}
