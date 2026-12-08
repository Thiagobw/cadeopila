package br.com.cadeopila.transactionservice.adapters.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Resumo consolidado das transações do usuário para os filtros informados. "
        + "Sem paginação e sem lista de itens.")
public record TransactionSummaryResponse(

        @Schema(description = "Quantidade de transações aprovadas no período/filtro", example = "3")
        long approvedCount,

        @Schema(description = "Soma dos valores das transações aprovadas", example = "450.00")
        BigDecimal approvedTotalAmount,

        @Schema(description = "Quantidade de transações rejeitadas no período/filtro", example = "2")
        long rejectedCount,

        @Schema(description = "Soma dos valores das transações rejeitadas", example = "5020.00")
        BigDecimal rejectedTotalAmount,

        @Schema(description = "Maior valor entre as transações aprovadas; "
                + "nulo quando não há transações aprovadas no período/filtro",
                example = "300.00", nullable = true)
        BigDecimal maxApprovedAmount,

        @Schema(description = "Menor valor entre as transações aprovadas; "
                + "nulo quando não há transações aprovadas no período/filtro",
                example = "50.00", nullable = true)
        BigDecimal minApprovedAmount
) {}
