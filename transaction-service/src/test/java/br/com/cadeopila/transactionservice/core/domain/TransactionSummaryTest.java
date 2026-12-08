package br.com.cadeopila.transactionservice.core.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionSummaryTest {

    private static final Instant NOW = Instant.parse("2026-11-06T13:00:00Z");

    private static Transaction tx(TransactionStatus status, String amount) {
        return Transaction.rehydrate(UUID.randomUUID(), UUID.randomUUID(), null, TransactionType.DEPOSIT,
                new BigDecimal(amount), "x", TransactionCategory.OTHER, status, null, NOW,
                List.of(), NOW, NOW, null, 0L);
    }

    private static List<Transaction> approved(String... amounts) {
        var list = new ArrayList<Transaction>();
        for (String a : amounts) {
            list.add(tx(TransactionStatus.APPROVED, a));
        }
        return list;
    }

    @Test
    void deveCalcularMaxMinEmOrdemCrescente() {
        var s = TransactionSummary.summarize(approved("10.00", "20.00", "30.00"));
        assertThat(s.maxApprovedAmount()).isEqualByComparingTo("30.00");
        assertThat(s.minApprovedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveCalcularMaxMinEmOrdemDecrescente() {
        var s = TransactionSummary.summarize(approved("30.00", "20.00", "10.00"));
        assertThat(s.maxApprovedAmount()).isEqualByComparingTo("30.00");
        assertThat(s.minApprovedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveCalcularMaxMinEmOrdemEmbaralhada() {
        var s = TransactionSummary.summarize(approved("20.00", "5.00", "30.00", "10.00", "7.50"));
        assertThat(s.maxApprovedAmount()).isEqualByComparingTo("30.00");
        assertThat(s.minApprovedAmount()).isEqualByComparingTo("5.00");
    }

    @Test
    void deveTratarUnicaAprovada() {
        var s = TransactionSummary.summarize(approved("42.00"));
        assertThat(s.maxApprovedAmount()).isEqualByComparingTo("42.00");
        assertThat(s.minApprovedAmount()).isEqualByComparingTo("42.00");
        assertThat(s.approvedCount()).isEqualTo(1);
    }

    @Test
    void deveTratarValoresIguais() {
        var s = TransactionSummary.summarize(approved("15.00", "15.00", "15.00"));
        assertThat(s.maxApprovedAmount()).isEqualByComparingTo("15.00");
        assertThat(s.minApprovedAmount()).isEqualByComparingTo("15.00");
        assertThat(s.approvedCount()).isEqualTo(3);
        assertThat(s.approvedTotalAmount()).isEqualByComparingTo("45.00");
    }

    @Test
    void deveIgnorarRejeitadasNoMaxMinENaSomaDeAprovadas() {
        var list = approved("10.00", "20.00");
        list.add(tx(TransactionStatus.REJECTED, "1000.00"));
        list.add(tx(TransactionStatus.REJECTED, "1.00"));
        list.add(tx(TransactionStatus.REJECTED, "2.50"));

        var s = TransactionSummary.summarize(list);

        assertThat(s.approvedCount()).isEqualTo(2);
        assertThat(s.approvedTotalAmount()).isEqualByComparingTo("30.00");
        assertThat(s.rejectedCount()).isEqualTo(3);
        assertThat(s.rejectedTotalAmount()).isEqualByComparingTo("1003.50");
        assertThat(s.maxApprovedAmount()).isEqualByComparingTo("20.00");
        assertThat(s.minApprovedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveTratarSoRejeitadasSemExcecao() {
        var s = TransactionSummary.summarize(List.of(tx(TransactionStatus.REJECTED, "9.00")));
        assertThat(s.approvedCount()).isZero();
        assertThat(s.approvedTotalAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(s.maxApprovedAmount()).isNull();
        assertThat(s.minApprovedAmount()).isNull();
        assertThat(s.rejectedCount()).isEqualTo(1);
    }

    @Test
    void deveTratarListaVazia() {
        assertVazio(TransactionSummary.summarize(List.of()));
    }

    @Test
    void deveTratarNuloComoListaVazia() {
        assertVazio(TransactionSummary.summarize(null));
    }

    @Test
    void deveSomarCentavos() {
        var s = TransactionSummary.summarize(approved("10.10", "20.20", "0.05"));
        assertThat(s.approvedTotalAmount()).isEqualByComparingTo("30.35");
        assertThat(s.minApprovedAmount()).isEqualByComparingTo("0.05");
    }

    private static void assertVazio(TransactionSummary s) {
        assertThat(s.approvedCount()).isZero();
        assertThat(s.rejectedCount()).isZero();
        assertThat(s.approvedTotalAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(s.rejectedTotalAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(s.maxApprovedAmount()).isNull();
        assertThat(s.minApprovedAmount()).isNull();
    }
}
