ALTER TABLE jianzhang.purchase_item ADD COLUMN retired boolean NOT NULL DEFAULT false;

-- Every correction is a separate snapshot. Retired rows never contribute to active quantities.
CREATE TABLE jianzhang.purchase_recognition (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  item_id bigint NOT NULL REFERENCES jianzhang.purchase_item,
  actor_id bigint NOT NULL REFERENCES jianzhang.app_user,
  recorded_at timestamptz NOT NULL DEFAULT now(),
  action text NOT NULL CHECK (action IN ('ADD','REPLACE','CORRECT','REMOVE')),
  batch_id varchar(36),
  segment integer,
  request_hash text,
  original jsonb,
  name varchar(160) NOT NULL,
  actual_spec varchar(500),
  quantity integer NOT NULL,
  reason varchar(300),
  CHECK ((action IN ('ADD','REPLACE')) = (original IS NOT NULL AND batch_id IS NOT NULL AND segment IS NOT NULL)),
  UNIQUE(batch_id,segment)
);
CREATE INDEX recognition_item_idx ON jianzhang.purchase_recognition(item_id,id);
