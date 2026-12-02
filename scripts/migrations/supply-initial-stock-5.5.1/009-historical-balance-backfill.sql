-- Run after 007/008 and before new writes. Historical totals are assigned
-- to unshipped balance by policy, not recovered shipment facts. Snapshot
-- markers remain NULL. Preserve rows with any previously populated split.
UPDATE distribution_plan_item
SET quantidade_saldo_sem_remessa = quantidade_ordem_firme_irrestrita,
    quantidade_remessa_em_separacao = 0,
    quantidade_saldo_sem_remessa_atendida_restrita = quantidade_ordem_firme_restrita,
    quantidade_remessa_em_separacao_atendida_restrita = CASE WHEN quantidade_ordem_firme_restrita IS NULL THEN NULL ELSE 0 END
WHERE quantidade_ordem_firme_irrestrita IS NOT NULL
  AND quantidade_saldo_sem_remessa IS NULL AND quantidade_remessa_em_separacao IS NULL
  AND quantidade_saldo_sem_remessa_atendida_restrita IS NULL AND quantidade_remessa_em_separacao_atendida_restrita IS NULL
  AND supply_plan_id IN (SELECT id FROM supply_plan WHERE shipment_snapshot_available IS NULL AND order_line_snapshot_available IS NULL);

UPDATE demanda_direta_considerada_linha
SET quantidade_saldo_sem_remessa = COALESCE(quantidade_carteira_original, 0) + COALESCE(quantidade_carteira_original_propagada_location_interna, 0),
    quantidade_remessa_em_separacao = 0,
    quantidade_saldo_sem_remessa_atendida_restrita = quantidade_demanda_direta_carteira_restrita,
    quantidade_remessa_em_separacao_atendida_restrita = CASE WHEN quantidade_demanda_direta_carteira_restrita IS NULL THEN NULL ELSE 0 END
WHERE (quantidade_carteira_original IS NOT NULL OR quantidade_carteira_original_propagada_location_interna IS NOT NULL)
  AND quantidade_saldo_sem_remessa IS NULL AND quantidade_remessa_em_separacao IS NULL
  AND quantidade_saldo_sem_remessa_atendida_restrita IS NULL AND quantidade_remessa_em_separacao_atendida_restrita IS NULL
  AND supply_plan_id IN (SELECT id FROM supply_plan WHERE shipment_snapshot_available IS NULL AND order_line_snapshot_available IS NULL);
