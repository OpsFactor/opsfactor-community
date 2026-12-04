-- Inventory Plan 5.5.1. Run with Web and Batch writers stopped and a validated backup.
-- Historic stored balances retain their previous effective quantities. Historical shipment
-- detail is preserved in its original table. The new commitment columns remain null.
DROP PROCEDURE IF EXISTS migrate_inventory_plan_free_551;
DELIMITER $$
CREATE PROCEDURE migrate_inventory_plan_free_551()
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
    IF (SELECT count(*) FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'inventory_plan_linha'
              AND column_name IN ('quantidade_estoque_projetado_irrestrito', 'quantidade_estoque_projetado_restrito', 'quantidade_estoque_projetado_trabalho', 'quantidade_estoque_seguranca_baseline', 'quantidade_estoque_seguranca_restrito_baseline', 'quantidade_estoque_maximo_baseline', 'quantidade_estoque_maximo_restrito_baseline', 'quantidade_estoque_baseline', 'quantidade_estoque_restrito_baseline')) <> 9 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inventory Plan cutover requires all nine source columns';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'inventory_plan_linha' AND column_name = 'quantidade_estoque_livre_projetado_irrestrito') THEN
        ALTER TABLE inventory_plan_linha ADD COLUMN quantidade_estoque_livre_projetado_irrestrito DOUBLE NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'inventory_plan_linha' AND column_name = 'quantidade_estoque_livre_projetado_restrito') THEN
        ALTER TABLE inventory_plan_linha ADD COLUMN quantidade_estoque_livre_projetado_restrito DOUBLE NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'inventory_plan_linha' AND column_name = 'quantidade_estoque_livre_projetado_trabalho') THEN
        ALTER TABLE inventory_plan_linha ADD COLUMN quantidade_estoque_livre_projetado_trabalho DOUBLE NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'inventory_plan_linha' AND column_name = 'quantidade_estoque_empenhado') THEN
        ALTER TABLE inventory_plan_linha ADD COLUMN quantidade_estoque_empenhado DOUBLE NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'inventory_plan_linha' AND column_name = 'quantidade_saida_estoque_empenhado') THEN
        ALTER TABLE inventory_plan_linha ADD COLUMN quantidade_saida_estoque_empenhado DOUBLE NULL;
    END IF;
    START TRANSACTION;
    UPDATE inventory_plan_linha SET quantidade_estoque_livre_projetado_irrestrito = CASE WHEN quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_irrestrito,0)+COALESCE(quantidade_estoque_baseline,0) END WHERE quantidade_estoque_livre_projetado_irrestrito IS NULL AND (quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL);
    UPDATE inventory_plan_linha SET quantidade_estoque_livre_projetado_restrito = CASE WHEN quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_restrito,0)+COALESCE(quantidade_estoque_restrito_baseline,0) END WHERE quantidade_estoque_livre_projetado_restrito IS NULL AND (quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL);
    UPDATE inventory_plan_linha SET quantidade_estoque_livre_projetado_trabalho = quantidade_estoque_projetado_trabalho WHERE quantidade_estoque_livre_projetado_trabalho IS NULL AND (quantidade_estoque_projetado_trabalho IS NOT NULL);
    UPDATE inventory_plan_linha SET quantidade_estoque_maximo_irrestrito = GREATEST(COALESCE(quantidade_estoque_maximo_irrestrito,0), COALESCE(quantidade_estoque_maximo_baseline,0), COALESCE(quantidade_estoque_seguranca_irrestrito,0)+COALESCE(quantidade_estoque_seguranca_baseline,0)),
        quantidade_estoque_seguranca_irrestrito = CASE WHEN quantidade_estoque_seguranca_baseline IS NULL THEN quantidade_estoque_seguranca_irrestrito ELSE COALESCE(quantidade_estoque_seguranca_irrestrito,0)+COALESCE(quantidade_estoque_seguranca_baseline,0) END,
        quantidade_estoque_seguranca_baseline = NULL, quantidade_estoque_maximo_baseline = NULL WHERE quantidade_estoque_seguranca_baseline IS NOT NULL OR quantidade_estoque_maximo_baseline IS NOT NULL;
    UPDATE inventory_plan_linha SET quantidade_estoque_maximo_restrito = GREATEST(COALESCE(quantidade_estoque_maximo_restrito,0), COALESCE(quantidade_estoque_maximo_restrito_baseline,0), COALESCE(quantidade_estoque_seguranca_restrito,0)+COALESCE(quantidade_estoque_seguranca_restrito_baseline,0)),
        quantidade_estoque_seguranca_restrito = CASE WHEN quantidade_estoque_seguranca_restrito_baseline IS NULL THEN quantidade_estoque_seguranca_restrito ELSE COALESCE(quantidade_estoque_seguranca_restrito,0)+COALESCE(quantidade_estoque_seguranca_restrito_baseline,0) END,
        quantidade_estoque_seguranca_restrito_baseline = NULL, quantidade_estoque_maximo_restrito_baseline = NULL WHERE quantidade_estoque_seguranca_restrito_baseline IS NOT NULL OR quantidade_estoque_maximo_restrito_baseline IS NOT NULL;
    IF EXISTS (SELECT 1 FROM inventory_plan_linha WHERE
        ((quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL) AND (NOT (quantidade_estoque_livre_projetado_irrestrito <=> (CASE WHEN quantidade_estoque_projetado_irrestrito IS NOT NULL OR quantidade_estoque_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_irrestrito,0)+COALESCE(quantidade_estoque_baseline,0) END)))) OR
        ((quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL) AND (NOT (quantidade_estoque_livre_projetado_restrito <=> (CASE WHEN quantidade_estoque_projetado_restrito IS NOT NULL OR quantidade_estoque_restrito_baseline IS NOT NULL THEN COALESCE(quantidade_estoque_projetado_restrito,0)+COALESCE(quantidade_estoque_restrito_baseline,0) END)))) OR
        ((quantidade_estoque_projetado_trabalho IS NOT NULL) AND (NOT (quantidade_estoque_livre_projetado_trabalho <=> (quantidade_estoque_projetado_trabalho)))) OR
        quantidade_estoque_seguranca_baseline IS NOT NULL OR
        quantidade_estoque_seguranca_restrito_baseline IS NOT NULL OR
        quantidade_estoque_maximo_baseline IS NOT NULL OR
        quantidade_estoque_maximo_restrito_baseline IS NOT NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inventory Plan effective history differs or old policy amounts remain';
    END IF;
    COMMIT;
END$$
DELIMITER ;
CALL migrate_inventory_plan_free_551();
DROP PROCEDURE migrate_inventory_plan_free_551;
