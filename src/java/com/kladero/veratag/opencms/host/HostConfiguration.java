package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.model.ModelFailure;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;

public record HostConfiguration(Path dataDirectory, Path keyFile, URI site) {
    private static String required(String name) {
        return Optional.ofNullable(System.getenv(name))
                .filter(value -> !value.isBlank())
                .orElseThrow(
                        () ->
                                new ModelFailure(
                                        "host_setup",
                                        503,
                                        "Configure " + name + " and restart OpenCms."));
    }

    public static HostConfiguration load() {
        Path data = Path.of(required("VERATAG_DATA_DIR"));
        Path key = Path.of(required("VERATAG_KEY_FILE"));
        URI site = URI.create(required("VERATAG_SITE_URL"));
        if (!data.isAbsolute()
                || !key.isAbsolute()
                || !"https".equals(site.getScheme())
                || site.getHost() == null
                || site.getUserInfo() != null
                || site.getRawQuery() != null
                || site.getRawFragment() != null
                || !site.normalize().equals(site))
            throw new ModelFailure(
                    "host_setup", 503, "Invalid module storage, key or public website address.");
        return new HostConfiguration(data.normalize(), key.normalize(), site);
    }

    public void verifyStorage() {
        try {
            Path webRoot =
                    Path.of(org.opencms.main.OpenCms.getSystemInfo().getWebApplicationRfsPath())
                            .toRealPath();
            if (dataDirectory.toRealPath().startsWith(webRoot)
                    || keyFile.toRealPath().startsWith(webRoot))
                throw new ModelFailure(
                        "host_setup", 503, "Module storage and key must be outside the web root.");
            if (!Files.isDirectory(dataDirectory, LinkOption.NOFOLLOW_LINKS)
                    || !dataDirectory.equals(dataDirectory.toRealPath())
                    || !Files.getPosixFilePermissions(dataDirectory)
                            .equals(PosixFilePermissions.fromString("rwx------"))
                    || !Files.getOwner(dataDirectory)
                            .equals(
                                    dataDirectory
                                            .getFileSystem()
                                            .getUserPrincipalLookupService()
                                            .lookupPrincipalByName(
                                                    System.getProperty("user.name"))))
                throw new ModelFailure(
                        "host_setup",
                        503,
                        "Set VERATAG_DATA_DIR to a writable persistent directory outside the web root and restart OpenCms.");
            Path probe = Files.createTempFile(dataDirectory, "storage-", ".probe");
            try {
                Files.write(probe, new byte[] {42});
                if (!java.util.Arrays.equals(Files.readAllBytes(probe), new byte[] {42}))
                    throw new ModelFailure("host_setup", 503, "Module storage probe failed.");
            } finally {
                Files.delete(probe);
            }
        } catch (IOException failure) {
            throw new ModelFailure(
                    "host_setup", 503, "Persistent module storage cannot be accessed.", failure);
        }
    }
}
