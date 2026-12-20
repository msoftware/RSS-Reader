package de.example.reader.web;

import de.example.reader.opml.OpmlExportService;
import de.example.reader.opml.OpmlImportReport;
import de.example.reader.opml.OpmlImportService;
import de.example.reader.service.ApiException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

@RestController
@RequestMapping("/api/opml")
public class OpmlController {

    static final long MAX_SIZE = 5L * 1024 * 1024;

    private final OpmlImportService importService;
    private final OpmlExportService exportService;

    public OpmlController(OpmlImportService importService, OpmlExportService exportService) {
        this.importService = importService;
        this.exportService = exportService;
    }

    /** Import einer {@code .opml}- oder {@code .xml}-Datei, höchstens 5 MB (FA-9.1). */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public OpmlImportReport importOpml(@RequestParam(value = "file", required = false) MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Bitte eine OPML-Datei auswählen.");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!name.isEmpty() && !name.endsWith(".opml") && !name.endsWith(".xml")) {
            throw ApiException.badRequest("Bitte eine Datei mit der Endung .opml oder .xml wählen.");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new ApiException(org.springframework.http.HttpStatus.CONTENT_TOO_LARGE, "Die Datei ist größer als 5 MB.");
        }
        try (InputStream in = file.getInputStream()) {
            return importService.importOpml(in);
        } catch (IOException e) {
            throw ApiException.badRequest("Die Datei konnte nicht gelesen werden.");
        }
    }

    /** Export als OPML 2.0 mit Dateiname {@code abonnements-JJJJ-MM-TT.opml} (FA-9.5). */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export() {
        byte[] body = exportService.export();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(exportService.fileName()).build().toString())
                .contentType(MediaType.parseMediaType("text/x-opml; charset=UTF-8"))
                .body(body);
    }
}
