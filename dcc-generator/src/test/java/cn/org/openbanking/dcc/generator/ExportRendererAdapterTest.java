package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportHandlerRegistry;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.generator.dialect.MySqlDialect;
import cn.org.openbanking.dcc.generator.dialect.OceanBaseDialect;
import cn.org.openbanking.dcc.generator.dialect.OracleDialect;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import cn.org.openbanking.dcc.generator.dialect.TiDbDialect;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/** All five export formats rendered from one published entity plus API and TABLE mappings. */
class ExportRendererAdapterTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final Materialization table = fixture.materialization("crm.customer");
    private final Materialization api = Materialization.restore(
            UUID.fromString("00000000-0000-0000-0000-000000000003"), GeneratorFixture.ENTITY,
            SemVer.parse("1.2.0"), GeneratorFixture.APPLICATION, TargetKind.API, "POST /customers",
            table.fieldMappings(), List.of());
    private ExportHandlerRegistry handlers;

    @BeforeEach
    void setUp() {
        DialectRegistry dialects = new DialectRegistry(List.of(new PostgreSqlDialect(), new MySqlDialect(),
                new OracleDialect(), new TiDbDialect(), new OceanBaseDialect()));
        OfficeDocumentFactory documents = new PoiOfficeDocumentFactory();
        List<ExportHandler> builtIn = List.of(
                new ApiDocMarkdownHandler(), new ApiDocHtmlHandler(), new ApiDocDocxHandler(documents),
                new DictionaryXlsxHandler(documents), new DdlSqlHandler(dialects, GeneratorFixture.generator()));
        handlers = new ExportHandlerRegistry(builtIn);
    }

    @Test
    void markdownContainsTitleScopeOperationsAndFieldConstraints() {
        RenderedExport file = apiDoc(ExportScope.tenant(), ExportFormat.MARKDOWN);
        String markdown = text(file);

        assertThat(file.fileName()).isEqualTo("api-doc.md");
        assertThat(markdown).contains("# API 文档", "范围：整个租户", "POST /customers",
                "| 字段 | 类型 | 必填 | 约束 | 说明 |", "mobile", "长度 32");
    }

    @Test
    void htmlUsesCommonmarkConversionOfTheSameMarkdown() {
        String html = text(apiDoc(ExportScope.tenant(), ExportFormat.HTML));

        assertThat(html).startsWith("<!doctype html>");
        assertThat(html).contains("<h1>API 文档</h1>", "<table>", "<th>字段</th>", "POST /customers");
        assertThat(html).contains("<style>", "border-collapse");
    }

    @Test
    void docxHasOfficeMagicAndOneTablePerApi() throws Exception {
        RenderedExport file = apiDoc(ExportScope.tenant(), ExportFormat.DOCX);

        assertThat(file.bytes()).hasSizeGreaterThan(100);
        assertThat(file.bytes()[0]).isEqualTo((byte) 'P');
        assertThat(file.bytes()[1]).isEqualTo((byte) 'K');
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(file.bytes()))) {
            assertThat(document.getParagraphs().stream().map(paragraph -> paragraph.getText()).toList())
                    .anySatisfy(value -> assertThat(value).contains("API 文档"));
            assertThat(document.getTables()).hasSize(1);
            assertThat(document.getTables().get(0).getText()).contains("mobile", "是");
        }
    }

    @Test
    void dictionaryXlsxContainsAllThirteenColumnsAndReferenceCount() throws Exception {
        RenderedExport file = handlers.require(cn.org.openbanking.dcc.domain.export.ExportType.DICTIONARY,
                ExportFormat.XLSX).render(source(ExportScope.tenant()), null);

        assertThat(file.fileName()).isEqualTo("dictionary.xlsx");
        assertThat(file.bytes()[0]).isEqualTo((byte) 'P');
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.bytes()))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(sheet.getSheetName()).isEqualTo("数据字典");
            assertThat(row(sheet, 0)).containsExactly("分组/域", "code", "名称", "类型", "长度", "精度", "小数",
                    "必填", "枚举", "正则", "敏感级别", "状态", "被引用次数");
            int mobileRow = -1;
            for (int index = 1; index <= sheet.getLastRowNum(); index++) {
                if (row(sheet, index).get(1).equals(GeneratorFixture.MOBILE_DICTIONARY.value())) {
                    mobileRow = index;
                }
            }
            assertThat(mobileRow).isPositive();
            var mobile = row(sheet, mobileRow);
            assertThat(mobile.get(0)).isEqualTo("retail");
            assertThat(sheet.getRow(mobileRow).getCell(12).getNumericCellValue()).isEqualTo(2.0);
        }
    }

    @Test
    void ddlMergesTableCarriersWithScopeAndModelHeader() {
        RenderedExport file = ddl(ExportScope.tenant(), "POSTGRESQL");
        String sql = text(file);

        assertThat(file.fileName()).isEqualTo("ddl.sql");
        assertThat(sql).contains("POSTGRESQL", "范围：整个租户", "model@sha256:" + fixture.entity.contentHash());
        assertThat(sql).contains("CREATE TABLE \"crm\".\"customer\" (", "PRIMARY KEY (\"id\")");
        assertThat(sql).doesNotContain("POST /customers\nCREATE TABLE");
    }

    @Test
    void ddlRendersTheDialectNamedByTheStoredCode() {
        String sql = text(ddl(ExportScope.tenant(), "MYSQL"));

        assertThat(sql).contains("-- DCC DDL export (MYSQL)", "CREATE TABLE `crm`.`customer` (",
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;");
        assertThat(catchThrowable(() -> ddl(ExportScope.tenant(), "DB2")))
                .isInstanceOf(cn.org.openbanking.dcc.domain.shared.ValidationFailedException.class);
    }

    @Test
    void codesFilterSelectsOnlyTheRequestedCarrier() {
        String api = text(apiDoc(ExportScope.codes(List.of("POST /customers")), ExportFormat.MARKDOWN));
        assertThat(api).contains("POST /customers");

        String empty = text(apiDoc(ExportScope.codes(List.of("GET /absent")), ExportFormat.MARKDOWN));
        assertThat(empty).doesNotContain("POST /customers");

        String ddl = text(ddl(ExportScope.codes(List.of(GeneratorFixture.ENTITY.value())), "POSTGRESQL"));
        assertThat(ddl).contains("CREATE TABLE");
    }

    private RenderedExport apiDoc(ExportScope scope, ExportFormat format) {
        return handlers.require(cn.org.openbanking.dcc.domain.export.ExportType.API_DOC, format)
                .render(source(scope), null);
    }

    private RenderedExport ddl(ExportScope scope, String dialectCode) {
        return handlers.require(cn.org.openbanking.dcc.domain.export.ExportType.DDL, ExportFormat.SQL)
                .render(source(scope), dialectCode);
    }

    private ExportSource source(ExportScope scope) {
        boolean apiSelected = scope.codes().isEmpty()
                || scope.matchesCode(api.targetName()) || scope.matchesCode(api.entityCode().value());
        boolean tableSelected = scope.codes().isEmpty()
                || scope.matchesCode(table.targetName()) || scope.matchesCode(table.entityCode().value());
        List<DictionaryItem> dictionaries = fixture.dictionaries.values().stream()
                .sorted(Comparator.comparing(item -> item.code().value())).toList();
        return new ExportSource(scope, List.of("crm"),
                dictionaries.stream().map(item -> new ExportSource.DictionaryRow("retail", item, 2)).toList(),
                List.of(new ExportSource.EntityView(fixture.entity, dictionaries)),
                apiSelected ? List.of(new ExportSource.ApiArtifact(api, fixture.entity, dictionaries)) : List.of(),
                tableSelected ? List.of(new ExportSource.TableArtifact(table, fixture.entity, dictionaries)) : List.of(),
                List.of(), false);
    }

    private static List<String> row(org.apache.poi.ss.usermodel.Sheet sheet, int index) {
        var row = sheet.getRow(index);
        var values = new java.util.ArrayList<String>();
        for (int column = 0; column < row.getLastCellNum(); column++) {
            values.add(row.getCell(column).toString());
        }
        return values;
    }

    private static String text(RenderedExport file) {
        return new String(file.bytes(), StandardCharsets.UTF_8);
    }
}
