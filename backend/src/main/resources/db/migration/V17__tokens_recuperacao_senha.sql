-- =============================================
-- V17__tokens_recuperacao_senha.sql
-- Hotfix: fluxo de recuperação de senha (esqueci minha senha / redefinir senha)
-- com token SHA-256 de uso único, expiração e revogação de links anteriores.
-- =============================================

CREATE TABLE tokens_recuperacao_senha (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id   UUID        NOT NULL REFERENCES usuarios (id),
    token_hash   VARCHAR(64) NOT NULL,
    expira_em    TIMESTAMPTZ NOT NULL,
    utilizado_em TIMESTAMPTZ,
    revogado_em  TIMESTAMPTZ,
    criado_em    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_tokens_recuperacao_senha_hash UNIQUE (token_hash),
    CONSTRAINT ck_tokens_recuperacao_senha_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_tokens_recuperacao_senha_validade CHECK (expira_em > criado_em),
    CONSTRAINT ck_tokens_recuperacao_senha_um_desfecho CHECK (utilizado_em IS NULL OR revogado_em IS NULL)
);

CREATE INDEX idx_tokens_recuperacao_senha_usuario ON tokens_recuperacao_senha (usuario_id, criado_em DESC);
