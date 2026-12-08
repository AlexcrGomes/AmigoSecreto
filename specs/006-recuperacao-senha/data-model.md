# Data Model: Recuperação de senha

Mudança de banco da feature 006: **uma tabela nova** (migração `V9__password_reset.sql`). Nenhuma
coluna existente muda; a senha continua em `app_user.password_hash`. Datas em UTC (`timestamptz`).

## 1. `password_reset_request` (nova)

Autorização temporária para trocar a senha de **uma conta**.

| Coluna | Tipo | Regras |
|--------|------|--------|
| `id` | `uuid` PK | gerado pela aplicação |
| `user_id` | `uuid` NOT NULL | FK → `app_user(id)` `ON DELETE CASCADE`; só contas (nunca dependentes) |
| `token_hash` | `varchar(64)` NOT NULL | SHA-256 do token em hexadecimal minúsculo, sempre com 64 caracteres (`CHECK char_length = 64`); **único** (R61) |
| `status` | `varchar(11)` NOT NULL | `PENDING`, `USED` ou `INVALIDATED` (`CHECK`) |
| `created_at` | `timestamptz` NOT NULL | momento da geração |
| `expires_at` | `timestamptz` NOT NULL | `created_at + 30 min`; `CHECK (expires_at > created_at)` |
| `used_at` | `timestamptz` NULL | preenchido só quando `status = 'USED'` (`CHECK`) |

Índices e restrições:

- `uq_password_reset_token_hash` — `UNIQUE (token_hash)`: a busca na confirmação é por ele.
- `uq_password_reset_one_pending` — **índice único parcial** `(user_id) WHERE status = 'PENDING'`:
  no máximo um pedido pendente por conta (FR-008), mesmo sob concorrência.
- `ck_password_reset_used` — `(status = 'USED') = (used_at IS NOT NULL)`.
- `ix_password_reset_expires_at` — `(expires_at)`, para a limpeza diária (R70).

O token em claro **nunca** é gravado (FR-009).

## 2. Estados do pedido

```text
        gerado (novo pedido da conta)
              │
              ▼
          PENDING ──── troca concluída ───────► USED          (terminal)
              │
              ├──── novo pedido da mesma conta ► INVALIDATED  (terminal)
              │
              └──── expires_at <= agora ───────► (vencido: derivado, não há coluna nem job)
```

- **Vencido** é calculado na leitura (`expires_at <= agora`), não gravado; para qualquer
  consumo, `PENDING` + vencido equivale a link inválido (FR-010).
- `USED` e `INVALIDATED` são definitivos. Só `PENDING` e não vencido pode ser consumido.
- Os registros são apagados 7 dias depois de `expires_at` (R70) ou junto com a conta.

## 3. Regras de integridade

| Regra | Onde é garantida |
|-------|------------------|
| Um pendente por conta | índice único parcial + bloqueio da linha de `app_user` ao gerar (R66) |
| Uso único | leitura com `PESSIMISTIC_WRITE` (depois de bloquear a conta) e troca de `PENDING` para `USED` na mesma transação da troca de senha |
| Só contas recebem pedido | o tratador ignora `kind = DEPENDENT` e e-mail nulo; dependente nem tem e-mail |
| Link some com a conta | `ON DELETE CASCADE` |

## 4. Entidades existentes tocadas

- **`app_user`**: ganha apenas o método de domínio `changePassword(hash)`; nenhuma coluna nova.
- **`SPRING_SESSION`** (V2): linhas da conta apagadas na troca, pelo repositório do Spring Session
  (`PRINCIPAL_NAME` = ID do usuário; R68).
- **Rate limit**: em memória (`RateLimiter`), sem tabela; ganha 3 políticas e a limpeza por prefixo
  (R65, R69).

## 5. Migração (esboço)

```sql
-- V9__password_reset.sql
CREATE TABLE password_reset_request (
    id          uuid        PRIMARY KEY,
    user_id     uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash  varchar(64) NOT NULL,
    status      varchar(11) NOT NULL,
    created_at  timestamptz NOT NULL,
    expires_at  timestamptz NOT NULL,
    used_at     timestamptz,
    CONSTRAINT uq_password_reset_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_password_reset_token_hash CHECK (char_length(token_hash) = 64),
    CONSTRAINT ck_password_reset_status CHECK (status IN ('PENDING', 'USED', 'INVALIDATED')),
    CONSTRAINT ck_password_reset_expiry CHECK (expires_at > created_at),
    CONSTRAINT ck_password_reset_used CHECK ((status = 'USED') = (used_at IS NOT NULL))
);
CREATE UNIQUE INDEX uq_password_reset_one_pending ON password_reset_request (user_id) WHERE status = 'PENDING';
CREATE INDEX ix_password_reset_expires_at ON password_reset_request (expires_at);
```

Compatibilidade: migração só aditiva; o backend anterior continua funcionando com a tabela
presente, e o novo precisa dela (Flyway aplica na subida, `ddl-auto: validate`).
