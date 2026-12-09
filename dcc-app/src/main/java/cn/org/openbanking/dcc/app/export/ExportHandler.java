package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;

/** One (type, format) rendering capability; implementations live in dcc-generator or in tests. */
public interface ExportHandler {

    ExportType type();

    ExportFormat format();

    RenderedExport render(ExportSource source, String dialectCode);

    /** Short capability description surfaced in the catalog. */
    default String description() {
        return "";
    }

    /** Whether the handler can include a full baseline script alongside its history. */
    default boolean baselineSupported() {
        return false;
    }
}
