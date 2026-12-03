-- =============================================
-- V16__perfil_gestor_unidade_e_indices_hu23.sql
-- HU23 (T23.1): adiciona perfil GESTOR_UNIDADE (com unidade obrigatoria)
-- e indices compostos para agregacoes de painel por status, categoria e prioridade.
-- =============================================

ALTER TABLE usuarios DROP CONSTRAINT ck_usuarios_perfil;

ALTER TABLE usuarios
    ADD CONSTRAINT ck_usuarios_perfil
        CHECK (perfil IN ('ANALISTA_SUPORTE', 'LIDERANCA_TI', 'GESTOR_UNIDADE', 'ADMIN', 'SOLICITANTE'));

ALTER TABLE usuarios
    ADD CONSTRAINT ck_usuarios_unidade_do_gestor
        CHECK (perfil <> 'GESTOR_UNIDADE' OR unidade_id IS NOT NULL);

-- Indices compostos SARGables para os endpoints de resumo, barras e rosca da HU23
CREATE INDEX idx_chamados_hu23_escopo_status_aberto
    ON chamados (origem_dado, unidade_id, status, aberto_em);

CREATE INDEX idx_chamados_hu23_categoria_aberto
    ON chamados (origem_dado, categoria_id, aberto_em);

CREATE INDEX idx_chamados_hu23_prioridade_status
    ON chamados (origem_dado, prioridade_final, status, unidade_id);
