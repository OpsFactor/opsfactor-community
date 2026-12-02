-- Community only. All counts must be zero before the new application starts.
SELECT COUNT(*) AS perfis_fora_do_schema_funcional_community
FROM perfil_execucao_supply_plan
WHERE tipo_estoque_inicial IS NULL
   OR tipo_estoque_inicial <> 'AGREGADO'
   OR projeta_perdas_por_validade IS NOT NULL
   OR considera_bloqueio_estoque_inicial IS NOT NULL
   OR considera_data_liberacao_estoque IS NOT NULL
   OR incremento_percentual_prioridade_remessa IS NOT NULL;

SELECT COUNT(*) AS linhas_historicas_de_estoque_preenchidas
FROM inventory_plan_linha
WHERE quantidade_estoque_bloqueado IS NOT NULL
   OR quantidade_liberacao_estoque_bloqueado IS NOT NULL;

SELECT COUNT(*) AS transferencias_historicas_com_remessa_inventada
FROM distribution_plan_item
WHERE quantidade_saldo_sem_remessa IS NOT NULL
   OR quantidade_remessa_em_separacao IS NOT NULL
   OR quantidade_saldo_sem_remessa_atendida_restrita IS NOT NULL
   OR quantidade_remessa_em_separacao_atendida_restrita IS NOT NULL;

SELECT COUNT(*) AS vendas_historicas_com_remessa_inventada
FROM demanda_direta_considerada_linha
WHERE quantidade_saldo_sem_remessa IS NOT NULL
   OR quantidade_remessa_em_separacao IS NOT NULL
   OR quantidade_saldo_sem_remessa_atendida_restrita IS NOT NULL
   OR quantidade_remessa_em_separacao_atendida_restrita IS NOT NULL;
