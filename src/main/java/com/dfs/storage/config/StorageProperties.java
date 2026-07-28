package com.dfs.storage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Bound from the `dfs.*` keys in application.yml.
 *
 * nodes             - list of S3 "storage nodes". Each node is a bucket
 *                      (or bucket+region) that stores chunk replicas.
 *                      Using multiple buckets/regions is what gives the
 *                      "distributed" property real fault-tolerance,
 *                      instead of just splitting keys inside one bucket.
 * chunkSizeBytes    - size of each chunk before a file is split up.
 * replicationFactor - how many different nodes each chunk is written to.
 */
@ConfigurationProperties(prefix = "dfs")
public class StorageProperties {

    private List<StorageNode> nodes;
    private long chunkSizeBytes = 5 * 1024 * 1024; // 5 MB default
    private int replicationFactor = 2;

    public List<StorageNode> getNodes() {
        return nodes;
    }

    public void setNodes(List<StorageNode> nodes) {
        this.nodes = nodes;
    }

    public long getChunkSizeBytes() {
        return chunkSizeBytes;
    }

    public void setChunkSizeBytes(long chunkSizeBytes) {
        this.chunkSizeBytes = chunkSizeBytes;
    }

    public int getReplicationFactor() {
        return replicationFactor;
    }

    public void setReplicationFactor(int replicationFactor) {
        this.replicationFactor = replicationFactor;
    }

    public static class StorageNode {
        private String id;
        private String bucket;
        private String region;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getBucket() {
            return bucket;
        }

        public void setBucket(String bucket) {
            this.bucket = bucket;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }
    }
}
