ALTER TABLE messages ADD COLUMN type TEXT NOT NULL DEFAULT 'USER';
ALTER TABLE messages ADD COLUMN offer_id UUID;
ALTER TABLE messages ALTER COLUMN sender_id DROP NOT NULL;
ALTER TABLE messages ADD CONSTRAINT ck_messages_type CHECK (
    (type = 'USER' AND sender_id IS NOT NULL AND offer_id IS NULL)
    OR (type = 'SYSTEM' AND sender_id IS NULL AND offer_id IS NOT NULL)
);
