-- =============================================
-- V13__versao_concorrencia_e_evento_reatribuido.sql
-- HU19: Controle de concorrência otimista (@Version) na tabela chamados
-- e evento CHAMADO_REATRIBUIDO para auditoria de troca de responsável.
-- =============================================

ALTER TABLE chamados
    ADD COLUMN versao BIGINT NOT NULL DEFAULT 0;

ALTER TABLE eventos_historico DROP CONSTRAINT ck_eventos_historico_tipo;

ALTER TABLE eventos_historico ADD CONSTRAINT ck_eventos_historico_tipo CHECK (tipo IN (
    'CHAMADO_ABERTO', 'REGISTRO_DE_CONTATO_RECEBIDO', 'TRIAGEM_INICIADA', 'PRIORIDADE_DEFINIDA',
    'CHAMADO_TRIADO', 'CHAMADO_ATRIBUIDO', 'CHAMADO_REATRIBUIDO', 'CHAMADO_AGUARDANDO', 'RETORNO_RECEBIDO',
    'CHAMADO_ESCALADO', 'CHAMADO_RESOLVIDO', 'CHAMADO_REABERTO', 'ATENDIMENTO_RETOMADO',
    'CHAMADO_FECHADO', 'CHAMADO_CANCELADO', 'RELATO_VINCULADO', 'RELATO_DESVINCULADO',
    'CHAMADO_MESCLADO', 'NOTIFICACAO_ENVIADA', 'ANEXO_VISUALIZADO', 'ANOTACAO_ADICIONADA'
));
