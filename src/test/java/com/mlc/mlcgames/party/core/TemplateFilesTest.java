package com.mlc.mlcgames.party.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TemplateFilesTest {
    @TempDir Path base;

    @Test void missingOrInvalidVersionCannotOpenAnArena() throws IOException {
        assertThrows(IllegalStateException.class, () -> TemplateFiles.requireLatest(base, 1));
        Files.writeString(base.resolve("latest"), "invalid");
        assertThrows(IllegalArgumentException.class, () -> TemplateFiles.requireLatest(base, 1));
    }

    @Test void checksEveryRegionWithoutCreatingRecoveryMarkers() throws IOException {
        String version = UUID.randomUUID().toString();
        Files.writeString(base.resolve("latest"), version);
        assertThrows(IOException.class, () -> TemplateFiles.requireLatest(base, 0));
        Path template = Files.createDirectory(base.resolve(version));
        assertEquals(template, TemplateFiles.requireLatest(base, 0));
        Files.write(template.resolve("0.schem"), new byte[] {1});
        assertThrows(IOException.class, () -> TemplateFiles.requireLatest(base, 2));
        Files.createFile(template.resolve("1.schem"));
        assertThrows(IOException.class, () -> TemplateFiles.requireLatest(base, 2));
        Files.write(template.resolve("1.schem"), new byte[] {2});
        assertEquals(template, TemplateFiles.requireLatest(base, 2));
        assertFalse(Files.exists(base.resolve("active.dat")));
    }
}
