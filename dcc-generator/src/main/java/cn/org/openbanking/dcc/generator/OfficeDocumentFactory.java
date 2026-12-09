package cn.org.openbanking.dcc.generator;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

/** Factory seam for Office carriers; export renderers never call POI constructors directly. */
public interface OfficeDocumentFactory {

    XWPFDocument newDocument();

    XSSFWorkbook newWorkbook();
}
