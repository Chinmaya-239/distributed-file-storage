package com.dfs.storage.controller;

import com.dfs.storage.dto.FileSummaryResponse;
import com.dfs.storage.dto.FileUploadResponse;
import com.dfs.storage.model.FileMetadata;
import com.dfs.storage.service.FileStorageService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FileUploadResponse> upload(@RequestParam("file") MultipartFile file)
            throws IOException {
        return ResponseEntity.ok(fileStorageService.upload(file));
    }

    @GetMapping("/{fileId}")
    public ResponseEntity<byte[]> download(@PathVariable String fileId) throws IOException {
        FileMetadata metadata = fileStorageService.getMetadata(fileId);
        byte[] data = fileStorageService.download(fileId);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(metadata.getContentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(metadata.getOriginalName())
                .build());

        return ResponseEntity.ok().headers(headers).body(data);
    }

    @GetMapping("/{fileId}/info")
    public ResponseEntity<FileMetadata> info(@PathVariable String fileId) {
        return ResponseEntity.ok(fileStorageService.getMetadata(fileId));
    }

    @GetMapping
    public ResponseEntity<List<FileSummaryResponse>> list() {
        return ResponseEntity.ok(fileStorageService.listFiles());
    }

    @DeleteMapping("/{fileId}")
    public ResponseEntity<Void> delete(@PathVariable String fileId) {
        fileStorageService.delete(fileId);
        return ResponseEntity.noContent().build();
    }
}
