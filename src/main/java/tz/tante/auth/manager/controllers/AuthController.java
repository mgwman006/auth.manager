package tz.tante.auth.manager.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import tz.tante.auth.manager.models.dtos.common.ApiResponse;
import tz.tante.auth.manager.models.dtos.requests.account.AccountAuthRequestDTO;
import tz.tante.auth.manager.models.dtos.requests.account.AccountCreateDto;
import tz.tante.auth.manager.models.dtos.requests.account.ResetPasswordRequestDTO;
import tz.tante.auth.manager.models.dtos.responses.accounts.AccountDetailsDto;
import tz.tante.auth.manager.models.dtos.responses.accounts.AccountAuthResponseDTO;
import tz.tante.auth.manager.models.dtos.requests.otp.SendOtpRequestDTO;
import tz.tante.auth.manager.models.dtos.requests.otp.VerifyOtpRequestDTO;
import tz.tante.auth.manager.services.AuthService;
import tz.tante.auth.manager.services.OtpService;

@Validated
@AllArgsConstructor
@RestController
@RequestMapping("/v1/auth")
public class AuthController
{
  private final AuthService authService;
  private final OtpService otpService;

  @GetMapping("/account")
  public ResponseEntity<ApiResponse<AccountDetailsDto>> getAccountByPhoneNumber(
    @RequestParam
    @NotBlank(message = "Phone number is required")
    @Pattern(
      regexp = "^(\\+255|255|0)([678])\\d{8}$",
      message = "Invalid Tanzanian phone number"
    )
    String phoneNumber
  )
  {
    return ResponseEntity.ok(
      ApiResponse.success(
        authService.findAccountByPhoneNumber(phoneNumber),
        HttpStatus.OK.value()
      )
    );
  }

  @PostMapping("/account")
  public ResponseEntity<ApiResponse<AccountDetailsDto>> createAccount(
    @Valid @RequestBody AccountCreateDto accountCreateDto)
  {
    AccountDetailsDto accountDetailsDto = authService.createAccount(accountCreateDto);
    return ResponseEntity.status(HttpStatus.CREATED)
      .body(ApiResponse.success(accountDetailsDto, HttpStatus.CREATED.value()));
  }

  @PostMapping()
  public ResponseEntity<ApiResponse<AccountAuthResponseDTO>> authenticate(
    @Valid @RequestBody AccountAuthRequestDTO request)
  {
    AccountAuthResponseDTO response = authService.authenticate(request);
    return ResponseEntity.status(HttpStatus.OK)
      .body(ApiResponse.success(response, HttpStatus.OK.value()));
  }

  @PostMapping("/otp")
  public ResponseEntity<ApiResponse<Void>> sendOtp(
    @Valid @RequestBody SendOtpRequestDTO request)
  {
    otpService.sendOtp(request.phoneNumber());
    return ResponseEntity.ok(ApiResponse.success(null, HttpStatus.OK.value()));
  }

  @PostMapping("/otp/verify")
  public ResponseEntity<ApiResponse<Void>> verifyOtp(
    @Valid @RequestBody VerifyOtpRequestDTO request)
  {
    otpService.verifyOtp(request.phoneNumber(), request.code());
    return ResponseEntity.ok(ApiResponse.success(null, HttpStatus.OK.value()));
  }

  @PostMapping("/password/reset-request")
  public ResponseEntity<ApiResponse<Void>> requestPasswordReset(
    @Valid @RequestBody SendOtpRequestDTO request)
  {
    authService.requestPasswordReset(request.phoneNumber());
    return ResponseEntity.ok(ApiResponse.success(null, HttpStatus.OK.value()));
  }

  @PostMapping("/password/reset")
  public ResponseEntity<ApiResponse<Void>> resetPassword(
    @Valid @RequestBody ResetPasswordRequestDTO request)
  {
    authService.resetPassword(request.phoneNumber(), request.code(), request.newPassword());
    return ResponseEntity.ok(ApiResponse.success(null, HttpStatus.OK.value()));
  }
}
