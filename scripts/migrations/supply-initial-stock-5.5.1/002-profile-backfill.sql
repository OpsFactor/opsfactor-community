-- Community only. Never apply this file to a database used by Enterprise.
-- Community supports only AGREGADO, regardless of the old segment flag.
START TRANSACTION;

UPDATE perfil_execucao_supply_plan
SET tipo_estoque_inicial = 'AGREGADO',
    projeta_perdas_por_validade = NULL,
    considera_bloqueio_estoque_inicial = NULL,
    considera_data_liberacao_estoque = NULL,
    incremento_percentual_prioridade_remessa = NULL
WHERE tipo_estoque_inicial IS NULL
   OR tipo_estoque_inicial <> 'AGREGADO'
   OR projeta_perdas_por_validade IS NOT NULL
   OR considera_bloqueio_estoque_inicial IS NOT NULL
   OR considera_data_liberacao_estoque IS NOT NULL
   OR incremento_percentual_prioridade_remessa IS NOT NULL;

COMMIT;
