CREATE TABLE conversations (
    id UUID PRIMARY KEY,
    listing_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    interested_user_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    last_activity_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_conversations_listing_interested UNIQUE (listing_id, interested_user_id)
);

CREATE INDEX idx_conversations_owner_activity ON conversations (owner_id, last_activity_at, id);
CREATE INDEX idx_conversations_interested_activity ON conversations (interested_user_id, last_activity_at, id);

CREATE TABLE messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    sender_id UUID NOT NULL,
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_messages_conversation_created ON messages (conversation_id, created_at, id);
