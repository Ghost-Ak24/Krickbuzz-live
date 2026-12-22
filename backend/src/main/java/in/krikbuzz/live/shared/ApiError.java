package in.krikbuzz.live.shared;

import java.util.UUID;

public record ApiError(Detail error) {
    public record Detail(String code, String message, UUID requestId) {}

    public static ApiError of(String code, String message) {
        return new ApiError(new Detail(code, message, UUID.randomUUID()));
    }
}
