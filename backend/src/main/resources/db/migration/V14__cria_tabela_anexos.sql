-- =============================================
-- V14__cria_tabela_anexos.sql
-- HU21 (T21.1): Tabela de anexos de chamados com rastreabilidade,
-- integridade (SHA-256) e restrições de tamanho/tipo (RN01 e RN06).
-- =============================================

CREATE TABLE anexos (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    chamado_id    UUID         NOT NULL REFERENCES chamados (id),
    nome_original VARCHAR(255) NOT NULL,
    chave_storage VARCHAR(512) NOT NULL,
    mime_type     VARCHAR(120) NOT NULL,
    tamanho_bytes BIGINT       NOT NULL,
    hash_sha256   VARCHAR(64)  NOT NULL,
    enviado_por   UUID         NOT NULL REFERENCES usuarios (id),
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_anexos_chave_storage UNIQUE (chave_storage),
    CONSTRAINT ck_anexos_tamanho_bytes CHECK (tamanho_bytes > 0 AND tamanho_bytes <= 5242880),
    CONSTRAINT ck_anexos_mime_type CHECK (mime_type IN (
        'image/jpeg',
        'image/png',
        'image/webp',
        'application/pdf',
        'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
        'application/vnd.ms-excel'
    )),
    CONSTRAINT ck_anexos_hash_sha256 CHECK (hash_sha256 ~ '^[0-9a-f]{64}$')
);

CREATE INDEX idx_anexos_chamado_criado_em ON anexos (chamado_id, criado_em ASC);
