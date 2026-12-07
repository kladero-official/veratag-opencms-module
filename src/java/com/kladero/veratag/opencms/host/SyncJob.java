package com.kladero.veratag.opencms.host;

import java.util.Map;
import org.opencms.file.CmsObject;
import org.opencms.scheduler.I_CmsScheduledJob;

public final class SyncJob implements I_CmsScheduledJob {
    public static final String NAME = "vera[tag] synchronization";
    public static final String CRON = "0 * * * * ?";

    @Override
    public String launch(CmsObject cms, Map<String, String> parameters) {
        ModuleLifecycle.require().tick();
        return "vera[tag] synchronization tick completed.";
    }
}
