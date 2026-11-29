package tz.tante.auth.manager.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "otp_codes")
public class OtpCode extends BaseEntity
{
  // Normalized phone number the OTP was issued to.
  @Column(nullable = false, length = 20)
  private String phoneNumber;

  // SHA-256 hash of the OTP; the plain code is never persisted.
  @Column(nullable = false, length = 64)
  private String codeHash;

  @Column(nullable = false)
  private LocalDateTime expiresAt;

  @Column(nullable = false)
  private int failedAttempts = 0;

  @Column(nullable = false)
  private boolean used = false;

  public OtpCode(String phoneNumber, String codeHash, LocalDateTime expiresAt)
  {
    this.phoneNumber = phoneNumber;
    this.codeHash = codeHash;
    this.expiresAt = expiresAt;
  }
}

