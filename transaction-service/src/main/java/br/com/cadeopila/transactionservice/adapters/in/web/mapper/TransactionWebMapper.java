package br.com.cadeopila.transactionservice.adapters.in.web.mapper;

import br.com.cadeopila.transactionservice.adapters.in.web.dto.AccountResponse;
import br.com.cadeopila.transactionservice.adapters.in.web.dto.CreateTransactionRequest;
import br.com.cadeopila.transactionservice.adapters.in.web.dto.CreateTransactionResponse;
import br.com.cadeopila.transactionservice.adapters.in.web.dto.ExchangeQuoteResponse;
import br.com.cadeopila.transactionservice.adapters.in.web.dto.ExchangeResponse;
import br.com.cadeopila.transactionservice.adapters.in.web.dto.TransactionResponse;
import br.com.cadeopila.transactionservice.adapters.in.web.dto.TransactionSummaryResponse;
import br.com.cadeopila.transactionservice.adapters.in.web.dto.UpdateTransactionMetadataRequest;
import br.com.cadeopila.transactionservice.core.domain.Transaction;
import br.com.cadeopila.transactionservice.core.domain.TransactionSummary;
import br.com.cadeopila.transactionservice.core.ports.in.CreateTransactionUseCase;
import br.com.cadeopila.transactionservice.core.ports.in.UpdateTransactionMetadataUseCase;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class TransactionWebMapper {

    private static final String EXCHANGE_UNAVAILABLE_MESSAGE = "Conversão indisponível no momento";

    public CreateTransactionUseCase.Command toCommand(CreateTransactionRequest request, UUID userId) {
        return new CreateTransactionUseCase.Command(
                userId,
                request.type(),
                request.amount(),
                request.description(),
                request.category(),
                request.destinationUserId(),
                request.categoryLevel1(),
                request.categoryLevel2(),
                Boolean.TRUE.equals(request.isFixed()),
                Boolean.TRUE.equals(request.isRecurring()));
    }

    public CreateTransactionResponse toCreateResponse(CreateTransactionUseCase.Result result) {
        var transaction = result.transaction();
        return new CreateTransactionResponse(
                transaction.getId(),
                transaction.getStatus(),
                transaction.getRejectionReason(),
                toExchange(transaction),
                new AccountResponse(result.balanceAfter()));
    }

    public UpdateTransactionMetadataUseCase.Command toCommand(UUID id, UUID userId,
                                                              UpdateTransactionMetadataRequest request) {
        return new UpdateTransactionMetadataUseCase.Command(id, userId, request.description(), request.category());
    }

    public TransactionResponse toResponse(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getUserId(),
                transaction.getDestinationUserId(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getDescription(),
                transaction.getCategory(),
                transaction.getStatus(),
                transaction.getRejectionReason(),
                transaction.getOccurredAt(),
                transaction.getCreatedAt(),
                transaction.getUpdatedAt(),
                toExchange(transaction));
    }

    public TransactionSummaryResponse toSummaryResponse(TransactionSummary summary) {
        return new TransactionSummaryResponse(
                summary.approvedCount(),
                summary.approvedTotalAmount(),
                summary.rejectedCount(),
                summary.rejectedTotalAmount(),
                summary.maxApprovedAmount(),
                summary.minApprovedAmount());
    }

    private ExchangeResponse toExchange(Transaction transaction) {
        var quotes = transaction.getExchangeQuotes().stream()
                .map(q -> new ExchangeQuoteResponse(q.currency(), q.rate(), q.convertedAmount(), q.source(), q.quotedAt()))
                .toList();
        boolean available = !quotes.isEmpty();
        String message = available ? null : EXCHANGE_UNAVAILABLE_MESSAGE;
        return new ExchangeResponse(available, transaction.getAmount(), message, quotes);
    }
}
