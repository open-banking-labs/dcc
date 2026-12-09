package cn.org.openbanking.dcc.generator;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

/** Default Apache POI implementation. */
@Component
public final class PoiOfficeDocumentFactory implements OfficeDocumentFactory {

    @Override
    public XWPFDocument newDocument() {
        return new XWPFDocument();
    }

    @Override
    public XSSFWorkbook newWorkbook() {
        return new XSSFWorkbook();
    }
}
