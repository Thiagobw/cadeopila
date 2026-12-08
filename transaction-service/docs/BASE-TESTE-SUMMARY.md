# Base de teste: `GET /api/v1/transactions/summary`

Base mock pequena e determinística para conferir o endpoint de resumo ao vivo no Swagger.

## 1. Como rodar

Pré-requisito: containers no ar (postgres, user-service :8081, transaction-service :8082) e `.env` preenchido na raiz.

```powershell
powershell -ExecutionPolicy Bypass -File ./infra/seed/Seed-Summary.ps1
```

Idempotente: apaga só as transações dos dois usuários Summary e reinsere. Não toca nos dados do Seed-Demo.

## 2. Autenticação no Swagger

Abra `http://localhost:8082/swagger-ui.html`, clique em **Authorize**, esquema `basicAuth`:

- usuário = e-mail (`summary.alpha@email.com` ou `summary.beta@email.com`)
- senha = `Senha@Teste123`

| Nome | E-mail | CPF |
|---|---|---|
| Summary Alpha | `summary.alpha@email.com` | `99988877766` |
| Summary Beta | `summary.beta@email.com` | `88877766655` |

## 3. Transações da base (conferência manual)

Alpha (10):

| # | occurred_at | type | status | amount | category | motivo de rejeição | descrição |
|---|---|---|---|---|---|---|---|
| 1 | 2026-03-01 00:05 -03 | PURCHASE | APPROVED | 100.00 | SHOPPING | - | Borda inicial do periodo (01/03 00:05) |
| 2 | 2026-03-05 12:00 -03 | WITHDRAWAL | REJECTED | 10.00 | OTHER | INSUFFICIENT_BALANCE | Rejeitada barata - nao pode virar o minimo aprovado |
| 3 | 2026-03-10 12:00 -03 | PURCHASE | APPROVED | 200.00 | FOOD | - | Compra mercado |
| 4 | 2026-03-15 12:00 -03 | WITHDRAWAL | APPROVED | 50.00 | OTHER | - | Saque caixa |
| 5 | 2026-03-18 12:00 -03 | PURCHASE | REJECTED | 1000.00 | SHOPPING | TRANSACTION_LIMIT_EXCEEDED | Rejeitada cara - nao pode virar o maximo aprovado |
| 6 | 2026-03-20 12:00 -03 | WITHDRAWAL | APPROVED | 450.00 | OTHER | - | Saque maior |
| 7 | 2026-03-25 12:00 -03 | DEPOSIT | APPROVED | 900.00 | SALARY | - | Salario |
| 8 | 2026-03-28 12:00 -03 | TRANSFER | APPROVED | 150.00 | OTHER | - | Transferencia para Beta |
| 9 | 2026-03-31 23:55 -03 | PURCHASE | APPROVED | 300.00 | LEISURE | - | Borda final do periodo (31/03 23:55) |
| 10 | 2026-04-02 12:00 -03 | PURCHASE | REJECTED | 777.00 | BILLS | DAILY_LIMIT_EXCEEDED | Abril so tem rejeitada - max/min devem vir null |

Beta (1):

| # | occurred_at | type | status | amount | category | descrição |
|---|---|---|---|---|---|---|
| 11 | 2026-03-10 12:00 -03 | PURCHASE | APPROVED | 7.00 | FOOD | Unica transacao do Beta - prova isolamento |

## 4. Respostas esperadas

Todas como **Alpha**, `GET /api/v1/transactions/summary`, salvo o caso 14.

| # | query string | approvedCount | approvedTotalAmount | rejectedCount | rejectedTotalAmount | maxApprovedAmount | minApprovedAmount |
|---|---|---|---|---|---|---|---|
| 1 | `?from=2026-03-01&to=2026-03-31` | 7 | 2150.00 | 2 | 1010.00 | 900.00 | 50.00 |
| 2 | `?from=2026-03-01&to=2026-03-31&type=PURCHASE` | 3 | 600.00 | 1 | 1000.00 | 300.00 | 100.00 |
| 3 | `?from=2026-03-01&to=2026-03-31&type=WITHDRAWAL` | 2 | 500.00 | 1 | 10.00 | 450.00 | 50.00 |
| 4 | `?from=2026-03-01&to=2026-03-31&type=DEPOSIT` | 1 | 900.00 | 0 | 0.00 | 900.00 | 900.00 |
| 5 | `?from=2026-03-01&to=2026-03-31&type=TRANSFER` | 1 | 150.00 | 0 | 0.00 | 150.00 | 150.00 |
| 6 | `?from=2026-03-01&to=2026-03-31&status=APPROVED` | 7 | 2150.00 | 0 | 0.00 | 900.00 | 50.00 |
| 7 | `?from=2026-03-01&to=2026-03-31&status=REJECTED` | 0 | 0.00 | 2 | 1010.00 | `null` | `null` |
| 8 | `?from=2026-04-01&to=2026-04-30` | 0 | 0.00 | 1 | 777.00 | `null` | `null` |
| 9 | `?from=2026-03-02&to=2026-03-30` | 5 | 1750.00 | 2 | 1010.00 | 900.00 | 50.00 |
| 10 | `?from=2026-03-01&to=2026-03-01` | 1 | 100.00 | 0 | 0.00 | 100.00 | 100.00 |
| 11 | `?from=2026-03-31&to=2026-03-31` | 1 | 300.00 | 0 | 0.00 | 300.00 | 300.00 |
| 12 | (sem nenhum parâmetro) | 7 | 2150.00 | 3 | 1787.00 | 900.00 | 50.00 |
| 13 | `?from=2026-05-01&to=2026-05-31` | 0 | 0.00 | 0 | 0.00 | `null` | `null` |
| 14 | `?from=2026-03-01&to=2026-03-31` **como Beta** | 1 | 7.00 | 0 | 0.00 | 7.00 | 7.00 |

Erros esperados:

- `?from=2026-03-31&to=2026-03-01` -> **400** (`from não pode ser depois de to`)
- `?type=FOO` -> **400** com `violations[].field = "type"`
- sem Authorize -> **401**

## 5. O que cada caso prova

- **Caso 3:** a rejeitada de 10,00 é menor que toda aprovada e **não** virou `minApprovedAmount` (50,00).
- **Caso 2:** a rejeitada de 1000,00 é maior que toda aprovada e **não** virou `maxApprovedAmount` (300,00).
  Juntos, 2 e 3 provam que o laço `for` só considera APPROVED para max/min.
- **Casos 10 e 11:** as transações de 00:05 e 23:55 caem no dia local correto, provando o fuso
  (`America/Sao_Paulo`) e a inclusividade das datas.
- **Caso 9:** estreitar a janela exclui as duas bordas (7 -> 5 aprovadas, 2150 -> 1750).
- **Casos 7, 8 e 13:** `max`/`min` vêm `null`, não `0`, quando não há aprovada.
- **Caso 13:** período sem nada devolve 200 com zeros, sem exceção.
- **Caso 14:** isolamento por usuário (Beta vê só a própria transação).
