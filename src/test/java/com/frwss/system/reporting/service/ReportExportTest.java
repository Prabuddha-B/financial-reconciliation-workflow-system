package com.frwss.system.reporting.service;

import com.frwss.system.reconciliation.model.ReconciliationResult;
import com.frwss.system.reconciliation.model.ReconciliationStatus;
import com.frwss.system.reporting.dto.ReportFilterDto;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReportExportTest {
    @Test
    void workbookContainsReconciliationDetailsAndStatistics() throws Exception {
        byte[] bytes = new ExcelReportService().generateReconciliationReport(
                List.of(exactMatch()), new ReportFilterDto());

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(3);
            assertThat(workbook.getSheet("Summary")).isNotNull();
            var detail = workbook.getSheet("Details").getRow(1);
            assertThat(detail.getCell(1).getStringCellValue()).isEqualTo("ACC-TEST-001");
            assertThat(detail.getCell(4).getStringCellValue()).isEqualTo("EXACT");
            assertThat(workbook.getSheet("Statistics").getLastRowNum()).isPositive();
        }
    }

    @Test
    void pdfContainsTheExportedRecord() throws Exception {
        byte[] bytes = new PdfReportService().generateReconciliationReport(
                List.of(exactMatch()), new ReportFilterDto());
        PdfReader reader = new PdfReader(bytes);
        try {
            assertThat(reader.getNumberOfPages()).isPositive();
            var extractor = new PdfTextExtractor(reader);
            var text = new StringBuilder();
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                text.append(extractor.getTextFromPage(page));
            }
            assertThat(text.toString().replaceAll("\\s+", "")).contains("ACC-TEST-001", "EXACT");
        } finally {
            reader.close();
        }
    }

    private ReconciliationResult exactMatch() {
        var result = new ReconciliationResult();
        result.setId(1L);
        result.setAccountingRecordId("ACC-TEST-001");
        result.setStatus(ReconciliationStatus.EXACT);
        result.setConfidenceScore(100.0);
        return result;
    }
}
