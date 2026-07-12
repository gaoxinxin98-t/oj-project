package com.bite.common.file.service;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.ObjectId;
import com.bite.common.core.constants.CacheConstants;
import com.bite.common.core.constants.Constants;
import com.bite.common.core.enums.ResultCode;
import com.bite.common.core.utils.ThreadLocalUtil;
import com.bite.common.file.config.OSSProperties;
import com.bite.common.file.domain.OSSResult;
import com.bite.common.redis.service.RedisService;
import com.bite.common.security.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RefreshScope
public class OSSService {

    @Autowired
    private OSSProperties prop;

    @Autowired
    private RedisService redisService;

    @Value("${file.max-time}")
    private int maxTime;

    @Value("${file.test}")
    private boolean test;

    public OSSResult uploadFile(MultipartFile file) throws Exception {
        if (!test) {
            checkUploadCount();
        }
        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.contains(".")) {
            fileName = "upload.png";
        } else {
            fileName = fileName.toLowerCase();
        }
        String extName = fileName.substring(fileName.lastIndexOf(".") + 1);
        String key = buildKey(extName);
        Path targetPath = resolveTargetPath(key);
        Files.createDirectories(targetPath.getParent());

        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            log.error("Local upload file error", e);
            throw new ServiceException(ResultCode.FAILED_FILE_UPLOAD);
        }

        OSSResult ossResult = new OSSResult();
        ossResult.setSuccess(true);
        ossResult.setName(FileUtil.getName(key));
        log.info("Stored uploaded file locally at {}", targetPath);
        return ossResult;
    }

    private void checkUploadCount() {
        Long userId = ThreadLocalUtil.get(Constants.USER_ID, Long.class);
        Long times = redisService.getCacheMapValue(CacheConstants.USER_UPLOAD_TIMES_KEY, String.valueOf(userId), Long.class);
        if (times != null && times >= maxTime) {
            throw new ServiceException(ResultCode.FAILED_FILE_UPLOAD_TIME_LIMIT);
        }
        redisService.incrementHashValue(CacheConstants.USER_UPLOAD_TIMES_KEY, String.valueOf(userId), 1);
        if (times == null || times == 0) {
            long seconds = ChronoUnit.SECONDS.between(LocalDateTime.now(),
                    LocalDateTime.now().plusDays(1).withHour(0).withMinute(0).withSecond(0).withNano(0));
            redisService.expire(CacheConstants.USER_UPLOAD_TIMES_KEY, seconds, TimeUnit.SECONDS);
        }
    }

    private String buildKey(String fileType) {
        String prefix = prop.getPathPrefix();
        if (prefix == null) {
            prefix = "";
        }
        if (!prefix.isEmpty() && !prefix.endsWith("/")) {
            prefix = prefix + "/";
        }
        return prefix + ObjectId.next() + "." + fileType;
    }

    private Path resolveTargetPath(String key) {
        String baseDir = System.getProperty("java.io.tmpdir");
        return Path.of(baseDir, "bite-oj-uploads").resolve(key.replace("/", File.separator));
    }
}
