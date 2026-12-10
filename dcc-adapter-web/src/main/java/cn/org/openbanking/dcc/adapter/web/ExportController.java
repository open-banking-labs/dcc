package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.export.ExportUseCase;
import cn.org.openbanking.dcc.client.ExportCatalogResponse;
import cn.org.openbanking.dcc.client.ExportCreateRequest;
import cn.org.openbanking.dcc.client.ExportJobResponse;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** REST-only export entry point; every operation delegates to the shared ExportUseCase. */
@RestController
@RequestMapping(ApiPaths.V1 + "/exports")
public final class ExportController {

    private final ExportUseCase exports;
    private final ProtocolMapper mapper;

    public ExportController(ExportUseCase exports, ProtocolMapper mapper) {
        this.exports = exports;
        this.mapper = mapper;
    }

    @GetMapping("/catalog")
    public ExportCatalogResponse catalog(@RequestParam(required = false) String applicationCode) {
        return mapper.exportCatalog(exports.catalog(applicationCode));
    }

    @PostMapping
    public ResponseEntity<ExportJobResponse> create(@RequestBody ExportCreateRequest request) {
        var job = exports.create(mapper.exportCommand(request));
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .location(URI.create("/api/v1/exports/" + job.id()))
                .body(mapper.exportJob(job));
    }

    @GetMapping
    public List<ExportJobResponse> list() {
        return exports.list().stream().map(mapper::exportJob).toList();
    }

    @GetMapping("/{id}")
    public ExportJobResponse get(@PathVariable UUID id) {
        return mapper.exportJob(exports.get(id));
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> file(@PathVariable UUID id) {
        ExportUseCase.FileRef ref = exports.file(id);
        ExportFormat format = exports.get(id).format();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(format.mediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(ref.fileName()).build().toString())
                .body(new FileSystemResource(ref.path()));
    }
}
