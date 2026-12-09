package com.somtop.modules.file.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.file.application.FileStorageService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {
    private final FileStorageService service;
    public FileController(FileStorageService service) { this.service = service; }

    @PostMapping
    @PreAuthorize("@perm.has('file:upload')")
    public ApiResult<Map<String, Object>> upload(@RequestPart("file") MultipartFile file) {
        return ApiResult.ok(service.store(file));
    }
}
