package com.dfs.storage.exception;

public class ChunkReconstructionException extends RuntimeException {
    public ChunkReconstructionException(String fileId, int chunkIndex) {
        super("Unable to read chunk " + chunkIndex + " for file " + fileId
                + " - all replicas are unreachable");
    }
}
