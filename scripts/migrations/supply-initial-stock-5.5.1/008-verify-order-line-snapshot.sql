-- Before opening the application, the shared marker introduced by 007 must be null.
SELECT COUNT(*) AS planos_historicos_com_detalhes_de_ordem_inventados
FROM supply_plan
WHERE order_line_snapshot_available IS NOT NULL;
