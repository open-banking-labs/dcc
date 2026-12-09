package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.ddl.DdlScript;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Bundles the stored migration history as one deterministic zip, in script version order. */
final class DdlZip {

    private DdlZip() {
    }

    static RenderedExport render(ExportSource source, List<DdlScript> scripts) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            List<DdlScript> ordered = scripts.stream()
                    .sorted(java.util.Comparator.comparing(DdlScript::applicationCode)
                            .thenComparing(DdlScript::targetRef)
                            .thenComparing(DdlScript::scriptVersion))
                    .toList();
            for (DdlScript script : ordered) {
                add(zip, fileName(script), script.script());
            }
            add(zip, "README.txt", readme(source, ordered));
        } catch (IOException error) {
            throw new IllegalStateException("Cannot render DDL script bundle", error);
        }
        return new RenderedExport("ddl-scripts.zip", bytes.toByteArray());
    }

    private static void add(ZipOutputStream zip, String name, String content) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0L);
        zip.putNextEntry(entry);
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String fileName(DdlScript script) {
        String table = script.targetRef();
        int separator = table.lastIndexOf('.');
        if (separator >= 0 && separator < table.length() - 1) {
            table = table.substring(separator + 1);
        }
        String operation = script.description().toLowerCase(Locale.ROOT).startsWith("create") ? "create" : "alter";
        return script.scriptVersion() + "__" + operation + "_" + table.replaceAll("[^A-Za-z0-9_-]", "_") + ".sql";
    }

    private static String readme(ExportSource source, List<DdlScript> scripts) {
        StringBuilder text = new StringBuilder("DCC DDL 迁移历史\n")
                .append("范围：").append(source.scope().description()).append('\n')
                .append("按下面顺序依次执行；每个文件对应一次物化或升级。\n")
                .append("baseline 本轮不提供。\n\n");
        for (DdlScript script : scripts) {
            text.append(fileName(script)).append("  ")
                    .append(script.description()).append("  ")
                    .append(script.fromVersion() == null ? "-" : script.fromVersion())
                    .append(" -> ").append(script.toVersion()).append("  ")
                    .append(script.checksum()).append('\n');
        }
        return text.toString();
    }
}
