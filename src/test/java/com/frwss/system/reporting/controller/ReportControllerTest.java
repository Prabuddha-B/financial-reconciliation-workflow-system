package com.frwss.system.reporting.controller;

import com.frwss.system.audit.service.AuditService;
import com.frwss.system.reconciliation.model.ReconciliationResult;
import com.frwss.system.reconciliation.model.ReconciliationStatus;
import com.frwss.system.reconciliation.service.ReconciliationService;
import com.frwss.system.reporting.dto.ReportFilterDto;
import com.frwss.system.reporting.service.ExcelReportService;
import com.frwss.system.reporting.service.PdfReportService;
import com.frwss.system.security.SecurityContextAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ReportControllerTest {
    @Test
    void exportsOnlyMatchingRecordsAndConsumesTheDownload() {
        var reconciliation = mock(ReconciliationService.class);
        var pdf = mock(PdfReportService.class);
        var controller = new ReportController(reconciliation, pdf, mock(ExcelReportService.class),
                mock(AuditService.class), mock(SecurityContextAdapter.class));
        var exact = new ReconciliationResult();
        exact.setStatus(ReconciliationStatus.EXACT);
        var orphan = new ReconciliationResult();
        orphan.setStatus(ReconciliationStatus.ORPHAN);
        when(reconciliation.getAllResults()).thenReturn(List.of(exact, orphan));
        var filter = new ReportFilterDto();
        filter.setStatus("EXACT");
        filter.setReportType("PDF");
        byte[] file = {1, 2, 3};
        when(pdf.generateReconciliationReport(List.of(exact), filter)).thenReturn(file);
        var model = new ExtendedModelMap();
        var session = new MockHttpSession();

        assertThat(controller.downloadReport(session).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.generateReport(filter, model, session)).isEqualTo("report/reports");
        assertThat(model.asMap()).containsEntry("resultCount", 1).containsEntry("totalResults", 2);

        var download = controller.downloadReport(session);
        assertThat(download.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(download.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(download.getBody()).containsExactly(file);
        assertThat(controller.downloadReport(session).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
