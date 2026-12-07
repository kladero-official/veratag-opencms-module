package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.config.GeneratedBuildConfig;
import com.kladero.veratag.opencms.json.Decoder;
import com.kladero.veratag.opencms.json.Wire;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.storage.SecretStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.opencms.configuration.CmsSchedulerConfiguration;
import org.opencms.file.CmsObject;
import org.opencms.main.CmsContextInfo;
import org.opencms.main.OpenCms;
import org.opencms.scheduler.CmsScheduledJobInfo;
import org.opencms.scheduler.CmsSchedulerException;
import org.opencms.security.CmsRoleViolationException;

public final class SetupService {
    private static final Set<String> CHANGEABLE = Set.of("storage", "encryption", "scheduler");

    private SetupService() {}

    private static JsonObject row(String id, String label, String state, String detail) {
        return Wire.obj(
                Map.of(
                        "id",
                        Wire.str(id),
                        "label",
                        Wire.str(label),
                        "state",
                        Wire.str(state),
                        "detail",
                        Wire.str(detail)));
    }

    private static JsonObject check(
            String id, String label, String ready, String missing, Runnable action) {
        try {
            action.run();
            return row(id, label, "ok", ready);
        } catch (ModelFailure failure) {
            return row(id, label, "action_required", missing + " " + failure.getMessage());
        }
    }

    public static boolean schedulerReady() {
        var jobs =
                OpenCms.getScheduleManager().getJobs().stream()
                        .filter(job -> SyncJob.class.getName().equals(job.getClassName()))
                        .toList();
        return jobs.size() == 1
                && jobs.getFirst().isActive()
                && SyncJob.NAME.equals(jobs.getFirst().getJobName())
                && SyncJob.CRON.equals(jobs.getFirst().getCronExpression());
    }

    private static Optional<Instant> confirmedAt() {
        return Optional.ofNullable(System.getenv("VERATAG_INGRESS_CONFIRMED_AT"))
                .filter(value -> !value.isBlank())
                .map(value -> Decoder.instant(value, "VERATAG_INGRESS_CONFIRMED_AT"))
                .filter(value -> !value.isAfter(Instant.now()));
    }

    /**
     * Registers the one-minute tick job, replacing stale or duplicate jobs of this module, and
     * persists the schedule.
     */
    public static JsonObject register(ModuleServices services, CmsObject cms) {
        OpenCmsContext.requireAdministrator(cms);
        if (!schedulerReady()) {
            var manager = OpenCms.getScheduleManager();
            try {
                for (var job :
                        manager.getJobs().stream()
                                .filter(job -> SyncJob.class.getName().equals(job.getClassName()))
                                .toList()) {
                    manager.unscheduleJob(cms, job.getId());
                }
                manager.scheduleJob(
                        cms,
                        new CmsScheduledJobInfo(
                                null,
                                SyncJob.NAME,
                                SyncJob.class.getName(),
                                new CmsContextInfo(
                                        cms.getRequestContext().getCurrentUser().getName()),
                                SyncJob.CRON,
                                false,
                                true,
                                new TreeMap<>()));
            } catch (CmsRoleViolationException | CmsSchedulerException failure) {
                throw new ModelFailure(
                        "host_setup", 500, "The scheduled job could not be registered.", failure);
            }
            OpenCms.writeConfiguration(CmsSchedulerConfiguration.class);
        }
        return status(services);
    }

    public static JsonObject status(ModuleServices services) {
        var checks = new ArrayList<JsonValue>();
        checks.add(
                check(
                        "storage",
                        "Persistent module storage",
                        "Private storage and database schema are accessible.",
                        "Set VERATAG_DATA_DIR to a writable persistent directory outside the web root and restart OpenCms.",
                        () -> {
                            services.host().verifyStorage();
                            services.verifySchema();
                        }));
        checks.add(
                check(
                        "encryption",
                        "Encryption key",
                        "Protected key matches the stored sentinel.",
                        "Provide a protected 32-byte encryption key file and restart OpenCms.",
                        () -> {
                            try (var candidate = new SecretStore(services.host().keyFile())) {
                                services.verifyKeySentinel(candidate, false);
                            }
                        }));
        checks.add(
                check(
                        "site",
                        "Public website address",
                        "Configured public website address: " + services.site(),
                        "Configure the public website URL and check that requests reach this OpenCms installation.",
                        () -> {
                            if (!HostConfiguration.load().site().equals(services.site()))
                                throw new ModelFailure(
                                        "host_setup",
                                        503,
                                        "Configured site changed; restart OpenCms.");
                        }));
        boolean scheduler = schedulerReady();
        checks.add(
                row(
                        "scheduler",
                        "Scheduled synchronization",
                        scheduler ? "ok" : "action_required",
                        scheduler
                                ? "One active minute-tick job is registered."
                                : "Register the vera[tag] scheduled job in OpenCms. No external cron is required."));
        var acknowledged = confirmedAt();
        boolean filter = DeliveryFilter.active();
        String state = !filter ? "action_required" : acknowledged.isPresent() ? "ok" : "warning";
        checks.add(
                row(
                        "delivery",
                        "Published page delivery",
                        state,
                        !filter
                                ? "Configure the vera[tag] delivery filter and route published HTML, including static export, through OpenCms."
                                : acknowledged
                                        .map(
                                                time ->
                                                        "External delivery acknowledged by the server operator at "
                                                                + time
                                                                + ".")
                                        .orElse(
                                                "Complete the external delivery checks and record operator confirmation.")));
        checks.add(
                row(
                        "push-route",
                        "Public push and verification routes",
                        state,
                        !filter
                                ? "Forward the public well-known, push and renderer addresses to this web application; preserve the Authorization header."
                                : acknowledged
                                        .map(
                                                time ->
                                                        "External public route checks acknowledged by the server operator at "
                                                                + time
                                                                + ".")
                                        .orElse(
                                                "Complete the external public route checks and record operator confirmation.")));
        boolean runtime =
                OpenCms.getSystemInfo().getVersionNumber().startsWith("22.0")
                        && (Runtime.version().feature() == 21 || Runtime.version().feature() == 25)
                        && GeneratedBuildConfig.VERSION.equals(
                                Optional.ofNullable(
                                                ModuleServices.class
                                                        .getPackage()
                                                        .getImplementationVersion())
                                        .orElse(""));
        checks.add(
                row(
                        "runtime",
                        "Module installation",
                        runtime ? "ok" : "action_required",
                        runtime
                                ? "Native runtime and module library version match."
                                : "Import the module and restart the servlet container."));
        var rows = checks.stream().map(value -> Decoder.object(value, "host check")).toList();
        boolean action =
                rows.stream().anyMatch(value -> !Decoder.text(value, "state").equals("ok"));
        // Only rows whose state can change while OpenCms runs are always listed. The others are
        // fixed at startup
        // (environment, deployment, installed library) and appear only when they need attention.
        var shown =
                rows.stream()
                        .filter(
                                value ->
                                        CHANGEABLE.contains(Decoder.text(value, "id"))
                                                || !Decoder.text(value, "state").equals("ok"))
                        .<JsonValue>map(value -> value)
                        .toList();
        return Wire.obj(
                Map.of(
                        "title",
                        Wire.str("Module setup"),
                        "actionLabel",
                        Wire.str("Check module setup"),
                        "actionRequired",
                        Wire.bool(action),
                        "checks",
                        new JsonArray(shown)));
    }

    public static void requireReady(ModuleServices services) {
        if (Decoder.bool(status(services), "actionRequired"))
            throw new ModelFailure(
                    "host_setup",
                    503,
                    "Complete Module setup before changing connection settings.");
    }
}
