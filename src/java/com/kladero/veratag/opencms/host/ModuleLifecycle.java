package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.model.ModelFailure;
import com.kladero.veratag.opencms.storage.SecretStore;
import java.util.Optional;
import org.opencms.configuration.CmsConfigurationManager;
import org.opencms.file.CmsObject;
import org.opencms.module.A_CmsModuleAction;
import org.opencms.module.CmsModule;

public final class ModuleLifecycle extends A_CmsModuleAction {
    private static Optional<ModuleServices> services = Optional.empty();

    @Override
    public void initialize(
            CmsObject adminCms, CmsConfigurationManager configurationManager, CmsModule module) {
        start();
    }

    private static synchronized void start() {
        if (services.isPresent()) return;
        var configuration = HostConfiguration.load();
        configuration.verifyStorage();
        var secrets = new SecretStore(configuration.keyFile());
        boolean ready = false;
        try {
            services = Optional.of(new ModuleServices(configuration, secrets));
            ready = true;
        } finally {
            if (!ready) secrets.close();
        }
    }

    public static synchronized Optional<ModuleServices> available() {
        return services;
    }

    public static synchronized ModuleServices require() {
        return services.orElseThrow(
                () ->
                        new ModelFailure(
                                "host_setup",
                                503,
                                "Import the module, configure the host prerequisites and restart the servlet container."));
    }

    private static synchronized void stop() {
        var existing = services;
        services = Optional.empty();
        existing.ifPresent(ModuleServices::close);
    }

    @Override
    public void shutDown(CmsModule module) {
        stop();
    }

    @Override
    public void moduleUninstall(CmsModule module) {
        stop();
    }
}
