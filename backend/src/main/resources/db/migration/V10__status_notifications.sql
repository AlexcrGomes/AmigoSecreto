-- Notificações de mudança de status (data-model.md da 007).

-- E-mails de status, ligados por padrão; os de segurança da conta ignoram esta preferência
ALTER TABLE app_user ADD COLUMN status_email_enabled boolean NOT NULL DEFAULT true;

-- Aparelhos que recebem notificações. Um endereço pertence a uma conta por vez.
CREATE TABLE push_device (
    id            uuid          PRIMARY KEY,
    user_id       uuid          NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    endpoint      varchar(2048) NOT NULL,
    endpoint_hash varchar(64)   NOT NULL,
    p256dh        varchar(100)  NOT NULL,
    auth          varchar(32)   NOT NULL,
    created_at    timestamptz   NOT NULL,
    CONSTRAINT uq_push_device_endpoint_hash UNIQUE (endpoint_hash),
    CONSTRAINT ck_push_device_endpoint_hash CHECK (char_length(endpoint_hash) = 64)
);

CREATE INDEX ix_push_device_user ON push_device (user_id, created_at);

-- Fila de avisos: uma linha por pessoa por mudança. Sem nomes, textos nem pares do sorteio.
CREATE TABLE status_notice (
    id              uuid        PRIMARY KEY,
    group_id        uuid        NOT NULL REFERENCES secret_group (id) ON DELETE CASCADE,
    user_id         uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    type            varchar(12) NOT NULL,
    status          varchar(8)  NOT NULL,
    attempts        smallint    NOT NULL DEFAULT 0,
    created_at      timestamptz NOT NULL,
    next_attempt_at timestamptz NOT NULL,
    claimed_at      timestamptz,
    CONSTRAINT ck_status_notice_type CHECK (type IN ('DRAWN', 'DRAW_UNDONE', 'FINISHED')),
    CONSTRAINT ck_status_notice_status CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'SKIPPED', 'FAILED')),
    CONSTRAINT ck_status_notice_attempts CHECK (attempts BETWEEN 0 AND 3),
    CONSTRAINT ck_status_notice_claimed CHECK ((status = 'SENDING') = (claimed_at IS NOT NULL))
);

CREATE INDEX ix_status_notice_pending ON status_notice (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX ix_status_notice_created_at ON status_notice (created_at);
