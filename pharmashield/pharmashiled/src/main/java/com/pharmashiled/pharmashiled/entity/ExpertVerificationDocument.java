package com.pharmashiled.pharmashiled.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "expert_verification_documents")
public class ExpertVerificationDocument {
    @Id @Column(length=36, nullable=false, updatable=false) private String id=UUID.randomUUID().toString();
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="application_id", nullable=false) private ExpertVerificationApplication application;
    @Column(name="original_filename", nullable=false, length=255) private String originalFilename;
    @Column(name="content_type", nullable=false, length=80) private String contentType;
    @Column(name="size_bytes", nullable=false) private long sizeBytes;
    @Column(name="storage_key", nullable=false, unique=true, length=80) private String storageKey;
    protected ExpertVerificationDocument() {}
    public ExpertVerificationDocument(ExpertVerificationApplication app,String name,String type,long size,String key){application=app;originalFilename=name;contentType=type;sizeBytes=size;storageKey=key;}
    public String getId(){return id;} public ExpertVerificationApplication getApplication(){return application;} public String getOriginalFilename(){return originalFilename;} public String getContentType(){return contentType;} public long getSizeBytes(){return sizeBytes;} public String getStorageKey(){return storageKey;}
}
