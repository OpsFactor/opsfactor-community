-- Inventory Plan 5.5.1. Run with Web and Batch writers stopped and a validated backup.
-- Historic stored balances retain their previous effective quantities. Historical shipment
-- detail is preserved in its original table. The new commitment columns remain null.
SELECT COUNT(*) AS inventory_plan_lines,
       COUNT(quantidade_estoque_livre_projetado_irrestrito) AS unconstrained_rows,
       COUNT(quantidade_estoque_livre_projetado_restrito) AS constrained_rows,
       COUNT(quantidade_estoque_livre_projetado_trabalho) AS working_rows,
       COUNT(quantidade_estoque_empenhado) AS committed_rows,
       COUNT(quantidade_saida_estoque_empenhado) AS committed_outbound_rows
FROM inventory_plan_linha;
