package br.com.cadeopila.transactionservice.core.domain;

import br.com.cadeopila.transactionservice.core.exception.InvalidPaginationException;
import br.com.cadeopila.transactionservice.core.exception.InvalidTransactionFilterException;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Consulta paginada de transações: filtro (validado em {@link TransactionFilter}) mais paginação.
 */
public record TransactionQuery(TransactionFilter filter, PageQuery page) {

    public TransactionQuery {
        if (filter == null) {
            throw new InvalidTransactionFilterException("filter é obrigatório");
        }
        if (page == null) {
            throw new InvalidPaginationException("page: é obrigatório");
        }
    }

    public TransactionQuery(UUID userId, TransactionType type, TransactionStatus status,
                            LocalDate from, LocalDate to, PageQuery page) {
        this(new TransactionFilter(userId, type, status, from, to), page);
    }
}
