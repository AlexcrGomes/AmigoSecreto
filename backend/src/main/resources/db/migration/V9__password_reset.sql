-- Pedidos de redefinição de senha (data-model.md da 006). O token em claro nunca é gravado: só o SHA-256.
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

-- No máximo um pedido pendente por conta, mesmo sob concorrência
CREATE UNIQUE INDEX uq_password_reset_one_pending ON password_reset_request (user_id) WHERE status = 'PENDING';

-- Limpeza diária dos pedidos antigos
CREATE INDEX ix_password_reset_expires_at ON password_reset_request (expires_at);
