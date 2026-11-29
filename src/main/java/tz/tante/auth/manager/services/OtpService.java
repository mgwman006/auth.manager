package tz.tante.auth.manager.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.tante.auth.manager.clients.NotificationManagerClient;
import tz.tante.auth.manager.enums.NotificationType;
import tz.tante.auth.manager.exceptions.ResourceNotFoundException;
import tz.tante.auth.manager.exceptions.TanteException;
import tz.tante.auth.manager.models.dtos.requests.notifications.NotificationRequest;
import tz.tante.auth.manager.models.entities.Account;
import tz.tante.auth.manager.models.entities.OtpCode;
import tz.tante.auth.manager.repositories.AccountRepository;
import tz.tante.auth.manager.repositories.OtpCodeRepository;
import tz.tante.auth.manager.utilities.Utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;

@Service
public class OtpService
{
  private static final String REFERENCE_TYPE = "ACCOUNT_VERIFICATION";
  private static final SecureRandom RANDOM = new SecureRandom();

  private final AccountRepository accountRepository;
  private final OtpCodeRepository otpCodeRepository;
  private final NotificationManagerClient notificationManagerClient;
  private final long ttlMinutes;
  private final long resendCooldownSeconds;
  private final int maxAttempts;

  public OtpService(
    AccountRepository accountRepository,
    OtpCodeRepository otpCodeRepository,
    NotificationManagerClient notificationManagerClient,
    @Value("${tante.otp.ttl-minutes:5}") long ttlMinutes,
    @Value("${tante.otp.resend-cooldown-seconds:60}") long resendCooldownSeconds,
    @Value("${tante.otp.max-attempts:5}") int maxAttempts)
  {
    this.accountRepository = accountRepository;
    this.otpCodeRepository = otpCodeRepository;
    this.notificationManagerClient = notificationManagerClient;
    this.ttlMinutes = ttlMinutes;
    this.resendCooldownSeconds = resendCooldownSeconds;
    this.maxAttempts = maxAttempts;
  }

  @Transactional
  public void sendOtp(String phoneNumber)
  {
    String normalizedPhoneNumber = Utils.normalizePhone(phoneNumber);
    Account account = accountRepository.findByPhoneNumber(normalizedPhoneNumber)
    .orElseThrow(() -> new ResourceNotFoundException("Account with phone number " + normalizedPhoneNumber + " not found."));

    if (account.isPhoneNumberVerified())
    {
      throw new TanteException("Phone number is already verified.");
    }
    sendOtp(account);
  }

  public void sendOtp(Account account)
  {
    String normalizedPhoneNumber = Utils.normalizePhone(account.getPhoneNumber());
    LocalDateTime now = LocalDateTime.now();
    otpCodeRepository.findOtpCodeByPhoneNumberOrderByIdDesc(normalizedPhoneNumber)
      .filter(last -> last.getCreatedAt().plusSeconds(resendCooldownSeconds).isAfter(now))
      .ifPresent(last ->
      {
        throw new TanteException("Please wait " + resendCooldownSeconds + " seconds before requesting another OTP.");
      });

    String code = String.format("%06d", RANDOM.nextInt(1_000_000));
    otpCodeRepository.save(new OtpCode(normalizedPhoneNumber, hash(normalizedPhoneNumber, code), now.plusMinutes(ttlMinutes)));

    try
    {
      notificationManagerClient.createNotification(new NotificationRequest(
        "Phone verification",
        "Your Tante verification code is " + code + ". It expires in " + ttlMinutes + " minutes. Do not share this code.",
        NotificationType.OTP,
        normalizedPhoneNumber,
        null,
        REFERENCE_TYPE,
        String.valueOf(account.getId())
      ));
    }
    catch (Exception exception)
    {
      // Throwing rolls back the stored OTP so the user can retry.
      throw new TanteException("Unable to send OTP. Please try again. \nError: " + exception.getMessage());
    }
  }

  // noRollbackFor keeps the failed-attempt counter when an invalid code is submitted.
  @Transactional(noRollbackFor = TanteException.class)
  public void verifyOtp(String phoneNumber, String code)
  {
    String normalizedPhoneNumber = Utils.normalizePhone(phoneNumber);
    Account account = accountRepository.findByPhoneNumber(normalizedPhoneNumber)
    .orElseThrow(() -> new ResourceNotFoundException("Account with phone number " + normalizedPhoneNumber + " not found."));

    if (account.isPhoneNumberVerified())
    {
      throw new TanteException("Phone number is already verified.");
    }

    consumeOtp(account, code);

    account.setPhoneNumberVerified(true);
    accountRepository.save(account);
  }

  // Validates the code and marks it as used. Failed attempts are kept on rollback.
  @Transactional(noRollbackFor = TanteException.class)
  public void consumeOtp(Account account, String code)
  {
    String normalizedPhoneNumber = Utils.normalizePhone(account.getPhoneNumber());

    OtpCode otp = otpCodeRepository.findOtpCodeByPhoneNumberOrderByIdDesc(normalizedPhoneNumber)
      .orElseThrow(() -> new TanteException("No OTP has been requested for this phone number."));

    if (otp.isUsed())
    {
      throw new TanteException("OTP has already been used. Please request a new one.");
    }

    if (LocalDateTime.now().isAfter(otp.getExpiresAt()))
    {
      throw new TanteException("OTP has expired. Please request a new one.");
    }

    if (otp.getFailedAttempts() >= maxAttempts)
    {
      throw new TanteException("Too many failed attempts. Please request a new OTP.");
    }

    String expectedHash = otp.getCodeHash();
    String providedHash = hash(normalizedPhoneNumber, code);
    if (!MessageDigest.isEqual(expectedHash.getBytes(StandardCharsets.UTF_8), providedHash.getBytes(StandardCharsets.UTF_8)))
    {
      otp.setFailedAttempts(otp.getFailedAttempts() + 1);
      otpCodeRepository.save(otp);
      throw new TanteException("Invalid OTP code.");
    }

    otp.setUsed(true);
    otpCodeRepository.save(otp);
  }

  private String hash(String phoneNumber, String code)
  {
    try
    {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest((phoneNumber + ":" + code).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(bytes);
    }
    catch (NoSuchAlgorithmException exception)
    {
      throw new IllegalStateException("SHA-256 algorithm not available", exception);
    }
  }
}

