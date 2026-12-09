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
        return render(source, scripts, null);
    }

    static RenderedExport render(ExportSource source, List<DdlScript> scripts, String baselineSql) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            List<DdlScript> ordered = scripts.stream()
                    .sorted(java.util.Comparator.comparing(DdlScript::applicationCode)
                            .thenComparing(DdlScript::targetRef)
                            .thenComparing(DdlScript::scriptVersion))
                    .toList();
            if (baselineSql != null) {
                add(zip, "V000__baseline.sql", baselineSql);
            }
            for (DdlScript script : ordered) {
                add(zip, fileName(script), script.script());
            }
            add(zip, "README.txt", readme(source, ordered, baselineSql != null));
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
        String description = script.description().toLowerCase(Locale.ROOT);
        String operation = description.contains("shrink_plan") ? "shrink"
                : description.startsWith("create") ? "create" : "alter";
        return script.scriptVersion() + "__" + operation + "_" + table.replaceAll("[^A-Za-z0-9_-]", "_") + ".sql";
    }

    private static String readme(ExportSource source, List<DdlScript> scripts, boolean withBaseline) {
        StringBuilder text = new StringBuilder("DCC DDL 迁移历史\n")
                .append("范围：").append(source.scope().description()).append('\n')
                .append("新环境先执行 baseline，再按 V001… 顺序执行增量；已有环境不要执行 baseline。\n")
                .append(withBaseline
                        ? "V000__baseline.sql 是当前范围的完整 CREATE（含分片与分区）。\n\n"
                        : "本次未包含 baseline；已有环境只需执行下面的增量脚本。\n\n");
        long reviewCount = scripts.stream().filter(DdlScript::requiresReview).count();
        text.append(reviewCount == 0
                ? "所有增量脚本均已自动生成，可直接按顺序执行。\n\n"
                : "注意：有 " + reviewCount + " 个脚本标记为需人工复核（requiresReview），"
                        + "执行前必须由 DBA 评审，不能直接在生产执行。\n\n");
        for (DdlScript script : scripts) {
            text.append(fileName(script)).append("  ")
                    .append(script.description()).append("  ")
                    .append(script.fromVersion() == null ? "-" : script.fromVersion())
                    .append(" -> ").append(script.toVersion()).append("  ")
                    .append(script.checksum());
            if (script.requiresReview()) {
                text.append("  [需人工复核]");
            }
            text.append('\n');
        }
        return text.toString();
    }
}
