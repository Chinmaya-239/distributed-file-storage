package com.dfs.storage.service;

import com.dfs.storage.config.StorageProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides which storage nodes (S3 buckets) hold the replicas for a
 * given chunk. Uses a simple rotating-offset scheme so that
 * consecutive chunks of the same file don't all land on the same
 * "primary" node - this spreads load across nodes evenly, similar in
 * spirit to how HDFS/Ceph rotate primary replica placement.
 */
@Component
public class NodeSelector {

    private final StorageProperties properties;

    public NodeSelector(StorageProperties properties) {
        this.properties = properties;
    }

    /**
     * @param chunkIndex position of the chunk within the file
     * @return ordered list of nodes to write replicas to; first node
     *         listed is preferred for reads when healthy
     */
    public List<StorageProperties.StorageNode> selectNodesForChunk(int chunkIndex) {
        List<StorageProperties.StorageNode> nodes = properties.getNodes();
        int nodeCount = nodes.size();
        int replicationFactor = Math.min(properties.getReplicationFactor(), nodeCount);

        List<StorageProperties.StorageNode> selected = new ArrayList<>(replicationFactor);
        int offset = chunkIndex % nodeCount;
        for (int i = 0; i < replicationFactor; i++) {
            selected.add(nodes.get((offset + i) % nodeCount));
        }
        return selected;
    }
}
