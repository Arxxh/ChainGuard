package dev.chainguard.repository;

import dev.chainguard.exception.NotFoundException;
import dev.chainguard.model.Block;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;

@Repository
public class BlockRepository {
    private static final RowMapper<Block> MAPPER =
            (rs, n) ->
                    new Block(
                            rs.getLong("block_index"),
                            rs.getTimestamp("created_at").toInstant(),
                            rs.getString("data"),
                            rs.getString("previous_hash"),
                            rs.getString("hash"),
                            rs.getString("signature"),
                            rs.getString("signer_key_id"));
    private final JdbcClient jdbc;

    public BlockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void lockChain() {
        jdbc.sql("SELECT id FROM chain_lock WHERE id = 1 FOR UPDATE").query(Integer.class).single();
    }

    public List<Block> all() {
        return jdbc.sql("SELECT * FROM blocks ORDER BY block_index").query(MAPPER).list();
    }

    public List<Block> through(long index) {
        return jdbc.sql("SELECT * FROM blocks WHERE block_index <= ? ORDER BY block_index")
                .param(index)
                .query(MAPPER)
                .list();
    }

    public List<Block> page(long from, int limit) {
        return jdbc.sql("SELECT * FROM blocks WHERE block_index >= ? ORDER BY block_index LIMIT ?")
                .params(from, limit)
                .query(MAPPER)
                .list();
    }

    public Block get(long index) {
        return jdbc.sql("SELECT * FROM blocks WHERE block_index = ?")
                .param(index)
                .query(MAPPER)
                .optional()
                .orElseThrow(() -> new NotFoundException("Block not found"));
    }

    public void insert(Block block) {
        jdbc.sql(
                        """
                INSERT INTO blocks(block_index, created_at, data, previous_hash, hash, signature, signer_key_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)
                .params(
                        block.index(),
                        Timestamp.from(block.timestamp()),
                        block.data(),
                        block.previousHash(),
                        block.hash(),
                        block.signature(),
                        block.signerKeyId())
                .update();
    }
}
