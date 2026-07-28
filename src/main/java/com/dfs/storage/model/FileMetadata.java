package com.dfs.storage.model;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Top-level DynamoDB item. Table: file_metadata, partition key: id.
 *
 * Chunk and replica metadata are nested directly inside this item
 * (List<ChunkMetadata>, each holding List<ChunkReplica>) rather than
 * split across separate tables - a file and all its chunk/replica
 * records are always read and written together as one unit, so a
 * single-item design avoids extra round trips and keeps writes atomic.
 *
 * Trade-off: DynamoDB items are capped at 400 KB, so a file with an
 * extremely large number of chunks (very large file + small chunk
 * size) could approach that limit. See README "DynamoDB item size
 * limit" for how to split chunks into their own table if needed.
 */
@DynamoDbBean
public class FileMetadata {

    private String id = UUID.randomUUID().toString();
    private String originalName;
    private long sizeBytes;
    private String contentType;
    private int totalChunks;
    private String checksumSha256;
    private String status = FileStatus.UPLOADING.name();
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
    private List<ChunkMetadata> chunks = new ArrayList<>();

    public enum FileStatus {
        UPLOADING, AVAILABLE, DEGRADED, FAILED, DELETED
    }

    @DynamoDbPartitionKey
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getOriginalName() { return originalName; }
    public void setOriginalName(String originalName) { this.originalName = originalName; }

    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public int getTotalChunks() { return totalChunks; }
    public void setTotalChunks(int totalChunks) { this.totalChunks = totalChunks; }

    public String getChecksumSha256() { return checksumSha256; }
    public void setChecksumSha256(String checksumSha256) { this.checksumSha256 = checksumSha256; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public List<ChunkMetadata> getChunks() { return chunks; }
    public void setChunks(List<ChunkMetadata> chunks) { this.chunks = chunks; }
}
