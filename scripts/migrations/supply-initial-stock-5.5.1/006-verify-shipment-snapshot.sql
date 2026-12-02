-- Before opening the application, the shared marker introduced by 005 must be null.
SELECT COUNT(*) AS planos_historicos_com_fotografia_inventada
FROM supply_plan
WHERE shipment_snapshot_available IS NOT NULL;
