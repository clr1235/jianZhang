-- Existing products remain UNSET until an administrator confirms the rule.
ALTER TABLE jianzhang.product
  ADD COLUMN required_attributes jsonb NOT NULL DEFAULT '[]'::jsonb,
  ADD CONSTRAINT product_check_fields CHECK (
    jsonb_typeof(required_attributes) = 'array'
    AND (check_mode = 'SPEC') = (jsonb_array_length(required_attributes) > 0)
  );
