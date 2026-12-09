package com.somtop.modules.identity.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.sms.SmsSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@ConditionalOnProperty(name = "somtop.sms.provider", havingValue = "aliyun")
public class AliyunSmsSender implements SmsSender {
    private static final String ENDPOINT = "https://dysmsapi.aliyuncs.com/";
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private final String accessKeyId;
    private final String accessKeySecret;
    private final String signName;
    private final String templateCode;
    private final String regionId;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newHttpClient();

    public AliyunSmsSender(@Value("${somtop.sms.aliyun.access-key-id:}") String accessKeyId,
                           @Value("${somtop.sms.aliyun.access-key-secret:}") String accessKeySecret,
                           @Value("${somtop.sms.aliyun.sign-name:}") String signName,
                           @Value("${somtop.sms.aliyun.template-code:}") String templateCode,
                           @Value("${somtop.sms.aliyun.region-id:cn-hangzhou}") String regionId,
                           ObjectMapper objectMapper) {
        this.accessKeyId = accessKeyId;
        this.accessKeySecret = accessKeySecret;
        this.signName = signName;
        this.templateCode = templateCode;
        this.regionId = regionId;
        this.objectMapper = objectMapper;
    }

    @Override
    public void send(String phone, String code) {
        if (isBlank(accessKeyId) || isBlank(accessKeySecret) || isBlank(signName) || isBlank(templateCode)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "阿里云短信配置不完整");
        }
        try {
            Map<String, String> params = new TreeMap<>();
            params.put("AccessKeyId", accessKeyId);
            params.put("Action", "SendSms");
            params.put("Format", "JSON");
            params.put("PhoneNumbers", phone);
            params.put("RegionId", regionId);
            params.put("SignName", signName);
            params.put("SignatureMethod", "HMAC-SHA1");
            params.put("SignatureNonce", UUID.randomUUID().toString());
            params.put("SignatureVersion", "1.0");
            params.put("TemplateCode", templateCode);
            params.put("TemplateParam", objectMapper.writeValueAsString(Map.of("code", code)));
            params.put("Timestamp", TS.format(Instant.now()));
            params.put("Version", "2017-05-25");
            String canonical = params.entrySet().stream()
                    .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                    .reduce((a, b) -> a + "&" + b).orElse("");
            String stringToSign = "GET&%2F&" + encode(canonical);
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec((accessKeySecret + "&").getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            String signature = Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
            String query = canonical + "&Signature=" + encode(signature);
            HttpRequest request = HttpRequest.newBuilder(URI.create(ENDPOINT + "?" + query)).GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode body = objectMapper.readTree(response.body());
            if (!"OK".equals(body.path("Code").asText())) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "短信发送失败：" + body.path("Message").asText("unknown"));
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "短信发送异常");
        }
    }

    private String encode(String value) {
        try { return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20").replace("*", "%2A").replace("%7E", "~"); }
        catch (Exception e) { return ""; }
    }

    private boolean isBlank(String s) { return s == null || s.isBlank(); }
}
