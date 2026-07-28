package com.dfs.storage.dto;

import java.time.Instant;

public class FileSummaryResponse {
    private String fileId;
    private String originalName;
    private long sizeBytes;
    private String contentType;
    private int totalChunks;
    private String status;
    private Instant createdAt;

    public FileSummaryResponse(String fileId, String originalName, long sizeBytes,
                                String contentType, int totalChunks, String status,
                                Instant createdAt) {
        this.fileId = fileId;
        this.originalName = originalName;
        this.sizeBytes = sizeBytes;
        this.contentType = contentType;
        this.totalChunks = totalChunks;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getFileId() { return fileId; }
    public String getOriginalName() { return originalName; }
    public long getSizeBytes() { return sizeBytes; }
    public String getContentType() { return contentType; }
    public int getTotalChunks() { return totalChunks; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
