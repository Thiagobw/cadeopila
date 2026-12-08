package br.com.cadeopila.transactionservice.adapters.in.web;

import br.com.cadeopila.transactionservice.adapters.in.web.mapper.TransactionWebMapper;
import br.com.cadeopila.transactionservice.adapters.in.web.security.SecurityConfig;
import br.com.cadeopila.transactionservice.core.domain.TransactionFilter;
import br.com.cadeopila.transactionservice.core.domain.TransactionStatus;
import br.com.cadeopila.transactionservice.core.domain.TransactionSummary;
import br.com.cadeopila.transactionservice.core.domain.TransactionType;
import br.com.cadeopila.transactionservice.core.ports.in.GetTransactionSummaryUseCase;
import br.com.cadeopila.transactionservice.core.ports.out.UserAuthenticationPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransactionSummaryController.class)
@Import({TransactionWebMapper.class, SecurityConfig.class})
@AutoConfigureMockMvc(addFilters = false)
class TransactionSummaryControllerTest {

    private static final UUID USER = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GetTransactionSummaryUseCase getTransactionSummary;
    @MockitoBean
    private UserAuthenticationPort userAuthenticationPort;

    @BeforeEach
    void authenticate() {
        var authentication = new UsernamePasswordAuthenticationToken(
                USER, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET /summary deve retornar 200 com o resumo completo e sem campos de paginação")
    void deveRetornarResumoCompleto() throws Exception {
        when(getTransactionSummary.summarize(any())).thenReturn(new TransactionSummary(
                3, new BigDecimal("350.00"), 2, new BigDecimal("900.00"),
                new BigDecimal("200.00"), new BigDecimal("50.00")));

        mockMvc.perform(get("/api/v1/transactions/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(3))
                .andExpect(jsonPath("$.approvedTotalAmount").value(350.00))
                .andExpect(jsonPath("$.rejectedCount").value(2))
                .andExpect(jsonPath("$.rejectedTotalAmount").value(900.00))
                .andExpect(jsonPath("$.maxApprovedAmount").value(200.00))
                .andExpect(jsonPath("$.minApprovedAmount").value(50.00))
                .andExpect(jsonPath("$.content").doesNotExist())
                .andExpect(jsonPath("$.totalElements").doesNotExist())
                .andExpect(jsonPath("$.page").doesNotExist())
                .andExpect(jsonPath("$.size").doesNotExist());
    }

    @Test
    @DisplayName("GET /summary sem aprovadas deve retornar max/min nulos")
    void deveRetornarMaxMinNulosSemAprovadas() throws Exception {
        when(getTransactionSummary.summarize(any())).thenReturn(new TransactionSummary(
                0, BigDecimal.ZERO, 1, new BigDecimal("10.00"), null, null));

        mockMvc.perform(get("/api/v1/transactions/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(0))
                .andExpect(jsonPath("$.approvedTotalAmount").value(0))
                .andExpect(jsonPath("$.maxApprovedAmount").value(nullValue()))
                .andExpect(jsonPath("$.minApprovedAmount").value(nullValue()));
    }

    @Test
    @DisplayName("GET /summary deve repassar userId e filtros ao caso de uso")
    void deveRepassarFiltros() throws Exception {
        when(getTransactionSummary.summarize(any())).thenReturn(new TransactionSummary(
                0, BigDecimal.ZERO, 0, BigDecimal.ZERO, null, null));

        mockMvc.perform(get("/api/v1/transactions/summary")
                        .param("type", "PURCHASE").param("status", "APPROVED")
                        .param("from", "2026-01-01").param("to", "2026-01-31"))
                .andExpect(status().isOk());

        var captor = ArgumentCaptor.forClass(TransactionFilter.class);
        verify(getTransactionSummary).summarize(captor.capture());
        var filter = captor.getValue();
        assertThat(filter.userId()).isEqualTo(USER);
        assertThat(filter.type()).isEqualTo(TransactionType.PURCHASE);
        assertThat(filter.status()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(filter.from()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(filter.to()).isEqualTo(LocalDate.of(2026, 1, 31));
    }

    @Test
    @DisplayName("GET /summary com from depois de to deve retornar 400")
    void periodoInvertidoDeveRetornar400() throws Exception {
        mockMvc.perform(get("/api/v1/transactions/summary")
                        .param("from", "2026-02-01").param("to", "2026-01-01"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(getTransactionSummary);
    }

    @Test
    @DisplayName("GET /summary com type inválido deve retornar 400")
    void typeInvalidoDeveRetornar400() throws Exception {
        mockMvc.perform(get("/api/v1/transactions/summary").param("type", "FOO"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /summary com data mal formatada deve retornar 400")
    void dataMalFormatadaDeveRetornar400() throws Exception {
        mockMvc.perform(get("/api/v1/transactions/summary").param("from", "01/02/2026"))
                .andExpect(status().isBadRequest());
    }
}
