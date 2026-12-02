-- =============================================
-- V15__portal_solicitante_chat_e_notificacao_mensagem.sql
-- HU18 (T18.1 / T18.2): Canal PORTAL para chamados e mensagens Web,
-- separação entre nota interna da TI e mensagem pública na thread,
-- e modelo NOVA_MENSAGEM para e-mail com deep link.
-- =============================================

ALTER TABLE chamados DROP CONSTRAINT ck_chamados_canal_origem;
ALTER TABLE chamados ADD CONSTRAINT ck_chamados_canal_origem CHECK (
    canal_origem IN ('LIGACAO', 'PRESENCIAL', 'WHATSAPP', 'EMAIL', 'PORTAL')
);

ALTER TABLE registros_contato DROP CONSTRAINT ck_registros_contato_canal;
ALTER TABLE registros_contato ADD CONSTRAINT ck_registros_contato_canal CHECK (
    canal IN ('LIGACAO', 'PRESENCIAL', 'WHATSAPP', 'EMAIL', 'PORTAL')
);

ALTER TABLE registros_contato
    ADD COLUMN interna BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_registros_contato_chamado_publico
    ON registros_contato (chamado_id, interna, ocorrido_em ASC);

ALTER TABLE notificacoes_email DROP CONSTRAINT ck_notificacoes_email_modelo;
ALTER TABLE notificacoes_email ADD CONSTRAINT ck_notificacoes_email_modelo CHECK (
    modelo IN ('ABERTURA', 'MUDANCA_STATUS', 'NOVA_MENSAGEM')
);
