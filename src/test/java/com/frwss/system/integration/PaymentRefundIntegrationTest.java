package com.frwss.system.integration;

import com.frwss.system.audit.model.AuditActionType;
import com.frwss.system.audit.repository.AuditLogRepository;
import com.frwss.system.payment.model.PaymentTransaction;
import com.frwss.system.payment.repository.PaymentTransactionRepository;
import com.frwss.system.payment.service.SimulatedPaymentGatewayService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PaymentRefundIntegrationTest {
    @Autowired private SimulatedPaymentGatewayService gateway;
    @Autowired private PaymentTransactionRepository transactions;
    @Autowired private AuditLogRepository auditLogs;
    @Autowired private EntityManager entityManager;

    @Test
    void refundPersistsStatusAndAuditEntryAndRejectsSecondRefund() {
        var payment = new PaymentTransaction();
        payment.setTransactionId("TXN-REFUND-TEST");
        payment.setAccountingRecordId("ACC-REFUND-TEST");
        payment.setAmount(new BigDecimal("125.00"));
        payment.setPaymentMethod("CARD");
        payment.setGateway("SIMULATED");
        payment.setStatus("SUCCESS");
        transactions.saveAndFlush(payment);
        entityManager.clear();

        assertThat(gateway.refundPayment(payment.getTransactionId()).getStatus()).isEqualTo("REFUNDED");
        entityManager.flush();
        entityManager.clear();

        assertThat(gateway.getPaymentStatus(payment.getTransactionId()).getStatus()).isEqualTo("REFUNDED");
        assertThat(auditLogs.findAll()).anySatisfy(entry -> {
            assertThat(entry.getActionType()).isEqualTo(AuditActionType.PAYMENT_REFUNDED);
            assertThat(entry.getEntityId()).isEqualTo(payment.getTransactionId());
        });
        assertThrows(RuntimeException.class, () -> gateway.refundPayment(payment.getTransactionId()));
    }
}
