-- Normal writes remain append-only. The local laboratory reset may delete inside
-- its own transaction; UPDATE and TRUNCATE are always rejected by these triggers.
CREATE OR REPLACE FUNCTION reject_block_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND current_setting('chainguard.lab_reset', true) = 'on' THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'Persisted blocks are append-only' USING ERRCODE = '23514';
END;
$$;
