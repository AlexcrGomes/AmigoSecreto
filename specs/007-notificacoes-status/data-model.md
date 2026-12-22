# Data Model: Notificações de mudança de status do grupo

Migração **V10** (`V10__status_notifications.sql`). Datas em UTC (`timestamptz`).

## `app_user` (alterada)

| Coluna | Tipo | Regra |
|--------|------|-------|
| `status_email_enabled` | `boolean` | `NOT NULL DEFAULT true`; sem efeito para dependentes |

## `push_device` (nova)

| Coluna | Tipo | Regra |
|--------|------|-------|
| `id` | `uuid` | PK |
| `user_id` | `uuid` | `NOT NULL`, FK `app_user`, `ON DELETE CASCADE`; sempre uma conta |
| `endpoint` | `varchar(2048)` | `NOT NULL`; validado (R82) |
| `endpoint_hash` | `varchar(64)` | `NOT NULL UNIQUE`; SHA-256, para busca e unicidade |
| `p256dh` | `varchar(100)` | `NOT NULL`; chave pública do navegador |
| `auth` | `varchar(32)` | `NOT NULL`; segredo de 16 bytes |
| `created_at` | `timestamptz` | `NOT NULL`; atualizado ao reativar |

Índice em `(user_id, created_at)`. Um endereço pertence a uma conta por vez; máximo de 10 por conta.
O `toString` da entidade mostra só o `id`.

## `status_notice` (nova)

| Coluna | Tipo | Regra |
|--------|------|-------|
| `id` | `uuid` | PK; também é a `tag` da notificação no aparelho |
| `group_id` | `uuid` | `NOT NULL`, FK, `ON DELETE CASCADE` |
| `user_id` | `uuid` | `NOT NULL`, FK, `ON DELETE CASCADE` |
| `type` | `varchar(12)` | `DRAWN`, `DRAW_UNDONE`, `FINISHED` |
| `status` | `varchar(8)` | `PENDING`, `SENDING`, `SENT`, `SKIPPED`, `FAILED` |
| `attempts` | `smallint` | `NOT NULL DEFAULT 0`, de 0 a 3 |
| `created_at` | `timestamptz` | momento da mudança |
| `next_attempt_at` | `timestamptz` | `NOT NULL` |
| `claimed_at` | `timestamptz` | preenchido em `SENDING` |

- Índice parcial em `next_attempt_at` onde `status = 'PENDING'`; índice em `created_at` para a limpeza.
- Uma linha por pessoa por mudança: cada mudança dispara um único evento, sob o lock do grupo.
- **Não guarda** pares, nomes, textos nem o canal usado.

```text
PENDING ──reserva──► SENDING ──aceito──────────────► SENT
   ▲                    ├──nenhum canal ligado──────► SKIPPED
   └──falha temporária──┤
        (até 3 vezes)   └──falha definitiva, 24 h,
                           ou 10 min sem resposta ──► FAILED
```

## Regras entre entidades

- Destinatários lidos de `group_member` antes do commit, com `guardian_id` nulo (R76).
- Quem sai do grupo depois da mudança ainda recebe o aviso daquela mudança, e nenhum posterior.
- Troca de senha: apaga todos os `push_device` da conta na mesma transação.
