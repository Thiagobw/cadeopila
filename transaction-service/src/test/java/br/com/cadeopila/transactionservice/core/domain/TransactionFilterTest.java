package br.com.cadeopila.transactionservice.core.domain;

import br.com.cadeopila.transactionservice.core.exception.InvalidTransactionFilterException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionFilterTest {

    @Test
    void deveRejeitarUserIdNulo() {
        assertThatThrownBy(() -> new TransactionFilter(null, null, null, null, null))
                .isInstanceOf(InvalidTransactionFilterException.class)
                .hasMessage("userId é obrigatório");
    }

    @Test
    void deveRejeitarFromDepoisDeTo() {
        assertThatThrownBy(() -> new TransactionFilter(UUID.randomUUID(), null, null,
                LocalDate.of(2026, 5, 2), LocalDate.of(2026, 5, 1)))
                .isInstanceOf(InvalidTransactionFilterException.class)
                .hasMessage("from não pode ser depois de to");
    }

    @Test
    void deveAceitarFromIgualATo() {
        var day = LocalDate.of(2026, 5, 1);
        assertThat(new TransactionFilter(UUID.randomUUID(), null, null, day, day).from()).isEqualTo(day);
    }

    @Test
    void deveAceitarPeriodoTypeEStatusNulos() {
        var filter = new TransactionFilter(UUID.randomUUID(), null, null, null, null);
        assertThat(filter.type()).isNull();
        assertThat(filter.status()).isNull();
        assertThat(filter.from()).isNull();
        assertThat(filter.to()).isNull();
    }
}
