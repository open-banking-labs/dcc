package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportRenderer;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.generator.dialect.MySqlDialect;
import cn.org.openbanking.dcc.generator.dialect.OracleDialect;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import cn.org.openbanking.dcc.generator.dialect.TiDbDialect;
import cn.org.openbanking.dcc.generator.dialect.OceanBaseDialect;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** All five export formats rendered from one published entity plus API and TABLE mappings. */
class ExportRendererAdapterTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final MaterializationStore materializations = mock(MaterializationStore.class);
    private final EntityRepository entities = mock(EntityRepository.class);
    private final DictionaryRepository dictionaries = mock(DictionaryRepository.class);
    private final ConceptRepository concepts = mock(ConceptRepository.class);
    private final ReferenceCounter references = mock(ReferenceCounter.class);
    private ExportRenderer renderer;

    @BeforeEach
    void setUp() {
        Materialization table = fixture.materialization("crm.customer");
        Materialization api = Materialization.restore(UUID.fromString("00000000-0000-0000-0000-000000000003"),
                GeneratorFixture.ENTITY, SemVer.parse("1.2.0"), GeneratorFixture.APPLICATION, TargetKind.API,
                "POST /customers", table.fieldMappings(), List.of());
        when(materializations.findAll()).thenReturn(List.of(api, table));
        when(entities.find(eq(GeneratorFixture.ENTITY), any(SemVer.class)))
                .thenReturn(Optional.of(fixture.entity));
        when(dictionaries.findByCode(any(Code.class))).thenAnswer(invocation ->
                Optional.ofNullable(fixture.dictionaries.get(invocation.getArgument(0))));
        when(dictionaries.search(anyString(), anyInt()))
                .thenReturn(List.copyOf(fixture.dictionaries.values()));
        when(entities.search(anyString(), anyInt())).thenReturn(List.of(fixture.entity));
        Concept concept = Concept.restore(UUID.fromString("00000000-0000-0000-0000-000000000004"),
                GeneratorFixture.ENTITY, "客户", "银行客户", List.of(), "retail", "owner",
                Sensitivity.INTERNAL, LifecycleStatus.ACTIVE);
        when(concepts.findByCode(GeneratorFixture.ENTITY)).thenReturn(Optional.of(concept));
        when(references.countFrom(eq(ReferenceKind.ENTITY), any(Code.class))).thenReturn(2);
        DialectRegistry dialects = new DialectRegistry(List.of(new PostgreSqlDialect(), new MySqlDialect(),
                new OracleDialect(), new TiDbDialect(), new OceanBaseDialect()));
        renderer = new ExportRendererAdapter(materializations, entities, dictionaries, concepts, references, dialects);
    }

    @Test
    void markdownContainsTitleScopeOperationsAndFieldConstraints() {
        RenderedExport file = renderer.renderApiDoc(ExportScope.tenant(), ExportFormat.MARKDOWN);
        String markdown = text(file);

        assertThat(file.fileName()).isEqualTo("api-doc.md");
        assertThat(markdown).contains("# API 文档", "范围：整个租户", "POST /customers",
                "| 字段 | 类型 | 必填 | 约束 | 说明 |", "mobile", "长度 32");
    }

    @Test
    void htmlUsesCommonmarkConversionOfTheSameMarkdown() {
        String html = text(renderer.renderApiDoc(ExportScope.tenant(), ExportFormat.HTML));

        assertThat(html).startsWith("<!doctype html>");
        assertThat(html).contains("<h1>API 文档</h1>", "<table>", "<th>字段</th>", "POST /customers");
        assertThat(html).contains("<style>", "border-collapse");
    }

    @Test
    void docxHasOfficeMagicAndOneTablePerApi() throws Exception {
        RenderedExport file = renderer.renderApiDoc(ExportScope.tenant(), ExportFormat.DOCX);

        assertThat(file.bytes()).hasSizeGreaterThan(100);
        assertThat(file.bytes()[0]).isEqualTo((byte) 'P');
        assertThat(file.bytes()[1]).isEqualTo((byte) 'K');
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(file.bytes()))) {
            assertThat(document.getParagraphs().stream().map(paragraph -> paragraph.getText()).toList())
                    .anySatisfy(text -> assertThat(text).contains("API 文档"));
            assertThat(document.getTables()).hasSize(1);
            assertThat(document.getTables().get(0).getText()).contains("mobile", "是");
        }
    }

    @Test
    void dictionaryXlsxContainsAllThirteenColumnsAndReferenceCount() throws Exception {
        RenderedExport file = renderer.renderDictionary(ExportScope.tenant());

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
        RenderedExport file = renderer.renderDdl(ExportScope.tenant(), "POSTGRESQL");
        String sql = text(file);

        assertThat(file.fileName()).isEqualTo("ddl.sql");
        assertThat(sql).contains("POSTGRESQL", "范围：整个租户", "model@sha256:" + fixture.entity.contentHash());
        assertThat(sql).contains("CREATE TABLE \"crm\".\"customer\" (", "PRIMARY KEY (\"id\")");
        assertThat(sql).doesNotContain("POST /customers\nCREATE TABLE");
    }

    @Test
    void ddlRendersTheDialectNamedByTheStoredCode() {
        RenderedExport file = renderer.renderDdl(ExportScope.tenant(), "MYSQL");
        String sql = text(file);

        assertThat(sql).contains("-- DCC DDL export (MYSQL)", "CREATE TABLE `crm`.`customer` (",
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;");
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() ->
                renderer.renderDdl(ExportScope.tenant(), "DB2")))
                .isInstanceOf(cn.org.openbanking.dcc.domain.shared.ValidationFailedException.class);
    }

    @Test
    void codesFilterSelectsOnlyTheRequestedCarrier() {
        String api = text(renderer.renderApiDoc(ExportScope.codes(List.of("POST /customers")), ExportFormat.MARKDOWN));
        assertThat(api).contains("POST /customers");

        String empty = text(renderer.renderApiDoc(ExportScope.codes(List.of("GET /absent")), ExportFormat.MARKDOWN));
        assertThat(empty).doesNotContain("POST /customers");

        String ddl = text(renderer.renderDdl(ExportScope.codes(List.of(GeneratorFixture.ENTITY.value())),
                "POSTGRESQL"));
        assertThat(ddl).contains("CREATE TABLE");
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
