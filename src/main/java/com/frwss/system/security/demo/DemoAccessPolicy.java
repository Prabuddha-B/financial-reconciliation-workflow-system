package com.frwss.system.security.demo;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.util.List;

/** Explicit public-demo permission boundary; evaluator permissions are unchanged. */
public final class DemoAccessPolicy {
    public static final String ROLE = "ROLE_DEMO";
    public static final String USERNAME = "demo";

    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    private static final List<RequestMatcher> ALLOWED = List.of(
            get("/"), get("/demo-samples/**"), get("/ingestion"), get("/ingestion/dashboard"),
            get("/ingestion/upload"), get("/ingestion/manual"), get("/ingestion/manual-entry"),
            post("/ingestion/upload"), post("/ingestion/preview"), post("/ingestion/save"),
            post("/ingestion/manual/add"),
            get("/reconciliation/**"), post("/reconciliation/run-exact"),
            post("/reconciliation/run-partial"), post("/reconciliation/run-one-to-many"),
            post("/reconciliation/manual-review/{id}/send-to-workflow"),
            get("/payment/**"), post("/payment/api/process"), post("/payment/api/refund/{id}"),
            post("/payment/api/reconcile"),
            get("/workflow/**"), get("/api/workflows/**"),
            get("/reports"), get("/reports/download"), post("/reports/generate"),
            get("/tax"), post("/tax/estimate"),
            get("/audit/logs"), get("/audit/verify-detailed"),
            get("/admin/dashboard"), get("/admin/users"), get("/admin/tax-configurations"),
            get("/messages/inbox"), get("/messages/sent"), get("/messages/view/{id}"),
            get("/messages/api/**"), get("/notifications"), get("/notifications/api/**")
    );

    private DemoAccessPolicy() { }

    private static RequestMatcher get(String pattern) { return PATHS.matcher(HttpMethod.GET, pattern); }
    private static RequestMatcher post(String pattern) { return PATHS.matcher(HttpMethod.POST, pattern); }

    public static boolean isDemo(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ROLE.equals(authority.getAuthority()));
    }

    public static boolean allows(HttpServletRequest request) {
        return ALLOWED.stream().anyMatch(matcher -> matcher.matches(request));
    }
}
