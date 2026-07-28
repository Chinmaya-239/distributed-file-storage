package com.dfs.storage.service;

import com.dfs.storage.config.StorageProperties;
import com.dfs.storage.model.ChunkMetadata;
import com.dfs.storage.model.ChunkReplica;
import com.dfs.storage.model.FileMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

/**
 * Periodically verifies that every chunk replica is still reachable,
 * and flags a file DEGRADED if any chunk has fallen below the
 * configured replication factor. This is the "self-healing" half of
 * the distributed design: a node/bucket going away doesn't just
 * degrade reads silently, the system actively detects it.
 *
 * Each FileMetadata item (with its nested chunks/replicas) is rewritten
 * as a whole via putItem after its replica statuses are refreshed,
 * since DynamoDB has no concept of updating a single nested list
 * element in place without a full document read-modify-write here.
 */
@Service
public class ReplicaHealthService {

    private static final Logger log = LoggerFactory.getLogger(ReplicaHealthService.class);

    private final DynamoDbTable<FileMetadata> fileMetadataTable;
    private final S3StorageService s3StorageService;
    private final StorageProperties properties;

    public ReplicaHealthService(DynamoDbTable<FileMetadata> fileMetadataTable,
                                 S3StorageService s3StorageService,
                                 StorageProperties properties) {
        this.fileMetadataTable = fileMetadataTable;
        this.s3StorageService = s3StorageService;
        this.properties = properties;
    }

    /** Runs every 10 minutes by default; interval set in application.yml. */
    @Scheduled(fixedDelayString = "${dfs.health-check-interval-ms:600000}")
    public void reconcileAll() {
        fileMetadataTable.scan().items().forEach(this::reconcileFile);
    }

    private void reconcileFile(FileMetadata file) {
        if (FileMetadata.FileStatus.DELETED.name().equals(file.getStatus())) {
            return;
        }

        boolean anyDegraded = false;
        boolean anyChange = false;

        for (ChunkMetadata chunk : file.getChunks()) {
            int healthyCount = 0;
            for (ChunkReplica replica : chunk.getReplicas()) {
                boolean reachable = s3StorageService.exists(replica.getBucket(), replica.getS3Key());
                String newStatus = reachable
                        ? ChunkReplica.ReplicaStatus.HEALTHY.name()
                        : ChunkReplica.ReplicaStatus.UNREACHABLE.name();

                if (!newStatus.equals(replica.getStatus())) {
                    replica.setStatus(newStatus);
                    anyChange = true;
                }
                if (reachable) healthyCount++;
            }

            if (healthyCount == 0) {
                log.error("Chunk {} of file {} has NO healthy replicas - data loss",
                        chunk.getChunkIndex(), file.getId());
                anyDegraded = true;
            } else if (healthyCount < properties.getReplicationFactor()) {
                log.warn("Chunk {} of file {} is under-replicated ({} of {} healthy)",
                        chunk.getChunkIndex(), file.getId(), healthyCount,
                        properties.getReplicationFactor());
                anyDegraded = true;
                // A production system would pick a fresh node here and
                // copy a healthy replica's bytes onto it, then add a
                // new ChunkReplica entry. Left as an extension point -
                // see README "Self-healing re-replication".
            }
        }

        String newFileStatus = anyDegraded
                ? FileMetadata.FileStatus.DEGRADED.name()
                : FileMetadata.FileStatus.AVAILABLE.name();

        if (!newFileStatus.equals(file.getStatus())) {
            file.setStatus(newFileStatus);
            anyChange = true;
        }

        if (anyChange) {
            fileMetadataTable.putItem(file);
        }
    }
}
