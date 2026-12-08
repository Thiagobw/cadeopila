package br.com.cadeopila.transactionservice.core.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Resumo consolidado de transações: contagem e total por status, e maior/menor valor entre as
 * APROVADAS (nulos quando não há aprovadas). Rejeitadas nunca entram em max/min nem na soma de aprovadas.
 */
public record TransactionSummary(
        long approvedCount,
        BigDecimal approvedTotalAmount,
        long rejectedCount,
        BigDecimal rejectedTotalAmount,
        BigDecimal maxApprovedAmount,
        BigDecimal minApprovedAmount
) {

    public static TransactionSummary summarize(List<Transaction> transactions) {
        long approvedCount = 0;
        long rejectedCount = 0;
        BigDecimal approvedTotal = BigDecimal.ZERO;
        BigDecimal rejectedTotal = BigDecimal.ZERO;
        BigDecimal max = null;
        BigDecimal min = null;

        if (transactions != null) {
            for (Transaction tx : transactions) {
                BigDecimal amount = tx.getAmount();
                if (tx.getStatus() == TransactionStatus.APPROVED) {
                    approvedCount++;
                    approvedTotal = approvedTotal.add(amount);
                    if (max == null || amount.compareTo(max) > 0) {
                        max = amount;
                    }
                    if (min == null || amount.compareTo(min) < 0) {
                        min = amount;
                    }
                } else if (tx.getStatus() == TransactionStatus.REJECTED) {
                    rejectedCount++;
                    rejectedTotal = rejectedTotal.add(amount);
                }
            }
        }

        return new TransactionSummary(approvedCount, approvedTotal.setScale(2, RoundingMode.HALF_UP),
                rejectedCount, rejectedTotal.setScale(2, RoundingMode.HALF_UP), max, min);
    }
}
