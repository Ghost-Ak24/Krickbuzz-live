package in.krikbuzz.live.shared;

/** Agent 2 resolves the verified principal. Never populate this from a request body. */
@FunctionalInterface
public interface CurrentUser {
    /** Reject unauthenticated access using Spring Security. */
    Principal require();

    enum Role { FAN, ADMIN }

    record Principal(long id, String name, Role role) {}
}
