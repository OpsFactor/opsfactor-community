-- Community only. The Supply Plan is mapped by both Community and Enterprise.
-- This column remains null in Community. The order line detail table is private.
ALTER TABLE supply_plan
    ADD COLUMN order_line_snapshot_available BOOLEAN NULL;
