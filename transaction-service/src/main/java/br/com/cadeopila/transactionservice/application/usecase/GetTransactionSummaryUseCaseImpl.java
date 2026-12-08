package br.com.cadeopila.transactionservice.application.usecase;

import br.com.cadeopila.transactionservice.core.domain.TransactionFilter;
import br.com.cadeopila.transactionservice.core.domain.TransactionSummary;
import br.com.cadeopila.transactionservice.core.ports.in.GetTransactionSummaryUseCase;
import br.com.cadeopila.transactionservice.core.ports.out.TransactionRepositoryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetTransactionSummaryUseCaseImpl implements GetTransactionSummaryUseCase {

    private final TransactionRepositoryPort transactionRepository;

    public GetTransactionSummaryUseCaseImpl(TransactionRepositoryPort transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public TransactionSummary summarize(TransactionFilter filter) {
        return TransactionSummary.summarize(transactionRepository.findAllMatching(filter));
    }
}
