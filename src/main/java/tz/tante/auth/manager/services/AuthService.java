package tz.tante.auth.manager.services;

import lombok.AllArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import tz.tante.auth.manager.exceptions.AuthException;
import tz.tante.auth.manager.exceptions.ResourceExistException;
import tz.tante.auth.manager.exceptions.ResourceNotFoundException;
import tz.tante.auth.manager.exceptions.TanteException;
import tz.tante.auth.manager.models.dtos.requests.account.AccountAuthRequestDTO;
import tz.tante.auth.manager.models.dtos.requests.account.AccountCreateDto;
import tz.tante.auth.manager.models.dtos.responses.accounts.AccountDetailsDto;
import tz.tante.auth.manager.models.dtos.responses.accounts.AccountAuthResponseDTO;
import tz.tante.auth.manager.models.entities.Account;
import tz.tante.auth.manager.repositories.AccountRepository;
import tz.tante.auth.manager.utilities.JwtUtils;
import tz.tante.auth.manager.utilities.Utils;
import java.util.stream.Collectors;

@AllArgsConstructor
@Service
public class AuthService
{
  private final PasswordEncoder passwordEncoder;
  private final AccountRepository accountRepository;
  private final JwtUtils jwtUtils;
  private final AuthenticationManager authenticationManager;
  private final OtpService otpService;

  public AccountDetailsDto findAccountByPhoneNumber(String phoneNumber)
  {
    try
    {
      String normalizedPhoneNumber = Utils.normalizePhone(phoneNumber);
      Account account = accountRepository.findByPhoneNumber(normalizedPhoneNumber)
        .orElseThrow(() -> new ResourceNotFoundException("Account with phone number " + phoneNumber + " not found."));

      return new AccountDetailsDto(
        account.getId(),
        account.getPhoneNumber(),
        account.getEmail(),
        account.isEnabled(),
        account.isPhoneNumberVerified(),
        account.isEmailVerified()
      );
    }
    catch (Exception exception)
    {
      throw new TanteException(exception.getMessage());
    }
  }

  public AccountDetailsDto createAccount(AccountCreateDto request)
  {
    try
    {
      String normalizedPhoneNumber = Utils.normalizePhone(request.phoneNumber());
      if (accountRepository.existsByPhoneNumber(normalizedPhoneNumber))
      {
        throw new ResourceExistException("Account with phone number " + normalizedPhoneNumber + " already exists.");
      }

      String encodedPassword = passwordEncoder.encode(request.passWord());
      Account account = new Account(normalizedPhoneNumber, encodedPassword);
      accountRepository.save(account);
      otpService.sendOtp(account);

      return new AccountDetailsDto(
        account.getId(),
        account.getPhoneNumber(),
        account.getEmail(),
        account.isEnabled(),
        account.isPhoneNumberVerified(),
        account.isEmailVerified()
      );
    }
    catch (Exception exception)
    {
      throw new TanteException(exception.getMessage());
    }
  }

  // Silently does nothing when no account exists, so the response does not reveal registered numbers.
  public void requestPasswordReset(String phoneNumber)
  {
    String normalizedPhoneNumber = Utils.normalizePhone(phoneNumber);
    accountRepository.findByPhoneNumber(normalizedPhoneNumber)
      .ifPresent(account -> otpService.sendOtp(account));
  }

  // Not @Transactional: the OTP check commits its own failed-attempt counter.
  public void resetPassword(String phoneNumber, String code, String newPassword)
  {
    String normalizedPhoneNumber = Utils.normalizePhone(phoneNumber);
    Account account = accountRepository.findByPhoneNumber(normalizedPhoneNumber)
      .orElseThrow(() -> new TanteException("Invalid phone number or OTP code."));

    otpService.consumeOtp(account, code);

    account.setPasswordHash(passwordEncoder.encode(newPassword));
    // Completing the OTP proves control of the phone number.
    account.setPhoneNumberVerified(true);
    accountRepository.save(account);
  }

  public AccountAuthResponseDTO authenticate(AccountAuthRequestDTO request)
  {
    try
    {
      String normalizedPhoneNumber = Utils.normalizePhone(request.phoneNumber());
      Authentication authentication = authenticationManager
        .authenticate(new UsernamePasswordAuthenticationToken(normalizedPhoneNumber, request.passWord()));

      UserDetails userDetails = (UserDetails) authentication.getPrincipal();
      String token = jwtUtils.generateToken(
        userDetails.getUsername(),
        userDetails.getAuthorities()
          .stream()
          .map(GrantedAuthority::getAuthority)
          .collect(Collectors.toSet())
      );

      return new AccountAuthResponseDTO(
        userDetails.getUsername(),
        token
      );
    }
    catch (Exception exception)
    {
      throw new AuthException(exception.getMessage());
    }
  }
}
