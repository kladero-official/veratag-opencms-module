package com.kladero.veratag.opencms.storage;

import com.kladero.veratag.opencms.model.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

public final class RendererFiles {
    private static final int LIMIT = 1024 * 1024;
    private final Path directory;

    public RendererFiles(Path dataDirectory) {
        directory = dataDirectory.resolve("renderers");
        try {
            Files.createDirectories(
                    directory,
                    PosixFilePermissions.asFileAttribute(
                            PosixFilePermissions.fromString("rwx------")));
            if (Files.isSymbolicLink(directory)
                    || !Files.getPosixFilePermissions(directory, LinkOption.NOFOLLOW_LINKS)
                            .equals(PosixFilePermissions.fromString("rwx------")))
                throw new ModelFailure(
                        "renderer_storage", 500, "Renderer directory must be private.");
        } catch (IOException e) {
            throw failure(e);
        }
    }

    private static ModelFailure failure(IOException e) {
        return new ModelFailure(
                "renderer_storage", 500, "Unable to access private renderer storage.", e);
    }

    private Path file(String name) {
        new RendererRequirement(name, "validation");
        return directory.resolve(name);
    }

    public static String digest(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new ModelFailure("renderer_digest", 500, "SHA-256 is unavailable.", e);
        }
    }

    public CachedRenderer write(RendererRequirement requirement, byte[] content) {
        if (content.length == 0 || content.length > LIMIT)
            throw new ModelFailure(
                    "renderer_size", 502, "Renderer size is outside accepted limits.");
        Path target = file(requirement.fileName());
        try {
            Path temp =
                    Files.createTempFile(
                            directory,
                            "renderer-",
                            ".tmp",
                            PosixFilePermissions.asFileAttribute(
                                    PosixFilePermissions.fromString("rw-------")));
            try {
                try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                    ByteBuffer buffer = ByteBuffer.wrap(content);
                    while (buffer.hasRemaining()) channel.write(buffer);
                    channel.force(true);
                }
                String hash = digest(content);
                if (!hash.equals(digest(Files.readAllBytes(temp))))
                    throw new ModelFailure(
                            "renderer_digest", 500, "Renderer write integrity check failed.");
                Files.move(
                        temp,
                        target,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                return new CachedRenderer(requirement, hash, content);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw failure(e);
        }
    }

    public Optional<CachedRenderer> read(
            RendererRequirement requirement, String expectedDigest, long expectedSize) {
        Path path = file(requirement.fileName());
        try {
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || expectedSize <= 0
                    || expectedSize > LIMIT
                    || Files.size(path) != expectedSize) return Optional.empty();
            byte[] bytes = Files.readAllBytes(path);
            String hash = digest(bytes);
            return bytes.length == expectedSize && hash.equals(expectedDigest)
                    ? Optional.of(new CachedRenderer(requirement, hash, bytes))
                    : Optional.empty();
        } catch (IOException e) {
            throw failure(e);
        }
    }

    public void remove(String name) {
        try {
            Files.deleteIfExists(file(name));
        } catch (IOException e) {
            throw failure(e);
        }
    }

    public void reconcileFiles(Set<String> needed) {
        try (var files = Files.list(directory)) {
            for (Path path : files.toList()) {
                String name = Objects.requireNonNull(path.getFileName()).toString();
                if (name.startsWith("renderer-") && name.endsWith(".tmp")) {
                    Files.delete(path);
                    continue;
                }
                if (!needed.contains(name)) remove(name);
            }
        } catch (IOException e) {
            throw failure(e);
        }
    }

    public void clear() {
        reconcileFiles(Set.of());
    }
}
