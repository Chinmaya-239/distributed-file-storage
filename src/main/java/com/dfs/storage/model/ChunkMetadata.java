package com.dfs.storage.model;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

import java.util.ArrayList;
import java.util.List;

/**
 * Metadata for one chunk of a file. Nested as an element of the
 * `chunks` list attribute on a FileMetadata item - not its own table.
 */
@DynamoDbBean
public class ChunkMetadata {

    private int chunkIndex;
    private long sizeBytes;
    private String checksumSha256;
    private List<ChunkReplica> replicas = new ArrayList<>();

    public int getChunkIndex() { return chunkIndex; }
    public void setChunkIndex(int chunkIndex) { this.chunkIndex = chunkIndex; }

    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }

    public String getChecksumSha256() { return checksumSha256; }
    public void setChecksumSha256(String checksumSha256) { this.checksumSha256 = checksumSha256; }

    public List<ChunkReplica> getReplicas() { return replicas; }
    public void setReplicas(List<ChunkReplica> replicas) { this.replicas = replicas; }
}
