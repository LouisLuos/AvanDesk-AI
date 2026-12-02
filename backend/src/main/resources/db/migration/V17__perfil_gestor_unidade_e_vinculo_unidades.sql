-- =============================================
-- V15__perfil_gestor_unidade_e_vinculo_unidades.sql
-- HU20 (T20.1): Adiciona perfil GESTOR_UNIDADE e tabela usuario_unidades,
-- garantindo por constraint trigger diferido que todo GESTOR_UNIDADE possua
-- ao menos uma unidade ativa vinculada ao concluir a transacao.
-- =============================================

ALTER TABLE usuarios DROP CONSTRAINT ck_usuarios_perfil;

ALTER TABLE usuarios
    ADD CONSTRAINT ck_usuarios_perfil CHECK (perfil IN (
        'ANALISTA_SUPORTE',
        'LIDERANCA_TI',
        'ADMIN',
        'SOLICITANTE',
        'GESTOR_UNIDADE'
    ));

CREATE TABLE usuario_unidades (
    usuario_id UUID        NOT NULL REFERENCES usuarios (id) ON DELETE CASCADE,
    unidade_id UUID        NOT NULL REFERENCES unidades (id),
    criado_em  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (usuario_id, unidade_id)
);

CREATE INDEX idx_usuario_unidades_unidade ON usuario_unidades (unidade_id);

CREATE FUNCTION validar_gestor_possui_unidade_ativa() RETURNS trigger AS $$
DECLARE
    v_usuario_id UUID;
    v_perfil     VARCHAR(30);
    v_tem_ativa  BOOLEAN;
BEGIN
    IF TG_TABLE_NAME = 'usuarios' THEN
        v_usuario_id := NEW.id;
    ELSE
        v_usuario_id := OLD.usuario_id;
    END IF;

    SELECT perfil INTO v_perfil
    FROM usuarios
    WHERE id = v_usuario_id;

    IF v_perfil = 'GESTOR_UNIDADE' THEN
        SELECT EXISTS (
            SELECT 1
            FROM usuario_unidades uu
            JOIN unidades u ON u.id = uu.unidade_id
            WHERE uu.usuario_id = v_usuario_id
              AND u.ativo = TRUE
        ) INTO v_tem_ativa;

        IF NOT v_tem_ativa THEN
            RAISE EXCEPTION 'Todo usuario com perfil GESTOR_UNIDADE deve possuir ao menos uma unidade ativa associada (usuario_id=%).', v_usuario_id
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;

    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER trg_usuarios_gestor_unidade_obrigatoria
    AFTER INSERT OR UPDATE OF perfil ON usuarios
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    WHEN (NEW.perfil = 'GESTOR_UNIDADE')
    EXECUTE FUNCTION validar_gestor_possui_unidade_ativa();

CREATE CONSTRAINT TRIGGER trg_usuario_unidades_gestor_nao_fica_sem_ativa
    AFTER DELETE OR UPDATE ON usuario_unidades
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    EXECUTE FUNCTION validar_gestor_possui_unidade_ativa();
