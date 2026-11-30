package com.example.course.support;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/**
 * 文件下载响应的统一构造。
 *
 * <p>抽出来是因为「导出成绩 / 下载模板 / 导出成绩单 / 导出 ICS」都要做同一件事：
 * 设 Content-Disposition（文件名按 UTF-8 编码，中文名不乱码）+ 指定 MIME。
 * 每处各写一遍很容易漏掉 filename 的字符集，浏览器就会把中文文件名截成一串问号。
 */
public final class FileResponses {

    private FileResponses() {
    }

    /** CSV 下载：文本已带 BOM 时 Excel 打开不乱码，这里只负责 MIME 与文件名 */
    public static ResponseEntity<byte[]> csv(String content, String filename) {
        return attachment(content.getBytes(StandardCharsets.UTF_8), filename,
                new MediaType("text", "csv", StandardCharsets.UTF_8));
    }

    public static ResponseEntity<byte[]> attachment(byte[] bytes, String filename, MediaType mediaType) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mediaType)
                .body(bytes);
    }
}
