-- Run immediately after 009, before resuming writes. Both counts must be zero.
SELECT COUNT(*) AS historico_transferencia_pendente FROM distribution_plan_item
WHERE quantidade_ordem_firme_irrestrita IS NOT NULL AND quantidade_saldo_sem_remessa IS NULL
  AND quantidade_remessa_em_separacao IS NULL AND quantidade_saldo_sem_remessa_atendida_restrita IS NULL
  AND quantidade_remessa_em_separacao_atendida_restrita IS NULL
  AND supply_plan_id IN (SELECT id FROM supply_plan WHERE shipment_snapshot_available IS NULL AND order_line_snapshot_available IS NULL);
SELECT COUNT(*) AS historico_carteira_pendente FROM demanda_direta_considerada_linha
WHERE (quantidade_carteira_original IS NOT NULL OR quantidade_carteira_original_propagada_location_interna IS NOT NULL) AND quantidade_saldo_sem_remessa IS NULL
  AND quantidade_remessa_em_separacao IS NULL AND quantidade_saldo_sem_remessa_atendida_restrita IS NULL
  AND quantidade_remessa_em_separacao_atendida_restrita IS NULL
  AND supply_plan_id IN (SELECT id FROM supply_plan WHERE shipment_snapshot_available IS NULL AND order_line_snapshot_available IS NULL);

SELECT COUNT(*) AS saldos_historicos_inconsistentes FROM distribution_plan_item
WHERE quantidade_remessa_em_separacao = 0 AND quantidade_saldo_sem_remessa IS NOT NULL
  AND quantidade_ordem_firme_irrestrita IS NOT NULL
  AND ABS(quantidade_saldo_sem_remessa - quantidade_ordem_firme_irrestrita) > 0.000001
  AND supply_plan_id IN (SELECT id FROM supply_plan WHERE shipment_snapshot_available IS NULL AND order_line_snapshot_available IS NULL);
SELECT COUNT(*) AS saldos_carteira_inconsistentes FROM demanda_direta_considerada_linha
WHERE quantidade_remessa_em_separacao = 0 AND quantidade_saldo_sem_remessa IS NOT NULL
  AND (quantidade_carteira_original IS NOT NULL OR quantidade_carteira_original_propagada_location_interna IS NOT NULL)
  AND ABS(quantidade_saldo_sem_remessa - (COALESCE(quantidade_carteira_original, 0) + COALESCE(quantidade_carteira_original_propagada_location_interna, 0))) > 0.000001
  AND supply_plan_id IN (SELECT id FROM supply_plan WHERE shipment_snapshot_available IS NULL AND order_line_snapshot_available IS NULL);
