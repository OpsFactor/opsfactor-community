-- Inventory Plan 5.5.1. Run with Web and Batch writers stopped and a validated backup.
-- Historic stored balances retain their previous effective quantities. Historical shipment
-- detail is preserved in its original table. The new commitment columns remain null.
BEGIN;
ALTER TABLE inventory_plan_linha
    ADD COLUMN IF NOT EXISTS quantidade_estoque_livre_projetado_irrestrito DOUBLE PRECISION NULL,
    ADD COLUMN IF NOT EXISTS quantidade_estoque_livre_projetado_restrito DOUBLE PRECISION NULL,
    ADD COLUMN IF NOT EXISTS quantidade_estoque_livre_projetado_trabalho DOUBLE PRECISION NULL,
    ADD COLUMN IF NOT EXISTS quantidade_estoque_empenhado DOUBLE PRECISION NULL,
    ADD COLUMN IF NOT EXISTS quantidade_saida_estoque_empenhado DOUBLE PRECISION NULL;

UPDATE inventory_plan_linha SET quantidade_estoque_livre_projetado_irrestrito = CASE WHEN quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_irrestrito,0)+COALESCE(quantidade_estoque_baseline,0) END WHERE quantidade_estoque_livre_projetado_irrestrito IS NULL AND (quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL);
UPDATE inventory_plan_linha SET quantidade_estoque_livre_projetado_restrito = CASE WHEN quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_restrito,0)+COALESCE(quantidade_estoque_restrito_baseline,0) END WHERE quantidade_estoque_livre_projetado_restrito IS NULL AND (quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL);
UPDATE inventory_plan_linha SET quantidade_estoque_livre_projetado_trabalho = quantidade_estoque_projetado_trabalho WHERE quantidade_estoque_livre_projetado_trabalho IS NULL AND (quantidade_estoque_projetado_trabalho IS NOT NULL);
UPDATE inventory_plan_linha SET quantidade_estoque_maximo_irrestrito = GREATEST(COALESCE(quantidade_estoque_maximo_irrestrito,0), COALESCE(quantidade_estoque_maximo_baseline,0), COALESCE(quantidade_estoque_seguranca_irrestrito,0)+COALESCE(quantidade_estoque_seguranca_baseline,0)),
    quantidade_estoque_seguranca_irrestrito = CASE WHEN quantidade_estoque_seguranca_baseline IS NULL THEN quantidade_estoque_seguranca_irrestrito ELSE COALESCE(quantidade_estoque_seguranca_irrestrito,0)+COALESCE(quantidade_estoque_seguranca_baseline,0) END,
    quantidade_estoque_seguranca_baseline = NULL, quantidade_estoque_maximo_baseline = NULL WHERE quantidade_estoque_seguranca_baseline IS NOT NULL OR quantidade_estoque_maximo_baseline IS NOT NULL;
UPDATE inventory_plan_linha SET quantidade_estoque_maximo_restrito = GREATEST(COALESCE(quantidade_estoque_maximo_restrito,0), COALESCE(quantidade_estoque_maximo_restrito_baseline,0), COALESCE(quantidade_estoque_seguranca_restrito,0)+COALESCE(quantidade_estoque_seguranca_restrito_baseline,0)),
    quantidade_estoque_seguranca_restrito = CASE WHEN quantidade_estoque_seguranca_restrito_baseline IS NULL THEN quantidade_estoque_seguranca_restrito ELSE COALESCE(quantidade_estoque_seguranca_restrito,0)+COALESCE(quantidade_estoque_seguranca_restrito_baseline,0) END,
    quantidade_estoque_seguranca_restrito_baseline = NULL, quantidade_estoque_maximo_restrito_baseline = NULL WHERE quantidade_estoque_seguranca_restrito_baseline IS NOT NULL OR quantidade_estoque_maximo_restrito_baseline IS NOT NULL;

DO $inventory$
BEGIN
    IF (SELECT count(*) FROM information_schema.columns
            WHERE table_schema = current_schema() AND table_name = 'inventory_plan_linha'
              AND column_name IN ('quantidade_estoque_livre_projetado_irrestrito', 'quantidade_estoque_livre_projetado_restrito', 'quantidade_estoque_livre_projetado_trabalho', 'quantidade_estoque_empenhado', 'quantidade_saida_estoque_empenhado')) <> 5 THEN
        RAISE EXCEPTION 'Inventory Plan cutover targets are incomplete';
    END IF;
    IF (SELECT count(*) FROM information_schema.columns
            WHERE table_schema = current_schema() AND table_name = 'inventory_plan_linha'
              AND column_name IN ('quantidade_estoque_projetado_irrestrito', 'quantidade_estoque_projetado_restrito', 'quantidade_estoque_projetado_trabalho', 'quantidade_estoque_seguranca_baseline', 'quantidade_estoque_seguranca_restrito_baseline', 'quantidade_estoque_maximo_baseline', 'quantidade_estoque_maximo_restrito_baseline', 'quantidade_estoque_baseline', 'quantidade_estoque_restrito_baseline')) <> 9 THEN
        RAISE EXCEPTION 'Inventory Plan expected all nine source columns before removal';
    END IF;
    IF EXISTS (SELECT 1 FROM inventory_plan_linha WHERE
        ((quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL) AND (quantidade_estoque_livre_projetado_irrestrito IS DISTINCT FROM (CASE WHEN quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_irrestrito,0)+COALESCE(quantidade_estoque_baseline,0) END))) OR
        ((quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL) AND (quantidade_estoque_livre_projetado_restrito IS DISTINCT FROM (CASE WHEN quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_restrito,0)+COALESCE(quantidade_estoque_restrito_baseline,0) END))) OR
        ((quantidade_estoque_projetado_trabalho IS NOT NULL) AND (quantidade_estoque_livre_projetado_trabalho IS DISTINCT FROM (quantidade_estoque_projetado_trabalho))) OR
        quantidade_estoque_seguranca_baseline IS NOT NULL OR
        quantidade_estoque_seguranca_restrito_baseline IS NOT NULL OR
        quantidade_estoque_maximo_baseline IS NOT NULL OR
        quantidade_estoque_maximo_restrito_baseline IS NOT NULL) THEN
        RAISE EXCEPTION 'Inventory Plan effective history differs or old policy amounts remain';
    END IF;
END
$inventory$;
COMMIT;
