package com.frwss.system.controller;

import com.frwss.system.audit.service.AuditChainResult;
import com.frwss.system.audit.service.AuditService;
import com.frwss.system.reconciliation.model.ReconciliationResult;
import com.frwss.system.reconciliation.model.ReconciliationStatus;
import com.frwss.system.reconciliation.service.ReconciliationService;
import com.frwss.system.repository.AccountingRecordRepository;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class HomeControllerTest {
    @Test
    void showsOrphansSeparatelyFromReconciledRecordsAndReportsInvalidAuditChain() {
        var accounts = mock(AccountingRecordRepository.class);
        var reconciliation = mock(ReconciliationService.class);
        var audit = mock(AuditService.class);
        var chain = mock(AuditChainResult.class);
        var orphan = new ReconciliationResult();
        orphan.setStatus(ReconciliationStatus.ORPHAN);
        var pending = new ReconciliationResult();
        pending.setStatus(ReconciliationStatus.PENDING_APPROVAL);
        when(accounts.count()).thenReturn(8L);
        when(reconciliation.getAllResults()).thenReturn(List.of(orphan, pending));
        when(reconciliation.getResultsByStatus(ReconciliationStatus.ORPHAN)).thenReturn(List.of(orphan));
        when(reconciliation.getResultsByStatus(ReconciliationStatus.PENDING_APPROVAL)).thenReturn(List.of(pending));
        when(audit.getTotalLogCount()).thenReturn(12L);
        when(audit.verifyAuditChainDetailed()).thenReturn(chain);
        var model = new ExtendedModelMap();

        assertThat(new HomeController(accounts, reconciliation, audit).home(model)).isEqualTo("home");

        assertThat(model.asMap()).containsEntry("totalRecords", 8L)
                .containsEntry("reconciledCount", 1L)
                .containsEntry("orphanCount", 1L)
                .containsEntry("pendingApprovalCount", 1L)
                .containsEntry("auditCount", 12L)
                .containsEntry("chainValid", false);
    }
}
