package com.pharmashiled.pharmashiled.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record VerificationDecisionRequest(@NotBlank @Pattern(regexp="APPROVED|REJECTED") String decision,@Size(max=1000) String rejectionReason){}
