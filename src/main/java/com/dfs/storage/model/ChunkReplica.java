package com.dfs.storage.model;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/**
 * One physical copy of a chunk, stored on one storage node (S3 bucket).
 * Stored as a nested map inside a ChunkMetadata item - there is no
 * separate DynamoDB table for replicas, since a file's chunks and
 * their replicas are always read/written together as one unit.
 */
@DynamoDbBean
public class ChunkReplica {

    private String nodeId;
    private String bucket;
    private String s3Key;
    private String status; // ReplicaStatus name(): HEALTHY | UNREACHABLE

    public enum ReplicaStatus {
        HEALTHY, UNREACHABLE
    }

    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }

    public String getBucket() { return bucket; }
    public void setBucket(String bucket) { this.bucket = bucket; }

    public String getS3Key() { return s3Key; }
    public void setS3Key(String s3Key) { this.s3Key = s3Key; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
