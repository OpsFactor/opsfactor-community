-- Community only. Apply once on an older standalone Community database.
-- The entity is shared with Enterprise, but Community exposes none of the private controls.
-- MySQL/MariaDB DDL commits implicitly.
ALTER TABLE perfil_execucao_supply_plan
    ADD COLUMN tipo_estoque_inicial VARCHAR(30) NULL,
    ADD COLUMN projeta_perdas_por_validade BOOLEAN NULL,
    ADD COLUMN considera_bloqueio_estoque_inicial BOOLEAN NULL,
    ADD COLUMN considera_data_liberacao_estoque BOOLEAN NULL,
    ADD COLUMN incremento_percentual_prioridade_remessa DOUBLE NULL;

-- The shared persistence entities also declare nullable planning outputs.
ALTER TABLE inventory_plan_linha
    ADD COLUMN quantidade_estoque_bloqueado DOUBLE NULL,
    ADD COLUMN quantidade_liberacao_estoque_bloqueado DOUBLE NULL;

ALTER TABLE distribution_plan_item
    ADD COLUMN quantidade_saldo_sem_remessa DOUBLE NULL,
    ADD COLUMN quantidade_remessa_em_separacao DOUBLE NULL,
    ADD COLUMN quantidade_saldo_sem_remessa_atendida_restrita DOUBLE NULL,
    ADD COLUMN quantidade_remessa_em_separacao_atendida_restrita DOUBLE NULL;

ALTER TABLE demanda_direta_considerada_linha
    ADD COLUMN quantidade_saldo_sem_remessa DOUBLE NULL,
    ADD COLUMN quantidade_remessa_em_separacao DOUBLE NULL,
    ADD COLUMN quantidade_saldo_sem_remessa_atendida_restrita DOUBLE NULL,
    ADD COLUMN quantidade_remessa_em_separacao_atendida_restrita DOUBLE NULL;
