package in.krikbuzz.live.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> invalidParameter() {
        return ResponseEntity.badRequest().body(ApiError.of("BAD_REQUEST", "Invalid parameter"));
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    ResponseEntity<ApiError> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiError.of("UNAVAILABLE", "Data service unavailable"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformedBody() {
        return ResponseEntity.badRequest().body(ApiError.of("BAD_REQUEST", "Invalid request body"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> handle(Exception exception) {
        if (exception instanceof ErrorResponse webError
                && webError.getStatusCode() instanceof HttpStatus status
                && (status.is4xxClientError() || status == HttpStatus.SERVICE_UNAVAILABLE)) {
            return ResponseEntity.status(status).headers(webError.getHeaders())
                    .body(ApiError.of(status.name(), status.getReasonPhrase()));
        }
        var response = ApiError.of("INTERNAL_ERROR", "Internal server error");
        log.error("Request {} failed with {}", response.error().requestId(), exception.getClass().getName());
        return ResponseEntity.internalServerError().body(response);
    }
}
