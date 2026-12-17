package com.pharmashiled.pharmashiled.controller;
import com.pharmashiled.pharmashiled.dto.*;
import com.pharmashiled.pharmashiled.security.AppUserDetails;
import com.pharmashiled.pharmashiled.service.ExpertVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import java.util.Map;
@RestController
public class ExpertVerificationController {
 private final ExpertVerificationService service;
 public ExpertVerificationController(ExpertVerificationService service){this.service=service;}
 @PostMapping(value="/api/auth/expert-applications",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
 public Map<String,String> submit(@RequestParam String fullName,@RequestParam String email,@RequestParam String username,@RequestParam String password,@RequestParam String requestedRole,@RequestParam String designation,@RequestParam String institution,@RequestParam String qualificationDetails,@RequestParam boolean consent,@RequestParam("documents") List<MultipartFile> documents){return service.submit(fullName,email,username,password,requestedRole,designation,institution,qualificationDetails,consent,documents);}
 @GetMapping("/api/admin/verification-applications") public List<ExpertApplicationView> list(){return service.list();}
 @PostMapping("/api/admin/verification-applications/{id}/decision") public ExpertApplicationView decide(@PathVariable String id,@Valid @RequestBody VerificationDecisionRequest request,Authentication auth){return service.decide(id,request,((AppUserDetails)auth.getPrincipal()).getUser().getId());}
 @GetMapping("/api/admin/verification-applications/{applicationId}/documents/{documentId}") public ResponseEntity<byte[]> document(@PathVariable String applicationId,@PathVariable String documentId){var doc=service.getDocument(applicationId,documentId);return ResponseEntity.ok().contentType(MediaType.parseMediaType(doc.contentType())).header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(doc.filename()).build().toString()).header(HttpHeaders.CACHE_CONTROL,"no-store").header("X-Content-Type-Options","nosniff").body(doc.bytes());}
}
