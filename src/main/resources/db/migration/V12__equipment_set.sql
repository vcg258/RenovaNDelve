-- 장비 세트. 같은 세트를 2개, 3개 착용하면 효과가 켜진다 (EquipmentSet). 세트가 없는 장비는 NULL.
-- 값은 R__seed_data.sql이 채운다.
ALTER TABLE weapon ADD COLUMN equipment_set VARCHAR(20);
ALTER TABLE armor  ADD COLUMN equipment_set VARCHAR(20);
ALTER TABLE helmet ADD COLUMN equipment_set VARCHAR(20);
