package com.frwss.system.integration;

import com.frwss.system.audit.model.AuditActionType;
import com.frwss.system.audit.repository.AuditLogRepository;
import com.frwss.system.model.AccountingRecord;
import com.frwss.system.model.Receipt;
import com.frwss.system.reconciliation.model.ReconciliationStatus;
import com.frwss.system.reconciliation.repository.ReconciliationResultRepository;
import com.frwss.system.repository.AccountingRecordRepository;
import com.frwss.system.repository.ReceiptRepository;
import com.frwss.system.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OperationalWorkflowIntegrationTest {
    @Autowired private WebApplicationContext context;
    @Autowired private AccountingRecordRepository accounts;
    @Autowired private ReceiptRepository receipts;
    @Autowired private ReconciliationResultRepository results;
    @Autowired private AuditLogRepository audit;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder encoder;
    @Autowired private EntityManager entityManager;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void reconcilesMatchingAndUnmatchedRecordsAndExportsTheFilteredWorkbook() throws Exception {
        seedRecords();
        mvc.perform(post("/reconciliation/run-exact").with(user("operator").roles("ENTRY_STAFF")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        entityManager.flush();
        entityManager.clear();

        var exact = results.findByAccountingRecordId("ACC-INT-MATCH").orElseThrow();
        assertThat(exact.getStatus()).isEqualTo(ReconciliationStatus.EXACT);
        assertThat(exact.getMatchedRecordId()).isEqualTo("REC-INT-MATCH");
        assertThat(results.findByAccountingRecordId("ACC-INT-ORPHAN").orElseThrow().getStatus())
                .isEqualTo(ReconciliationStatus.ORPHAN);
        assertThat(audit.findAll()).anySatisfy(entry -> {
            assertThat(entry.getEntityId()).isEqualTo("ACC-INT-MATCH");
            assertThat(entry.getActionType()).isEqualTo(AuditActionType.EXACT_MATCH_FOUND);
        });

        var session = new MockHttpSession();
        mvc.perform(post("/reports/generate").session(session).with(user("reviewer").roles("AUDITOR"))
                        .with(csrf()).param("reportType", "EXCEL").param("status", "EXACT"))
                .andExpect(status().isOk()).andExpect(model().attribute("reportData", true));
        byte[] export = mvc.perform(get("/reports/download").session(session).with(user("reviewer").roles("AUDITOR")))
                .andExpect(status().isOk()).andExpect(header().exists("Content-Disposition"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(export))) {
            var details = workbook.getSheet("Details");
            assertThat(details.getRow(1).getCell(1).getStringCellValue()).isEqualTo("ACC-INT-MATCH");
            assertThat(details.getLastRowNum()).isEqualTo(1);
        }
        mvc.perform(get("/reports/download").session(session).with(user("reviewer").roles("AUDITOR")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void administratorCreatesAUserWhoCanSignInWithThePersistedPassword() throws Exception {
        mvc.perform(post("/admin/users/create").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("username", "integration-reviewer").param("password", "fixture-pass-123")
                        .param("role", "ROLE_AUDITOR").param("pin", "1234").param("confirmPin", "1234"))
                .andExpect(redirectedUrl("/admin/users"));
        entityManager.flush();
        entityManager.clear();
        var account = users.findByUsername("integration-reviewer").orElseThrow();
        assertThat(account.isEnabled()).isTrue();
        assertThat(encoder.matches("1234", account.getPinHash())).isTrue();

        mvc.perform(post("/login").with(csrf()).param("username", "integration-reviewer")
                        .param("password", "fixture-pass-123"))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void protectedRoutesRequireAuthenticationAndAdminChangesRequireCsrf() throws Exception {
        mvc.perform(get("/reports")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/users/create").with(user("admin").roles("ADMIN"))
                        .param("username", "csrf-blocked-user").param("password", "fixture-pass-123")
                        .param("role", "ROLE_AUDITOR").param("pin", "1234").param("confirmPin", "1234"))
                .andExpect(redirectedUrl("/login?expired=true"));
        assertThat(users.findByUsername("csrf-blocked-user")).isEmpty();
        mvc.perform(post("/admin/users/create").with(user("reviewer").roles("AUDITOR")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    private void seedRecords() {
        var date = LocalDate.of(2025, 3, 1);
        var amount = new BigDecimal("125.00");
        var receipt = new Receipt();
        receipt.setReceiptId("REC-INT-MATCH");
        receipt.setReferenceNo("REF-INT-MATCH");
        receipt.setReceiptDate(date);
        receipt.setAmount(amount);
        receipts.saveAndFlush(receipt);

        saveAccount("ACC-INT-MATCH", "REF-INT-MATCH", date, amount);
        saveAccount("ACC-INT-ORPHAN", "REF-INT-ORPHAN", date, amount);
    }

    private void saveAccount(String id, String reference, LocalDate date, BigDecimal amount) {
        var account = new AccountingRecord();
        account.setRecordId(id);
        account.setReferenceNo(reference);
        account.setModule("RECEIPT");
        account.setRecordDate(date);
        account.setAmount(amount);
        account.setEnteredBy("operator");
        account.setCreatedAt(LocalDateTime.now());
        accounts.saveAndFlush(account);
    }
}
