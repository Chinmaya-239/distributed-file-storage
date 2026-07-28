package com.dfs.storage.dto;

public class FileUploadResponse {
    private String fileId;
    private String originalName;
    private long sizeBytes;
    private int totalChunks;
    private String status;

    public FileUploadResponse(String fileId, String originalName, long sizeBytes,
                               int totalChunks, String status) {
        this.fileId = fileId;
        this.originalName = originalName;
        this.sizeBytes = sizeBytes;
        this.totalChunks = totalChunks;
        this.status = status;
    }

    public String getFileId() { return fileId; }
    public String getOriginalName() { return originalName; }
    public long getSizeBytes() { return sizeBytes; }
    public int getTotalChunks() { return totalChunks; }
    public String getStatus() { return status; }
}
