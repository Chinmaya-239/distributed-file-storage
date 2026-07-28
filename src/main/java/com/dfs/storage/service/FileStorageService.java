package com.dfs.storage.service;

import com.dfs.storage.config.StorageProperties;
import com.dfs.storage.dto.FileSummaryResponse;
import com.dfs.storage.dto.FileUploadResponse;
import com.dfs.storage.exception.ChecksumMismatchException;
import com.dfs.storage.exception.ChunkReconstructionException;
import com.dfs.storage.exception.FileNotFoundException;
import com.dfs.storage.model.ChunkMetadata;
import com.dfs.storage.model.ChunkReplica;
import com.dfs.storage.model.FileMetadata;
import com.dfs.storage.util.ChecksumUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    private final StorageProperties properties;
    private final NodeSelector nodeSelector;
    private final S3StorageService s3StorageService;
    private final DynamoDbTable<FileMetadata> fileMetadataTable;

    public FileStorageService(StorageProperties properties,
                               NodeSelector nodeSelector,
                               S3StorageService s3StorageService,
                               DynamoDbTable<FileMetadata> fileMetadataTable) {
        this.properties = properties;
        this.nodeSelector = nodeSelector;
        this.s3StorageService = s3StorageService;
        this.fileMetadataTable = fileMetadataTable;
    }

    /**
     * Splits the incoming file into fixed-size chunks and writes each
     * chunk to `replicationFactor` distinct S3 buckets. The file, its
     * chunks, and each physical replica are all nested inside one
     * FileMetadata item and written to DynamoDB in a single putItem
     * call, so the file can later be reassembled and its health
     * audited.
     */
    public FileUploadResponse upload(MultipartFile file) throws IOException {
        long chunkSize = properties.getChunkSizeBytes();

        FileMetadata fileMetadata = new FileMetadata();
        fileMetadata.setOriginalName(file.getOriginalFilename());
        fileMetadata.setContentType(file.getContentType() == null
                ? "application/octet-stream" : file.getContentType());
        fileMetadata.setSizeBytes(file.getSize());
        fileMetadata.setStatus(FileMetadata.FileStatus.UPLOADING.name());

        ByteArrayOutputStream wholeFileDigestBuffer = new ByteArrayOutputStream();
        List<ChunkMetadata> chunkMetadataList = new ArrayList<>();

        try (InputStream in = file.getInputStream()) {
            byte[] buffer = new byte[(int) chunkSize];
            int chunkIndex = 0;
            int bytesRead;

            while ((bytesRead = readFully(in, buffer)) > 0) {
                byte[] chunkData = (bytesRead == buffer.length)
                        ? buffer.clone()
                        : java.util.Arrays.copyOf(buffer, bytesRead);

                wholeFileDigestBuffer.write(chunkData);

                ChunkMetadata chunkMetadata = writeChunkWithReplicas(
                        fileMetadata, chunkIndex, chunkData);
                chunkMetadataList.add(chunkMetadata);
                chunkIndex++;
            }
        }

        fileMetadata.setChunks(chunkMetadataList);
        fileMetadata.setTotalChunks(chunkMetadataList.size());
        fileMetadata.setChecksumSha256(ChecksumUtil.sha256(wholeFileDigestBuffer.toByteArray()));
        fileMetadata.setStatus(FileMetadata.FileStatus.AVAILABLE.name());

        fileMetadataTable.putItem(fileMetadata);

        log.info("Uploaded file {} ({} bytes) as {} chunks, replication factor {}",
                fileMetadata.getOriginalName(), fileMetadata.getSizeBytes(),
                fileMetadata.getTotalChunks(), properties.getReplicationFactor());

        return new FileUploadResponse(
                fileMetadata.getId(),
                fileMetadata.getOriginalName(),
                fileMetadata.getSizeBytes(),
                fileMetadata.getTotalChunks(),
                fileMetadata.getStatus());
    }

    private ChunkMetadata writeChunkWithReplicas(FileMetadata fileMetadata, int chunkIndex,
                                                  byte[] chunkData) {
        ChunkMetadata chunkMetadata = new ChunkMetadata();
        chunkMetadata.setChunkIndex(chunkIndex);
        chunkMetadata.setSizeBytes(chunkData.length);
        chunkMetadata.setChecksumSha256(ChecksumUtil.sha256(chunkData));

        String s3Key = "chunks/" + fileMetadata.getId() + "/" + chunkIndex;

        List<StorageProperties.StorageNode> targetNodes =
                nodeSelector.selectNodesForChunk(chunkIndex);

        List<ChunkReplica> replicas = new ArrayList<>();
        int successfulWrites = 0;

        for (StorageProperties.StorageNode node : targetNodes) {
            ChunkReplica replica = new ChunkReplica();
            replica.setNodeId(node.getId());
            replica.setBucket(node.getBucket());
            replica.setS3Key(s3Key);

            try {
                s3StorageService.putChunk(node.getBucket(), s3Key, chunkData);
                replica.setStatus(ChunkReplica.ReplicaStatus.HEALTHY.name());
                successfulWrites++;
            } catch (Exception e) {
                log.warn("Failed to write chunk {} of file {} to node {}",
                        chunkIndex, fileMetadata.getId(), node.getId(), e);
                replica.setStatus(ChunkReplica.ReplicaStatus.UNREACHABLE.name());
            }
            replicas.add(replica);
        }

        if (successfulWrites == 0) {
            throw new ChunkReconstructionException(fileMetadata.getId(), chunkIndex);
        }

        chunkMetadata.setReplicas(replicas);
        return chunkMetadata;
    }

    /**
     * Reassembles the full file by reading each chunk in order,
     * trying each replica node in preference order until one
     * succeeds. Verifies the whole-file checksum before returning.
     */
    public byte[] download(String fileId) throws IOException {
        FileMetadata fileMetadata = getMetadata(fileId);

        ByteArrayOutputStream out = new ByteArrayOutputStream();

        for (ChunkMetadata chunk : fileMetadata.getChunks()) {
            byte[] chunkData = readChunkFromAnyReplica(fileMetadata.getId(), chunk);
            String actualChecksum = ChecksumUtil.sha256(chunkData);
            if (!actualChecksum.equals(chunk.getChecksumSha256())) {
                throw new ChecksumMismatchException(
                        "chunk " + chunk.getChunkIndex() + " of file " + fileId);
            }
            out.write(chunkData);
        }

        byte[] fullFile = out.toByteArray();
        String fullChecksum = ChecksumUtil.sha256(fullFile);
        if (!fullChecksum.equals(fileMetadata.getChecksumSha256())) {
            throw new ChecksumMismatchException("reassembled file " + fileId);
        }

        return fullFile;
    }

    private byte[] readChunkFromAnyReplica(String fileId, ChunkMetadata chunk) {
        for (ChunkReplica replica : chunk.getReplicas()) {
            if (!ChunkReplica.ReplicaStatus.HEALTHY.name().equals(replica.getStatus())) {
                continue;
            }
            try {
                return s3StorageService.getChunk(replica.getBucket(), replica.getS3Key());
            } catch (Exception e) {
                log.warn("Replica on node {} unreachable for chunk {} of file {}, trying next replica",
                        replica.getNodeId(), chunk.getChunkIndex(), fileId);
            }
        }
        throw new ChunkReconstructionException(fileId, chunk.getChunkIndex());
    }

    public void delete(String fileId) {
        FileMetadata fileMetadata = getMetadata(fileId);

        for (ChunkMetadata chunk : fileMetadata.getChunks()) {
            for (ChunkReplica replica : chunk.getReplicas()) {
                s3StorageService.deleteChunk(replica.getBucket(), replica.getS3Key());
            }
        }
        fileMetadataTable.deleteItem(Key.builder().partitionValue(fileId).build());
    }

    public List<FileSummaryResponse> listFiles() {
        List<FileSummaryResponse> results = new ArrayList<>();
        fileMetadataTable.scan().items().forEach(f -> results.add(new FileSummaryResponse(
                f.getId(), f.getOriginalName(), f.getSizeBytes(),
                f.getContentType(), f.getTotalChunks(), f.getStatus(),
                f.getCreatedAt())));
        return results;
    }

    public FileMetadata getMetadata(String fileId) {
        FileMetadata fileMetadata = fileMetadataTable.getItem(
                Key.builder().partitionValue(fileId).build());
        if (fileMetadata == null) {
            throw new FileNotFoundException(fileId);
        }
        return fileMetadata;
    }

    /** Persists changes made to an already-loaded FileMetadata item
     * (e.g. status flips from the replica health check job). */
    public void save(FileMetadata fileMetadata) {
        fileMetadataTable.putItem(fileMetadata);
    }

    /** Reads up to buffer.length bytes, looping until the buffer is
     * full or the stream is exhausted (a single InputStream.read call
     * is not guaranteed to fill the buffer). */
    private int readFully(InputStream in, byte[] buffer) throws IOException {
        int totalRead = 0;
        while (totalRead < buffer.length) {
            int read = in.read(buffer, totalRead, buffer.length - totalRead);
            if (read == -1) break;
            totalRead += read;
        }
        return totalRead;
    }
}
