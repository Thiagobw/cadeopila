package br.com.cadeopila.transactionservice.integration;

import br.com.cadeopila.transactionservice.core.domain.NewTransaction;
import br.com.cadeopila.transactionservice.core.domain.RejectionReason;
import br.com.cadeopila.transactionservice.core.domain.Transaction;
import br.com.cadeopila.transactionservice.core.domain.TransactionType;
import br.com.cadeopila.transactionservice.core.ports.out.TransactionRepositoryPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@Transactional
class TransactionSummaryIntegrationTest {

    private static final UUID USER_A = UUID.randomUUID();
    private static final UUID USER_B = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-30T13:00:01Z");
    private static final Instant DAY_1 = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant MID = Instant.parse("2026-11-15T12:00:00Z");
    private static final Instant DAY_30 = Instant.parse("2026-11-30T15:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionRepositoryPort repository;

    @BeforeEach
    void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                USER_A, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void seed() {
        repository.save(approved(USER_A, "100.00", MID));
        repository.save(approved(USER_A, "300.00", MID));
        repository.save(approved(USER_A, "50.00", MID));
        repository.save(rejected(USER_A, "5000.00", MID));
        repository.save(rejected(USER_A, "20.00", MID));
    }

    @Test
    @DisplayName("Resumo deve somar aprovadas/rejeitadas e calcular max/min só das aprovadas")
    void resumoCompleto() throws Exception {
        seed();
        mockMvc.perform(get("/api/v1/transactions/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(3))
                .andExpect(jsonPath("$.approvedTotalAmount").value(450.00))
                .andExpect(jsonPath("$.rejectedCount").value(2))
                .andExpect(jsonPath("$.rejectedTotalAmount").value(5020.00))
                .andExpect(jsonPath("$.maxApprovedAmount").value(300.00))
                .andExpect(jsonPath("$.minApprovedAmount").value(50.00));
    }

    @Test
    @DisplayName("Filtro status=APPROVED zera as rejeitadas")
    void filtroApproved() throws Exception {
        seed();
        mockMvc.perform(get("/api/v1/transactions/summary").param("status", "APPROVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(3))
                .andExpect(jsonPath("$.rejectedCount").value(0))
                .andExpect(jsonPath("$.rejectedTotalAmount").value(0));
    }

    @Test
    @DisplayName("Filtro status=REJECTED zera as aprovadas e deixa max/min nulos")
    void filtroRejected() throws Exception {
        seed();
        mockMvc.perform(get("/api/v1/transactions/summary").param("status", "REJECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(0))
                .andExpect(jsonPath("$.approvedTotalAmount").value(0))
                .andExpect(jsonPath("$.rejectedCount").value(2))
                .andExpect(jsonPath("$.maxApprovedAmount").value(nullValue()))
                .andExpect(jsonPath("$.minApprovedAmount").value(nullValue()));
    }

    @Test
    @DisplayName("Período sem transações deve retornar 200 zerado")
    void periodoVazio() throws Exception {
        seed();
        mockMvc.perform(get("/api/v1/transactions/summary")
                        .param("from", "2025-01-01").param("to", "2025-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(0))
                .andExpect(jsonPath("$.approvedTotalAmount").value(0))
                .andExpect(jsonPath("$.rejectedCount").value(0))
                .andExpect(jsonPath("$.rejectedTotalAmount").value(0))
                .andExpect(jsonPath("$.maxApprovedAmount").value(nullValue()))
                .andExpect(jsonPath("$.minApprovedAmount").value(nullValue()));
    }

    @Test
    @DisplayName("Transações de outro usuário não entram no resumo")
    void isolamentoPorUsuario() throws Exception {
        repository.save(approved(USER_A, "10.00", MID));
        repository.save(approved(USER_B, "999.00", MID));
        repository.save(rejected(USER_B, "888.00", MID));
        mockMvc.perform(get("/api/v1/transactions/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(1))
                .andExpect(jsonPath("$.approvedTotalAmount").value(10.00))
                .andExpect(jsonPath("$.rejectedCount").value(0))
                .andExpect(jsonPath("$.maxApprovedAmount").value(10.00));
    }

    @Test
    @DisplayName("approvedCount + rejectedCount deve igualar totalElements da listagem com os mesmos filtros")
    void consistenteComListagem() throws Exception {
        seed();
        repository.save(approved(USER_A, "70.00", Instant.parse("2026-10-01T12:00:00Z")));
        var summary = mockMvc.perform(get("/api/v1/transactions/summary")
                        .param("from", "2026-11-01").param("to", "2026-11-30").param("type", "DEPOSIT"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var counts = com.jayway.jsonpath.JsonPath.parse(summary);
        int total = counts.read("$.approvedCount", Integer.class) + counts.read("$.rejectedCount", Integer.class);

        mockMvc.perform(get("/api/v1/transactions")
                        .param("from", "2026-11-01").param("to", "2026-11-30").param("type", "DEPOSIT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(total));
        org.assertj.core.api.Assertions.assertThat(total).isEqualTo(5);
    }

    @Test
    @DisplayName("Datas from e to são inclusivas")
    void datasInclusivas() throws Exception {
        repository.save(approved(USER_A, "10.00", DAY_1));
        repository.save(approved(USER_A, "20.00", DAY_30));
        repository.save(approved(USER_A, "40.00", Instant.parse("2026-12-01T12:00:00Z")));
        mockMvc.perform(get("/api/v1/transactions/summary")
                        .param("from", "2026-11-01").param("to", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(2))
                .andExpect(jsonPath("$.approvedTotalAmount").value(30.00));
    }

    private Transaction approved(UUID user, String amount, Instant at) {
        var data = new NewTransaction(user, TransactionType.DEPOSIT, new BigDecimal(amount), "Depósito", null, null);
        return Transaction.approved(data, at, List.of(), NOW);
    }

    private Transaction rejected(UUID user, String amount, Instant at) {
        var data = new NewTransaction(user, TransactionType.DEPOSIT, new BigDecimal(amount), "Depósito", null, null);
        return Transaction.rejected(data, RejectionReason.INSUFFICIENT_BALANCE, at, List.of(), NOW);
    }
}
