-- Community only. This column belongs to the shared Supply Plan entity.
-- The feature and outbound ledger remain unavailable in standalone Community.
ALTER TABLE supply_plan
    ADD COLUMN shipment_snapshot_available BOOLEAN NULL;
