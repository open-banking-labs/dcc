package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportSource.DictionaryRow;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.generator.ExportViews.ApiView;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Office renderers: one Word table per API and one Excel sheet for the tenant dictionary. */
final class ExportDocuments {

    private static final List<String> DICTIONARY_HEADERS = List.of("分组/域", "code", "名称", "类型", "长度", "精度",
            "小数", "必填", "枚举", "正则", "敏感级别", "状态", "被引用次数");

    private final OfficeDocumentFactory factory;

    ExportDocuments(OfficeDocumentFactory factory) {
        this.factory = Objects.requireNonNull(factory, "factory");
    }

    RenderedExport apiDoc(List<ApiView> apis, ExportScope scope) {
        try (XWPFDocument document = factory.newDocument()) {
            paragraph(document, "API 文档");
            paragraph(document, "生成时间：" + Instant.now());
            paragraph(document, "范围：" + scope.description());
            for (ApiView api : apis) {
                paragraph(document, api.method() + " " + api.path() + " — " + api.modelRef());
                XWPFTable table = document.createTable(api.fields().size() + 1, 5);
                write(table, 0, "字段", "类型", "必填", "约束", "说明");
                for (int index = 0; index < api.fields().size(); index++) {
                    var field = api.fields().get(index);
                    write(table, index + 1, field.field(), field.type(), field.required(), field.constraints(),
                            field.description());
                }
            }
            return bytes("api-doc.docx", document);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot render DOCX export", e);
        }
    }

    RenderedExport dictionary(List<DictionaryRow> rows) {
        try (Workbook workbook = factory.newWorkbook()) {
            Sheet sheet = workbook.createSheet("数据字典");
            Row header = sheet.createRow(0);
            for (int column = 0; column < DICTIONARY_HEADERS.size(); column++) {
                header.createCell(column).setCellValue(DICTIONARY_HEADERS.get(column));
            }
            for (int index = 0; index < rows.size(); index++) {
                DictionaryRow row = rows.get(index);
                DictionaryItem item = row.item();
                Row cells = sheet.createRow(index + 1);
                set(cells, 0, row.group());
                set(cells, 1, item.code().value());
                set(cells, 2, item.name());
                set(cells, 3, item.dataType().name());
                set(cells, 4, item.length());
                set(cells, 5, item.precision());
                set(cells, 6, item.scale());
                set(cells, 7, item.required() ? "是" : "否");
                set(cells, 8, enums(item.enumValues()));
                set(cells, 9, item.pattern());
                set(cells, 10, item.sensitivity().name());
                set(cells, 11, item.status().name());
                set(cells, 12, row.references());
            }
            for (int column = 0; column < DICTIONARY_HEADERS.size(); column++) {
                sheet.setColumnWidth(column, 16 * 256);
            }
            return bytes("dictionary.xlsx", workbook);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot render XLSX export", e);
        }
    }

    private static String enums(List<EnumValue> values) {
        return values.stream().map(value -> value.code() + "=" + value.label()).collect(Collectors.joining(","));
    }

    private static void set(Row row, int column, Object value) {
        Cell cell = row.createCell(column);
        if (value == null) {
            cell.setCellValue("");
        } else if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else {
            cell.setCellValue(String.valueOf(value));
        }
    }

    private static void paragraph(XWPFDocument document, String text) {
        document.createParagraph().createRun().setText(text);
    }

    private static void write(XWPFTable table, int rowIndex, String... values) {
        XWPFTableRow row = table.getRow(rowIndex);
        for (int column = 0; column < values.length; column++) {
            row.getCell(column).setText(values[column] == null ? "" : values[column]);
        }
    }

    private static RenderedExport bytes(String fileName, XWPFDocument document) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.write(out);
        return new RenderedExport(fileName, out.toByteArray());
    }

    private static RenderedExport bytes(String fileName, Workbook workbook) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        return new RenderedExport(fileName, out.toByteArray());
    }
}
