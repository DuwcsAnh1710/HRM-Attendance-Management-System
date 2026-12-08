package com.example.hrms.features.report;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class ReportExportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);
    private final ReportExportService service;

    @GetMapping("/attendance/export")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    public ResponseEntity<byte[]> attendance(@RequestParam String month,
            @RequestParam(required = false) UUID departmentId, Principal principal) {
        var body = service.attendance(UUID.fromString(principal.getName()), month, departmentId);
        return download("attendance-" + month + ".csv", body);
    }

    @GetMapping("/leaves/export")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    public ResponseEntity<byte[]> leaves(@RequestParam int year,
            @RequestParam(required = false) UUID departmentId, Principal principal) {
        var body = service.leaves(UUID.fromString(principal.getName()), year, departmentId);
        return download("leaves-" + year + ".csv", body);
    }

    private ResponseEntity<byte[]> download(String filename, byte[] body) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }
}
