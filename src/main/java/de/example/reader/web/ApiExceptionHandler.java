package de.example.reader.web;

import de.example.reader.ai.AiException;
import de.example.reader.service.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;

/** Übersetzt Fehler in Problem Details nach RFC 9457 mit deutschem {@code detail}. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApi(ApiException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(e.getStatus(), e.getMessage());
        if (e.getType() != null) {
            problem.setType(URI.create(e.getType()));
        }
        e.getProperties().forEach(problem::setProperty);
        return ResponseEntity.status(e.getStatus()).body(problem);
    }

    /** Fehler des KI-Anbieters: 409, wenn die Funktion gerade nicht nutzbar ist, sonst 502 oder 504. */
    @ExceptionHandler(AiException.class)
    public ResponseEntity<ProblemDetail> handleAi(AiException e) {
        HttpStatus status = switch (e.getReason()) {
            case UNAVAILABLE -> HttpStatus.CONFLICT;
            case TIMEOUT -> HttpStatus.GATEWAY_TIMEOUT;
            default -> HttpStatus.BAD_GATEWAY;
        };
        return problem(status, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return problem(HttpStatus.BAD_REQUEST, "Ungültiger Wert für den Parameter „" + e.getName() + "“.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception e) {
        log.error("Unerwarteter Fehler", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Interner Fehler. Bitte später erneut versuchen.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        String detail = ex.getBindingResult().getAllErrors().stream()
                .map(err -> err.getDefaultMessage())
                .filter(m -> m != null && !m.isBlank())
                .findFirst()
                .orElse("Ungültige Anfrage.");
        return ResponseEntity.status(status).headers(headers).body(ProblemDetail.forStatusAndDetail(status, detail));
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex,
                                                                          HttpHeaders headers, HttpStatusCode status,
                                                                          WebRequest request) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "Die Datei ist größer als 5 MB."));
    }

    /** Ersetzt die englischen Standardtexte von Spring durch deutsche. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail p ? p : ProblemDetail.forStatus(statusCode);
        problem.setDetail(germanDetail(statusCode));
        return super.handleExceptionInternal(ex, problem, headers, statusCode, request);
    }

    static String germanDetail(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Ungültige Anfrage.";
            case 404 -> "Nicht gefunden.";
            case 405 -> "Diese Methode ist hier nicht erlaubt.";
            case 406 -> "Das gewünschte Antwortformat wird nicht unterstützt.";
            case 413 -> "Die Anfrage ist zu groß.";
            case 415 -> "Dieser Inhaltstyp wird nicht unterstützt.";
            case 503 -> "Der Dienst ist vorübergehend nicht verfügbar.";
            default -> status.is5xxServerError() ? "Interner Fehler. Bitte später erneut versuchen." : "Fehler bei der Anfrage.";
        };
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
