package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.generator.ExportRendererAdapter.ApiView;
import cn.org.openbanking.dcc.generator.ExportRendererAdapter.FieldView;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;

import java.time.Instant;
import java.util.List;

/** Built-in API document template; HTML is derived from exactly the same Markdown. */
final class ExportMarkdown {

    private static final String CSS = "body{font-family:system-ui,sans-serif;margin:2rem;color:#1f2937}"
            + "table{border-collapse:collapse;width:100%}"
            + "th,td{border:1px solid #d1d5db;padding:.4rem .6rem;text-align:left}"
            + "th{background:#f3f4f6}code{background:#f3f4f6;padding:.1rem .3rem}";

    private ExportMarkdown() {
    }

    static String apiDoc(List<ApiView> apis, ExportScope scope) {
        StringBuilder markdown = new StringBuilder("# API 文档\n\n")
                .append("生成时间：").append(Instant.now()).append('\n')
                .append("范围：").append(scope.description()).append("\n\n");
        if (apis.isEmpty()) {
            return markdown.append("当前范围内没有 API 载体。\n").toString();
        }
        for (ApiView api : apis) {
            markdown.append("## ").append(api.method()).append(' ').append(api.path()).append("\n\n")
                    .append("- 应用：").append(api.applicationCode()).append('\n')
                    .append("- 原始目标：").append(cell(api.targetName())).append('\n')
                    .append("- 来源：").append(api.modelRef())
                    .append("（model@sha256:").append(api.modelHash()).append("）\n\n")
                    .append("| 字段 | 类型 | 必填 | 约束 | 说明 |\n")
                    .append("| --- | --- | --- | --- | --- |\n");
            for (FieldView field : api.fields()) {
                markdown.append('|').append(cell(field.field())).append('|').append(cell(field.type()))
                        .append('|').append(cell(field.required())).append('|').append(cell(field.constraints()))
                        .append('|').append(cell(field.description())).append("|\n");
            }
            markdown.append('\n');
        }
        return markdown.toString();
    }

    static String html(String markdown) {
        Node document = Parser.builder()
                .extensions(List.of(TablesExtension.create()))
                .build().parse(markdown);
        String body = HtmlRenderer.builder()
                .extensions(List.of(TablesExtension.create()))
                .escapeHtml(true)
                .sanitizeUrls(true)
                .build().render(document);
        return "<!doctype html>\n<html lang=\"zh\">\n<head><meta charset=\"utf-8\">"
                + "<title>API 文档</title><style>" + CSS + "</style></head>\n<body>\n"
                + body + "</body>\n</html>\n";
    }

    private static String cell(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        return value.replace("|", "\\|").replace("\r", " ").replace("\n", " ");
    }
}
