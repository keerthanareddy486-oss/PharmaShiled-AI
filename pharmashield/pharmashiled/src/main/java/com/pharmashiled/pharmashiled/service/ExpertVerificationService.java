package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.dto.ExpertApplicationView;
import com.pharmashiled.pharmashiled.dto.VerificationDecisionRequest;
import com.pharmashiled.pharmashiled.entity.*;
import com.pharmashiled.pharmashiled.enums.*;
import com.pharmashiled.pharmashiled.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

@Service
public class ExpertVerificationService {
 private static final long MAX_SIZE=5L*1024*1024;
 private final AppUserRepository users; private final ExpertVerificationApplicationRepository applications; private final ExpertVerificationDocumentRepository documents; private final org.springframework.security.crypto.password.PasswordEncoder encoder; private final Path storage;
 public ExpertVerificationService(AppUserRepository users,ExpertVerificationApplicationRepository applications,ExpertVerificationDocumentRepository documents,org.springframework.security.crypto.password.PasswordEncoder encoder,@Value("${pharmashield.verification.storage-dir:${user.home}/.pharmashield/verification-documents}") String storage){this.users=users;this.applications=applications;this.documents=documents;this.encoder=encoder;this.storage=Paths.get(storage).toAbsolutePath().normalize();}
 @Transactional
 public Map<String,String> submit(String fullName,String email,String username,String password,String requestedRole,String designation,String institution,String qualificationDetails,boolean consent,List<MultipartFile> files){
  if(!consent) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Consent is required before submitting professional documents.");
  AppRole role; try{role=AppRole.valueOf(requestedRole);}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select Medical Expert or Researcher.");}
  if(role!=AppRole.MEDICAL_EXPERT&&role!=AppRole.RESEARCHER) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select Medical Expert or Researcher.");
  if(files==null||files.isEmpty()||files.size()>3)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Upload one to three PDF, PNG, or JPEG documents.");
  fullName=required(fullName,100,"Full name"); email=required(email,254,"Email").toLowerCase(Locale.ROOT); username=required(username,32,"Username").toLowerCase(Locale.ROOT); designation=required(designation,120,"Designation");institution=required(institution,180,"Institution");qualificationDetails=required(qualificationDetails,1000,"Qualification details");
  if(password==null||password.length()<12||password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must be at least 12 characters and at most 72 UTF-8 bytes.");
  if(users.existsByEmailIgnoreCase(email)||users.existsByUsernameIgnoreCase(username))throw new DuplicateAccountException();
  List<Path> written=new ArrayList<>();
  try {Files.createDirectories(storage); AppUser user=new AppUser(fullName,email,username,encoder.encode(password),AppRole.USER);user.submitForVerification();users.saveAndFlush(user); ExpertVerificationApplication app=applications.saveAndFlush(new ExpertVerificationApplication(user,role,designation,institution,qualificationDetails));
   for(MultipartFile file:files){byte[] bytes=validateFile(file);String key=UUID.randomUUID().toString();Path target=storage.resolve(key).normalize();if(!target.startsWith(storage))throw new IOException("Invalid storage path");Files.write(target,bytes,StandardOpenOption.CREATE_NEW);written.add(target);try{Files.setPosixFilePermissions(target,Set.of(java.nio.file.attribute.PosixFilePermission.OWNER_READ,java.nio.file.attribute.PosixFilePermission.OWNER_WRITE));}catch(UnsupportedOperationException ignored){} documents.save(new ExpertVerificationDocument(app,safeName(file.getOriginalFilename()),file.getContentType(),bytes.length,key));}
   return Map.of("status","PENDING_VERIFICATION","message","Your application is submitted and waiting for administrator verification.","redirectPath","/verification-pending.html");
  }catch(ResponseStatusException|DuplicateAccountException e){cleanup(written);throw e;}catch(IOException e){cleanup(written);throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Could not securely store verification documents.");}
 }
 @Transactional(readOnly=true) public List<ExpertApplicationView> list(){return applications.findAllByOrderByCreatedAtDesc().stream().map(a->ExpertApplicationView.from(a,documents.findByApplicationId(a.getId()))).toList();}
 @Transactional public ExpertApplicationView decide(String id,VerificationDecisionRequest request,String adminId){ExpertVerificationApplication app=applications.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Verification application not found."));boolean approve=request.decision().equals("APPROVED");String reason=request.rejectionReason()==null?"":request.rejectionReason().trim();if(!approve&&reason.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter a reason for rejection.");try{app.decide(approve,approve?null:reason,adminId);}catch(IllegalStateException e){throw new ResponseStatusException(HttpStatus.CONFLICT,e.getMessage());}if(approve)app.getUser().approveExpertRole(app.getRequestedRole());else app.getUser().rejectVerification();return ExpertApplicationView.from(app,documents.findByApplicationId(id));}
 @Transactional(readOnly=true) public StoredDocument getDocument(String appId,String documentId){var doc=documents.findByIdAndApplicationId(documentId,appId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Document not found."));Path path=storage.resolve(doc.getStorageKey()).normalize();if(!path.startsWith(storage))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Document not found.");try{return new StoredDocument(doc.getOriginalFilename(),doc.getContentType(),Files.readAllBytes(path));}catch(IOException e){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Stored document is unavailable.");}}
 private static byte[] validateFile(MultipartFile f){if(f==null||f.isEmpty()||f.getSize()>MAX_SIZE)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Each document must be between 1 byte and 5 MB.");try{byte[] b=f.getBytes();String type=f.getContentType()==null?"":f.getContentType().toLowerCase(Locale.ROOT);boolean pdf=type.equals("application/pdf")&&b.length>=5&&b[0]=='%'&&b[1]=='P'&&b[2]=='D'&&b[3]=='F'&&b[4]=='-';boolean png=type.equals("image/png")&&b.length>=8&&(b[0]&255)==137&&b[1]==80&&b[2]==78&&b[3]==71;boolean jpg=(type.equals("image/jpeg")||type.equals("image/jpg"))&&b.length>=3&&(b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255;if(!pdf&&!png&&!jpg)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Only valid PDF, PNG, or JPEG documents are accepted.");return b;}catch(IOException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Could not read uploaded document.");}}
 private static String required(String value,int max,String field){if(value==null||value.isBlank()||value.trim().length()>max)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,field+" is required and must be no longer than "+max+" characters.");return value.trim();}
 private static String safeName(String name){String n=name==null?"document":Paths.get(name).getFileName().toString().replaceAll("[^A-Za-z0-9._ -]","_");return n.length()>255?n.substring(0,255):n;}
 private static void cleanup(List<Path> paths){for(Path p:paths)try{Files.deleteIfExists(p);}catch(IOException ignored){}}
 public record StoredDocument(String filename,String contentType,byte[] bytes){}
}
