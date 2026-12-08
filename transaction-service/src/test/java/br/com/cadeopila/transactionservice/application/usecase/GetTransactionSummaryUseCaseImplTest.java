package br.com.cadeopila.transactionservice.application.usecase;

import br.com.cadeopila.transactionservice.core.domain.Transaction;
import br.com.cadeopila.transactionservice.core.domain.TransactionCategory;
import br.com.cadeopila.transactionservice.core.domain.TransactionFilter;
import br.com.cadeopila.transactionservice.core.domain.TransactionStatus;
import br.com.cadeopila.transactionservice.core.domain.TransactionType;
import br.com.cadeopila.transactionservice.core.ports.out.TransactionRepositoryPort;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetTransactionSummaryUseCaseImplTest {

    private final TransactionRepositoryPort repository = mock(TransactionRepositoryPort.class);
    private final GetTransactionSummaryUseCaseImpl useCase = new GetTransactionSummaryUseCaseImpl(repository);
    private static final Instant NOW = Instant.parse("2026-11-06T13:00:00Z");

    private static Transaction tx(TransactionStatus status, String amount) {
        return Transaction.rehydrate(UUID.randomUUID(), UUID.randomUUID(), null, TransactionType.DEPOSIT,
                new BigDecimal(amount), "x", TransactionCategory.OTHER, status, null, NOW,
                List.of(), NOW, NOW, null, 0L);
    }

    @Test
    void deveDelegarAoPortECalcularSummary() {
        var filter = new TransactionFilter(UUID.randomUUID(), null, null, null, null);
        when(repository.findAllMatching(filter)).thenReturn(List.of(
                tx(TransactionStatus.APPROVED, "10.00"), tx(TransactionStatus.APPROVED, "30.00"),
                tx(TransactionStatus.REJECTED, "99.00")));

        var summary = useCase.summarize(filter);

        var captor = ArgumentCaptor.forClass(TransactionFilter.class);
        verify(repository).findAllMatching(captor.capture());
        assertThat(captor.getValue()).isSameAs(filter);
        assertThat(summary.approvedCount()).isEqualTo(2);
        assertThat(summary.rejectedCount()).isEqualTo(1);
        assertThat(summary.maxApprovedAmount()).isEqualByComparingTo("30.00");
        assertThat(summary.minApprovedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void deveDevolverSummaryZeradoParaListaVazia() {
        var filter = new TransactionFilter(UUID.randomUUID(), null, null, null, null);
        when(repository.findAllMatching(filter)).thenReturn(List.of());

        var summary = useCase.summarize(filter);

        assertThat(summary.approvedCount()).isZero();
        assertThat(summary.rejectedCount()).isZero();
        assertThat(summary.maxApprovedAmount()).isNull();
        assertThat(summary.minApprovedAmount()).isNull();
    }
}
