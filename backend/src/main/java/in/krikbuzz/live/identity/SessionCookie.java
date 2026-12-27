package in.krikbuzz.live.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.web.util.WebUtils;

final class SessionCookie implements BearerTokenResolver {
    static final String HEADER = "X-Krikbuzz-Session";
    static final String NAME = "krikbuzz_session";
    private final BearerTokenResolver bearer = new DefaultBearerTokenResolver();

    // Only the same-origin frontend opts in. Keep this header out of the CORS allowlist.
    static boolean requested(HttpServletRequest request) {
        return "1".equals(request.getHeader(HEADER));
    }

    static void write(HttpServletResponse response, String token, int lifetime) {
        var cookie = ResponseCookie.from(NAME, token).httpOnly(true).secure(true)
                .sameSite("Lax").path("/api").maxAge(lifetime).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    @Override
    public String resolve(HttpServletRequest request) {
        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null) return bearer.resolve(request);
        if (!requested(request)) return null;
        // An expired cookie must never prevent reauthentication or removal.
        if ("POST".equals(request.getMethod()) && request.getRequestURI().startsWith("/api/auth/")) return null;
        var cookie = WebUtils.getCookie(request, NAME);
        return cookie == null ? null : cookie.getValue();
    }
}
