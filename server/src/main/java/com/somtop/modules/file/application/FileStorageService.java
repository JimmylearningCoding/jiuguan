package com.somtop.modules.file.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {
    private static final Set<String> TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/gif");
    private final Path root;

    public FileStorageService(@Value("${somtop.upload.dir:./uploads}") String dir) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
        try { Files.createDirectories(root); } catch (IOException e) { throw new IllegalStateException("无法创建上传目录", e); }
    }

    public Map<String, Object> store(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "文件为空");
        if (file.getSize() > 5 * 1024 * 1024) throw new BusinessException(ErrorCode.BAD_REQUEST, "图片不能超过 5MB");
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!TYPES.contains(contentType)) throw new BusinessException(ErrorCode.BAD_REQUEST, "仅支持 PNG/JPEG/WebP/GIF");
        String original = file.getOriginalFilename() == null ? "image" : file.getOriginalFilename();
        String ext = original.contains(".") ? original.substring(original.lastIndexOf('.') + 1).toLowerCase() : "bin";
        if (!Set.of("png", "jpg", "jpeg", "webp", "gif").contains(ext)) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法文件扩展名");
        String date = LocalDate.now().toString();
        Path dir = root.resolve(date);
        try { Files.createDirectories(dir); } catch (IOException e) { throw new BusinessException(ErrorCode.SYSTEM_ERROR, "无法创建目录"); }
        String name = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path target = dir.resolve(name).normalize();
        if (!target.startsWith(root)) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法路径");
        try { file.transferTo(target); } catch (IOException e) { throw new BusinessException(ErrorCode.SYSTEM_ERROR, "保存失败"); }
        return Map.of("url", "/uploads/" + date + "/" + name, "filename", name, "size", file.getSize(), "contentType", contentType);
    }

    public Path root() { return root; }
}
