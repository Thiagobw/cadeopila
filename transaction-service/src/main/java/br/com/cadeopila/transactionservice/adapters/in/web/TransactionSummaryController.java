package br.com.cadeopila.transactionservice.adapters.in.web;

import br.com.cadeopila.transactionservice.adapters.in.web.dto.TransactionSummaryResponse;
import br.com.cadeopila.transactionservice.adapters.in.web.mapper.TransactionWebMapper;
import br.com.cadeopila.transactionservice.core.domain.TransactionFilter;
import br.com.cadeopila.transactionservice.core.domain.TransactionStatus;
import br.com.cadeopila.transactionservice.core.domain.TransactionType;
import br.com.cadeopila.transactionservice.core.ports.in.GetTransactionSummaryUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@Validated
@Tag(name = "Transações")
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionSummaryController {

    private final GetTransactionSummaryUseCase getTransactionSummary;
    private final TransactionWebMapper mapper;

    public TransactionSummaryController(GetTransactionSummaryUseCase getTransactionSummary,
                                        TransactionWebMapper mapper) {
        this.getTransactionSummary = getTransactionSummary;
        this.mapper = mapper;
    }

    @Operation(summary = "Resumo consolidado das transações do usuário",
            description = "Usa exatamente os mesmos filtros opcionais de GET /api/v1/transactions "
                    + "(tipo, status e período com datas inclusivas). Sem paginação e sem lista de itens: "
                    + "devolve apenas contagem e soma das aprovadas, contagem e soma das rejeitadas, "
                    + "e o maior e o menor valor entre as aprovadas do período.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resumo consolidado",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = TransactionSummaryResponse.class))),
            @ApiResponse(responseCode = "400", description = "Parâmetros inválidos (ex.: período invertido, tipo/data inválidos)"),
            @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    @GetMapping("/summary")
    public ResponseEntity<TransactionSummaryResponse> summary(
            @Parameter(hidden = true) @AuthenticationPrincipal UUID userId,
            @Parameter(description = "Filtra por tipo da transação. Opcional.",
                    schema = @Schema(implementation = TransactionType.class))
            @RequestParam(required = false) TransactionType type,
            @Parameter(description = "Filtra por status. Opcional.",
                    schema = @Schema(implementation = TransactionStatus.class))
            @RequestParam(required = false) TransactionStatus status,
            @Parameter(description = "Início do período (inclusivo), formato ISO yyyy-MM-dd (ex.: 2026-11-01). "
                    + "Opcional. Deve ser <= to.",
                    example = "2026-11-01", schema = @Schema(type = "string", format = "date"))
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Fim do período (inclusivo), formato ISO yyyy-MM-dd (ex.: 2026-11-30). "
                    + "Opcional. Deve ser >= from.",
                    example = "2026-11-30", schema = @Schema(type = "string", format = "date"))
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        var summary = getTransactionSummary.summarize(new TransactionFilter(userId, type, status, from, to));
        return ResponseEntity.ok(mapper.toSummaryResponse(summary));
    }
}
