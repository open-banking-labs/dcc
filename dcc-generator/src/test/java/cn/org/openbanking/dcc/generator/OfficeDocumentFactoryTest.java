package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Office renderers ask the factory instead of constructing POI documents themselves. */
class OfficeDocumentFactoryTest {

    @Test
    void handlersRenderWithTheInjectedFactory() {
        OfficeDocumentFactory factory = mock(OfficeDocumentFactory.class);
        when(factory.newDocument()).thenReturn(new XWPFDocument());
        when(factory.newWorkbook()).thenReturn(new XSSFWorkbook());
        ExportSource source = ExportSource.of(ExportScope.tenant());

        assertThat(new ApiDocDocxHandler(factory).render(source, null).fileName()).isEqualTo("api-doc.docx");
        assertThat(new DictionaryXlsxHandler(factory).render(source, null).fileName()).isEqualTo("dictionary.xlsx");
        verify(factory).newDocument();
        verify(factory).newWorkbook();
    }

    @Test
    void poiFactoryCreatesFreshDocuments() throws Exception {
        OfficeDocumentFactory factory = new PoiOfficeDocumentFactory();
        try (XWPFDocument first = factory.newDocument(); XWPFDocument second = factory.newDocument();
             XSSFWorkbook third = factory.newWorkbook(); XSSFWorkbook fourth = factory.newWorkbook()) {
            assertThat(first).isNotSameAs(second);
            assertThat(third).isNotSameAs(fourth);
        }
    }
}
