package com.mlc.mlcgames.party.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Read-only preflight shared by the menu, joining and starting a session. */
final class TemplateFiles {
    private TemplateFiles() {}

    static Path requireLatest(Path base, int regionCount) throws IOException {
        Path latest = base.resolve("latest");
        if (!Files.isRegularFile(latest)) {
            throw new IllegalStateException("未保存场地结构，请先使用 /party save <游戏> [地图]");
        }
        String version = Files.readString(latest).trim();
        UUID.fromString(version);
        Path template = base.resolve(version);
        if (!Files.isDirectory(template)) throw new IOException("场地结构目录缺失：" + template);
        for (int i = 0; i < regionCount; i++) {
            Path file = template.resolve(i + ".schem");
            if (!Files.isRegularFile(file) || Files.size(file) == 0) throw new IOException("场地结构文件缺失或为空：" + file);
        }
        return template;
    }
}
