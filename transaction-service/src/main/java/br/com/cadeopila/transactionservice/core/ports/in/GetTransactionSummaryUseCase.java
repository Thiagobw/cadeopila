package br.com.cadeopila.transactionservice.core.ports.in;

import br.com.cadeopila.transactionservice.core.domain.TransactionFilter;
import br.com.cadeopila.transactionservice.core.domain.TransactionSummary;

/** Caso de uso: resumo consolidado (contagens, totais e maior/menor aprovada) das transações filtradas. */
public interface GetTransactionSummaryUseCase {

    TransactionSummary summarize(TransactionFilter filter);
}
