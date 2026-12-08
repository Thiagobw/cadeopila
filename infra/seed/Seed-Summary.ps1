<#
.SYNOPSIS
    Base de teste para GET /api/v1/transactions/summary: 2 usuarios (Alpha com 10 transacoes, Beta com 1)
    com valores escolhidos para provar bordas de periodo, fuso, filtro APPROVED e isolamento por usuario.

.DESCRIPTION
    Idempotente: apaga so as transacoes dos dois usuarios Summary (cotacoes saem por CASCADE) e reinsere.
    Nao toca nos dados do Seed-Demo. Pre-requisitos: containers no ar e .env na raiz.
    Detalhes e respostas esperadas: transaction-service/docs/BASE-TESTE-SUMMARY.md
#>

[CmdletBinding()]
param(
    [string]$Ms1BaseUrl = 'http://localhost:8081',
    [string]$Ms2BaseUrl = 'http://localhost:8082',
    [string]$PostgresContainer = 'cadeopila-postgres',
    [string]$TransactionsDb = 'transactions_db'
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

$Password = 'Senha@Teste123'
$ScriptDir = Split-Path -Parent $PSCommandPath
$RepoRoot = Split-Path -Parent (Split-Path -Parent $ScriptDir)
$EnvFile = Join-Path $RepoRoot '.env'

function Read-DotEnv {
    param([string]$Path)
    if (-not (Test-Path $Path)) { throw "Arquivo .env nao encontrado em $Path" }
    $map = @{}
    foreach ($line in Get-Content -Path $Path) {
        $trimmed = $line.Trim()
        if ($trimmed -eq '' -or $trimmed.StartsWith('#')) { continue }
        $idx = $trimmed.IndexOf('=')
        if ($idx -lt 1) { continue }
        $map[$trimmed.Substring(0, $idx).Trim()] = $trimmed.Substring($idx + 1).Trim()
    }
    return $map
}

$dotenv = Read-DotEnv -Path $EnvFile
$AccountBase = $dotenv['ACCOUNT_API_BASE_URL']
$DbUser = $dotenv['TRANSACTIONS_DB_USER']
$DbPass = $dotenv['TRANSACTIONS_DB_PASSWORD']
if ([string]::IsNullOrWhiteSpace($DbUser)) { throw 'TRANSACTIONS_DB_USER ausente no .env' }
if ([string]::IsNullOrWhiteSpace($DbPass)) { throw 'TRANSACTIONS_DB_PASSWORD ausente no .env' }
if (-not [string]::IsNullOrWhiteSpace($AccountBase)) { $AccountBase = $AccountBase.TrimEnd('/') }

$Alpha = [ordered]@{ Name = 'Summary Alpha'; Email = 'summary.alpha@email.com'; Cpf = '99988877766'; Id = $null }
$Beta  = [ordered]@{ Name = 'Summary Beta';  Email = 'summary.beta@email.com';  Cpf = '88877766655'; Id = $null }
$Users = @($Alpha, $Beta)

function Get-BasicAuthHeader {
    param([string]$Email, [string]$Pass)
    $bytes = [System.Text.Encoding]::UTF8.GetBytes("${Email}:${Pass}")
    return @{ Authorization = 'Basic ' + [Convert]::ToBase64String($bytes) }
}

function Test-ServiceUp {
    param([string]$Name, [string]$Url)
    try {
        $health = Invoke-RestMethod -Method Get -Uri "$Url/actuator/health" -TimeoutSec 10
        if ($health.status -ne 'UP') { throw "status=$($health.status)" }
        Write-Host "  [ok] $Name UP ($Url)" -ForegroundColor Green
    } catch {
        throw "$Name nao esta UP em $Url. Detalhe: $($_.Exception.Message)"
    }
}

Write-Host "`n[1/5] Conferindo saude dos servicos..." -ForegroundColor Cyan
Test-ServiceUp -Name 'MS1 user-service' -Url $Ms1BaseUrl
Test-ServiceUp -Name 'MS2 transaction-service' -Url $Ms2BaseUrl

Write-Host "`n[2/5] Cadastrando usuarios no MS1..." -ForegroundColor Cyan
foreach ($u in $Users) {
    $body = @{ name = $u.Name; email = $u.Email; cpf = $u.Cpf; password = $Password } | ConvertTo-Json
    try {
        $created = Invoke-RestMethod -Method Post -Uri "$Ms1BaseUrl/api/v1/users" -ContentType 'application/json' -Body $body
        $u.Id = $created.id
        Write-Host "  [novo] $($u.Email) -> $($u.Id)" -ForegroundColor Green
    } catch {
        $status = $null
        if ($_.Exception.Response) { $status = [int]$_.Exception.Response.StatusCode }
        if ($status -eq 409) {
            Write-Host "  [existe] $($u.Email) ja cadastrado (409); recupero o id ao listar" -ForegroundColor Yellow
        } else {
            throw "Falha ao cadastrar $($u.Email) (HTTP $status): $($_.Exception.Message)"
        }
    }
}

# Resolve ids faltantes listando autenticado (tenta como Alpha, depois como Beta).
foreach ($u in $Users) {
    if ($null -ne $u.Id) { continue }
    $page = $null
    foreach ($auth in $Users) {
        try {
            $page = Invoke-RestMethod -Method Get -Uri "$Ms1BaseUrl/api/v1/users?page=0&size=100" -Headers (Get-BasicAuthHeader -Email $auth.Email -Pass $Password)
            break
        } catch { $page = $null }
    }
    if ($null -eq $page) { throw 'Nao consegui listar usuarios no MS1 com as credenciais Summary.' }
    $match = $page.content | Where-Object { $_.email -eq $u.Email } | Select-Object -First 1
    if ($null -eq $match) { throw "Nao encontrei $($u.Email) na listagem." }
    $u.Id = $match.id
    Write-Host "  [id] $($u.Email) -> $($u.Id)" -ForegroundColor Green
}

Write-Host "`n[3/5] Garantindo contas na MockAPI (falha vira WARNING)..." -ForegroundColor Cyan
foreach ($u in $Users) {
    try {
        if ([string]::IsNullOrWhiteSpace($AccountBase)) { throw 'ACCOUNT_API_BASE_URL ausente no .env' }
        $existing = $null
        try { $existing = Invoke-RestMethod -Method Get -Uri "$AccountBase/accounts?userId=$($u.Id)" -TimeoutSec 15 } catch { $existing = $null }
        $hasAccount = $false
        if ($existing) { $hasAccount = @($existing | Where-Object { $_.userId -eq $u.Id }).Count -gt 0 }
        if ($hasAccount) {
            Write-Host "  [existe] conta de $($u.Email)" -ForegroundColor Yellow
            continue
        }
        $acc = @{ userId = $u.Id; balance = 3000; dailyLimit = 5000; transactionLimit = 5000 } | ConvertTo-Json
        Invoke-RestMethod -Method Post -Uri "$AccountBase/accounts" -ContentType 'application/json' -Body $acc -TimeoutSec 15 | Out-Null
        Write-Host "  [novo] conta de $($u.Email) criada" -ForegroundColor Green
    } catch {
        Write-Warning "Conta MockAPI de $($u.Email) nao criada (o summary nao depende dela): $($_.Exception.Message)"
    }
}

Write-Host "`n[4/5] Montando o dataset..." -ForegroundColor Cyan
# Campos: Who(A|B), When, Type, Status, Amount, Cat, L1, Reason, Desc, Fixed, Rec, Dest(B|null)
$rows = @(
    @{W='A'; At='2026-03-01 00:05:00-03'; T='PURCHASE';   S='APPROVED'; A='100.00';  C='SHOPPING'; L1='ESTILO_DE_VIDA';   R=$null; D='Borda inicial do periodo (01/03 00:05)'; F=$false; Rec=$false; Dest=$null}
    @{W='A'; At='2026-03-05 12:00:00-03'; T='WITHDRAWAL'; S='REJECTED'; A='10.00';   C='OTHER';    L1='SAUDE_FINANCEIRA'; R='INSUFFICIENT_BALANCE';       D='Rejeitada barata - nao pode virar o minimo aprovado'; F=$false; Rec=$false; Dest=$null}
    @{W='A'; At='2026-03-10 12:00:00-03'; T='PURCHASE';   S='APPROVED'; A='200.00';  C='FOOD';     L1='ESSENCIAL';        R=$null; D='Compra mercado'; F=$false; Rec=$false; Dest=$null}
    @{W='A'; At='2026-03-15 12:00:00-03'; T='WITHDRAWAL'; S='APPROVED'; A='50.00';   C='OTHER';    L1='SAUDE_FINANCEIRA'; R=$null; D='Saque caixa'; F=$false; Rec=$false; Dest=$null}
    @{W='A'; At='2026-03-18 12:00:00-03'; T='PURCHASE';   S='REJECTED'; A='1000.00'; C='SHOPPING'; L1='ESTILO_DE_VIDA';   R='TRANSACTION_LIMIT_EXCEEDED'; D='Rejeitada cara - nao pode virar o maximo aprovado'; F=$false; Rec=$false; Dest=$null}
    @{W='A'; At='2026-03-20 12:00:00-03'; T='WITHDRAWAL'; S='APPROVED'; A='450.00';  C='OTHER';    L1='SAUDE_FINANCEIRA'; R=$null; D='Saque maior'; F=$false; Rec=$false; Dest=$null}
    @{W='A'; At='2026-03-25 12:00:00-03'; T='DEPOSIT';    S='APPROVED'; A='900.00';  C='SALARY';   L1='SAUDE_FINANCEIRA'; R=$null; D='Salario'; F=$true;  Rec=$true;  Dest=$null}
    @{W='A'; At='2026-03-28 12:00:00-03'; T='TRANSFER';   S='APPROVED'; A='150.00';  C='OTHER';    L1='SAUDE_FINANCEIRA'; R=$null; D='Transferencia para Beta'; F=$false; Rec=$false; Dest='B'}
    @{W='A'; At='2026-03-31 23:55:00-03'; T='PURCHASE';   S='APPROVED'; A='300.00';  C='LEISURE';  L1='ESTILO_DE_VIDA';   R=$null; D='Borda final do periodo (31/03 23:55)'; F=$false; Rec=$false; Dest=$null}
    @{W='A'; At='2026-04-02 12:00:00-03'; T='PURCHASE';   S='REJECTED'; A='777.00';  C='BILLS';    L1='ESSENCIAL';        R='DAILY_LIMIT_EXCEEDED'; D='Abril so tem rejeitada - max/min devem vir null'; F=$false; Rec=$false; Dest=$null}
    @{W='B'; At='2026-03-10 12:00:00-03'; T='PURCHASE';   S='APPROVED'; A='7.00';    C='FOOD';     L1='ESSENCIAL';        R=$null; D='Unica transacao do Beta - prova isolamento'; F=$false; Rec=$false; Dest=$null}
)

function SqlStr {
    param($Value)
    if ($null -eq $Value) { return 'NULL' }
    return "'" + ($Value -replace "'", "''") + "'"
}

$inv = [System.Globalization.CultureInfo]::InvariantCulture
$sql = [System.Text.StringBuilder]::new()
[void]$sql.AppendLine("SET client_encoding = 'UTF8';")
[void]$sql.AppendLine('BEGIN;')
[void]$sql.AppendLine("DELETE FROM transactions WHERE user_id IN ('$($Alpha.Id)', '$($Beta.Id)');")

foreach ($r in $rows) {
    $txId = [guid]::NewGuid().ToString()
    $uid = if ($r.W -eq 'A') { $Alpha.Id } else { $Beta.Id }
    $dest = if ($r.Dest -eq 'B') { SqlStr $Beta.Id } else { 'NULL' }
    $reason = SqlStr $r.R
    $fixed = if ($r.F) { 'TRUE' } else { 'FALSE' }
    $rec = if ($r.Rec) { 'TRUE' } else { 'FALSE' }
    $occ = [datetime]::ParseExact($r.At.Substring(0, 19), 'yyyy-MM-dd HH:mm:ss', $inv)
    $quoted = $occ.AddDays(-1).ToString('yyyy-MM-dd HH:mm:ss', $inv) + '-03'
    $a = [decimal]::Parse($r.A, $inv)
    $usd = [math]::Round($a / [decimal]5.4, 2).ToString($inv)
    $eur = [math]::Round($a / [decimal]5.9, 2).ToString($inv)
    [void]$sql.AppendLine("INSERT INTO transactions (id, user_id, destination_user_id, type, amount, description, category, status, rejection_reason, occurred_at, created_at, updated_at, deleted_at, version, category_level_1, category_level_2, is_fixed, is_recurring) VALUES ('$txId', '$uid', $dest, '$($r.T)', $($r.A), $(SqlStr $r.D), '$($r.C)', '$($r.S)', $reason, '$($r.At)', '$($r.At)', '$($r.At)', NULL, 0, '$($r.L1)', NULL, $fixed, $rec);")
    [void]$sql.AppendLine("INSERT INTO transaction_exchange_quotes (transaction_id, currency, rate, converted_amount, quoted_at, source) VALUES ('$txId', 'USD', 5.400000, $usd, '$quoted', 'BrasilAPI');")
    [void]$sql.AppendLine("INSERT INTO transaction_exchange_quotes (transaction_id, currency, rate, converted_amount, quoted_at, source) VALUES ('$txId', 'EUR', 5.900000, $eur, '$quoted', 'BrasilAPI');")
}
[void]$sql.AppendLine('COMMIT;')

Write-Host "`n[5/5] Inserindo no $TransactionsDb (container $PostgresContainer)..." -ForegroundColor Cyan
$tmpFile = Join-Path ([System.IO.Path]::GetTempPath()) 'cadeopila-seed-summary.sql'
[System.IO.File]::WriteAllText($tmpFile, $sql.ToString(), (New-Object System.Text.UTF8Encoding($false)))

docker cp $tmpFile "${PostgresContainer}:/tmp/cadeopila-seed-summary.sql" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "docker cp falhou. O container $PostgresContainer esta no ar?" }
docker exec -e PGPASSWORD=$DbPass $PostgresContainer psql -h 127.0.0.1 -U $DbUser -d $TransactionsDb -v ON_ERROR_STOP=1 -q -f /tmp/cadeopila-seed-summary.sql
if ($LASTEXITCODE -ne 0) { throw 'psql retornou erro ao aplicar o seed.' }
docker exec $PostgresContainer rm -f /tmp/cadeopila-seed-summary.sql | Out-Null
Remove-Item $tmpFile -ErrorAction SilentlyContinue

Write-Host "`n============ BASE DE TESTE SUMMARY CONCLUIDA ============" -ForegroundColor Green
Write-Host "Summary Alpha: $($Alpha.Id)  ($($Alpha.Email))  - 10 transacoes"
Write-Host "Summary Beta : $($Beta.Id)  ($($Beta.Email))  - 1 transacao"
Write-Host "Senha (ambos): $Password"
Write-Host "Swagger MS2  : $Ms2BaseUrl/swagger-ui.html  (Authorize -> basicAuth: email + senha)" -ForegroundColor Cyan
Write-Host "Guia/respostas esperadas: transaction-service/docs/BASE-TESTE-SUMMARY.md" -ForegroundColor Cyan
Write-Host "=========================================================" -ForegroundColor Green
