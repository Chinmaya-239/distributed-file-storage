package com.dfs.storage.service;

import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.IOException;

/**
 * Thin wrapper around the AWS S3 SDK for chunk-level object operations.
 * Kept separate from FileStorageService so the orchestration logic
 * (chunking, replication, reassembly) never talks to the SDK directly -
 * this is what you'd swap out to point at a different object store.
 */
@Service
public class S3StorageService {

    private final S3Client s3Client;

    public S3StorageService(S3Client s3Client) {
        this.s3Client = s3Client;
    }

    public void putChunk(String bucket, String key, byte[] data) {
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .build(),
                RequestBody.fromBytes(data)
        );
    }

    public byte[] getChunk(String bucket, String key) {
        try (ResponseInputStream<GetObjectResponse> obj = s3Client.getObject(
                GetObjectRequest.builder().bucket(bucket).key(key).build())) {
            return obj.readAllBytes();
        } catch (NoSuchKeyException e) {
            throw new ChunkUnavailableException(bucket, key, e);
        } catch (IOException e) {
            throw new ChunkUnavailableException(bucket, key, e);
        }
    }

    public void deleteChunk(String bucket, String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (S3Exception ignored) {
            // best-effort delete; orphaned replicas can be swept by a
            // background reconciliation job in a production system
        }
    }

    public boolean exists(String bucket, String key) {
        try {
            s3Client.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }

    /** Raised when a chunk replica cannot be read from its node. */
    public static class ChunkUnavailableException extends RuntimeException {
        public ChunkUnavailableException(String bucket, String key, Throwable cause) {
            super("Chunk unavailable at bucket=" + bucket + " key=" + key, cause);
        }
    }
}
