-- Inventory Plan 5.5.1. Run with Web and Batch writers stopped and a validated backup.
-- Historic stored balances retain their previous effective quantities. Historical shipment
-- detail is preserved in its original table. The new commitment columns remain null.
DROP PROCEDURE IF EXISTS verify_inventory_plan_free_551;
DELIMITER $$
CREATE PROCEDURE verify_inventory_plan_free_551()
BEGIN
    IF (SELECT count(*) FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'inventory_plan_linha'
              AND column_name IN ('quantidade_estoque_projetado_irrestrito', 'quantidade_estoque_projetado_restrito', 'quantidade_estoque_projetado_trabalho', 'quantidade_estoque_seguranca_baseline', 'quantidade_estoque_seguranca_restrito_baseline', 'quantidade_estoque_maximo_baseline', 'quantidade_estoque_maximo_restrito_baseline', 'quantidade_estoque_baseline', 'quantidade_estoque_restrito_baseline')) <> 9 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inventory Plan cutover requires all nine source columns';
    END IF;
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
    ALTER TABLE inventory_plan_linha
        DROP COLUMN quantidade_estoque_projetado_irrestrito,
        DROP COLUMN quantidade_estoque_projetado_restrito,
        DROP COLUMN quantidade_estoque_projetado_trabalho,
        DROP COLUMN quantidade_estoque_seguranca_baseline,
        DROP COLUMN quantidade_estoque_seguranca_restrito_baseline,
        DROP COLUMN quantidade_estoque_maximo_baseline,
        DROP COLUMN quantidade_estoque_maximo_restrito_baseline,
        DROP COLUMN quantidade_estoque_baseline,
        DROP COLUMN quantidade_estoque_restrito_baseline;
END$$
DELIMITER ;
CALL verify_inventory_plan_free_551();
DROP PROCEDURE verify_inventory_plan_free_551;
