package in.krikbuzz.live.shared;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;

class ApiExceptionHandlerTest {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void retainsHttpStatusWithoutDisclosingExceptionText() {
        var response = handler.handle(new ResponseStatusException(HttpStatus.BAD_REQUEST, "private"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().error().code()).isEqualTo("BAD_REQUEST");
        assertThat(response.getBody().error().message()).doesNotContain("private");
    }

    @Test
    void unexpectedErrorsHaveSafeMessageAndTrackingId() {
        var response = handler.handle(new IllegalStateException("private"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().error().requestId()).isNotNull();
        assertThat(response.getBody().error().message()).doesNotContain("private");
    }
}
