-- A stable singleton row also serializes genesis creation when the chain is empty.
CREATE TABLE chain_lock (id integer PRIMARY KEY CHECK (id = 1));
INSERT INTO chain_lock (id) VALUES (1);

CREATE TABLE blocks (
    block_index bigint PRIMARY KEY CHECK (block_index >= 0),
    created_at timestamptz NOT NULL,
    data text NOT NULL CHECK (char_length(data) BETWEEN 1 AND 8000),
    previous_hash varchar(64) NOT NULL CHECK (previous_hash ~ '^[0-9a-f]{64}$'),
    hash varchar(64) NOT NULL UNIQUE CHECK (hash ~ '^[0-9a-f]{64}$'),
    signature varchar(88) NOT NULL CHECK (signature ~ '^[A-Za-z0-9+/]{86}==$'),
    signer_key_id varchar(64) NOT NULL CHECK (signer_key_id ~ '^[0-9a-f]{64}$')
);

CREATE FUNCTION reject_block_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Persisted blocks are append-only' USING ERRCODE = '23514';
END;
$$;
CREATE TRIGGER blocks_append_only BEFORE UPDATE OR DELETE ON blocks
    FOR EACH ROW EXECUTE FUNCTION reject_block_mutation();
CREATE TRIGGER blocks_no_truncate BEFORE TRUNCATE ON blocks
    FOR EACH STATEMENT EXECUTE FUNCTION reject_block_mutation();

CREATE TABLE operations (
    id uuid PRIMARY KEY,
    kind varchar(40) NOT NULL,
    created_at timestamptz NOT NULL
);
CREATE TABLE crypto_traces (
    id uuid PRIMARY KEY,
    operation_id uuid NOT NULL REFERENCES operations(id),
    sequence integer NOT NULL CHECK (sequence >= 0),
    block_index bigint,
    algorithm varchar(40) NOT NULL,
    operation_type varchar(40) NOT NULL,
    success boolean NOT NULL,
    duration_nanos bigint NOT NULL CHECK (duration_nanos >= 0),
    created_at timestamptz NOT NULL,
    details jsonb NOT NULL,
    UNIQUE (operation_id, sequence)
);
CREATE INDEX crypto_traces_block_idx ON crypto_traces(block_index);
