package com.frwss.system.integration;

import com.frwss.system.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "frwss.demo.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:demoaccess;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class DemoAccessIntegrationTest {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void provisionsDedicatedDemoWithoutReplacingEvaluatorAccounts() {
        var account = users.findByUsername("demo").orElseThrow();
        assertTrue(account.isEnabled());
        assertEquals(1, account.getRoles().size());
        assertEquals("ROLE_DEMO", account.getRoles().iterator().next().getName());
        assertTrue(account.getUserId() > 4);
        assertNull(account.getPinHash());
        assertEquals(1, users.countUsersByRole("ROLE_ADMIN"));
        assertEquals(1, users.countUsersByRole("ROLE_ENTRY_STAFF"));
        assertEquals(1, users.countUsersByRole("ROLE_APPROVER"));
        assertEquals(1, users.countUsersByRole("ROLE_AUDITOR"));
    }

    @Test
    void oneClickEntryCreatesARestrictedSessionWithoutCredentials() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Try Interactive Demo")));
        mvc.perform(post("/demo/login")).andExpect(result -> {
            int status = result.getResponse().getStatus();
            String location = result.getResponse().getRedirectedUrl();
            assertTrue(status == 403 || (status == 302 && location != null && !location.endsWith("/")),
                    () -> "Unauthenticated CSRF request returned " + status + " to " + location);
            var rejectedSession = result.getRequest().getSession(false);
            assertTrue(rejectedSession == null || rejectedSession.getAttribute(
                    HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY) == null);
        });
        var result = mvc.perform(post("/demo/login").with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/"))
                .andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        assertEquals(900, session.getMaxInactiveInterval());
        var security = (SecurityContext) session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertEquals("demo", security.getAuthentication().getName());
        assertNull(security.getAuthentication().getCredentials());
        assertEquals("ROLE_DEMO", security.getAuthentication().getAuthorities().iterator().next().getAuthority());
        mvc.perform(get("/").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Demo environment:")));
        mvc.perform(get("/admin/dashboard").session(session)).andExpect(status().isOk());
        for (String path : new String[]{"/admin/users", "/admin/tax-configurations"}) {
            mvc.perform(get(path).session(session)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("View only")))
                    .andExpect(content().string(not(containsString("href=\"" + path + "/create"))));
        }
        mvc.perform(get("/admin/dashboard").session(session))
                .andExpect(content().string(containsString("View users and roles")));
    }

    @Test
    void demoCanViewModulesButCannotEscalateOrMutateProtectedResources() throws Exception {
        for (String path : new String[]{"/ingestion/upload", "/reconciliation", "/workflow/approvals", "/audit/logs", "/reports", "/tax", "/payment/dashboard"}) {
            mvc.perform(get(path).with(user("demo").roles("DEMO"))).andExpect(status().isOk());
        }
        for (String path : new String[]{"/admin/users/create", "/admin/users/1/edit", "/admin/users/1/reset-pin", "/admin/tax-configurations/create", "/admin/tax-configurations/1/edit", "/admin/users/1/reset-password/form", "/security/switch-account", "/security/verify-pin", "/messages/compose"}) {
            mvc.perform(get(path).with(user("demo").roles("DEMO"))).andExpect(status().isForbidden());
        }
        for (String path : new String[]{"/admin/users/create", "/admin/users/1/edit", "/admin/users/bulk/enable", "/admin/tax-configurations/create", "/admin/tax-configurations/1/edit", "/admin/tax-configurations/1/activate", "/admin/tax-configurations/1/deactivate", "/admin/users/1/disable", "/audit/acknowledge-break", "/api/webhooks/payment", "/api/workflows", "/messages/send", "/ingestion/bulk-upload", "/ingestion/manual/update", "/workflow/1/transition"}) {
            mvc.perform(post(path).with(user("demo").roles("DEMO")).with(csrf()))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put("/api/workflows/1/state").with(user("demo").roles("DEMO")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/payment/api/process").with(user("demo").roles("DEMO")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/admin/users/1/edit").with(user("demo").roles("DEMO", "ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorsKeepTheirExistingManagementControls() throws Exception {
        for (String path : new String[]{"/admin/users", "/admin/tax-configurations"}) {
            mvc.perform(get(path).with(user("admin").roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("View only"))))
                    .andExpect(content().string(containsString("href=\"" + path + "/create")));
        }
    }

    @Test
    void browserTabBrandIsAvailableBeforeAndAfterLogin() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/images/frwss-mark.svg")));
        mvc.perform(get("/").with(user("demo").roles("DEMO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/images/frwss-mark.svg")));
        mvc.perform(get("/admin/dashboard").with(user("demo").roles("DEMO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/images/frwss-mark.svg")));
        mvc.perform(get("/images/frwss-mark.svg"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<svg")));
    }

    @Test
    void teamFooterAndPresentationAreAvailableToDemoUsers() throws Exception {
        mvc.perform(get("/admin/dashboard").with(user("demo").roles("DEMO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Meet the Team")))
                .andExpect(content().string(containsString("Close the Team")))
                .andExpect(content().string(containsString("frwssTeamDialog")))
                .andExpect(content().string(containsString("/images/team/about-stage.txt")))
                .andExpect(content().string(containsString("View GitHub Repository")));
        mvc.perform(get("/images/team/about-stage.txt"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("About FRWSS")))
                .andExpect(content().string(containsString("NAVINDU RAJAMANTHRI")))
                .andExpect(content().string(containsString("frwss-team-active")))
                .andExpect(content().string(not(containsString("Example"))));
        mvc.perform(get("/js/team-footer.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("showModal")));
    }

    @Test
    void guestUploadsAreBoundedAndSampleDataIsAvailable() throws Exception {
        mvc.perform(get("/demo-samples/receipts.csv").with(user("demo").roles("DEMO")))
                .andExpect(status().isOk());
        MockMultipartFile file = new MockMultipartFile("file", "oversize.csv", "text/csv", new byte[256 * 1024 + 1]);
        mvc.perform(multipart("/ingestion/preview").file(file).param("dataType", "RECEIPT")
                        .with(user("demo").roles("DEMO")).with(csrf()))
                .andExpect(status().isOk()).andExpect(view().name("ingestion/upload"))
                .andExpect(model().attribute("error", containsString("256 KB")));
    }
}
