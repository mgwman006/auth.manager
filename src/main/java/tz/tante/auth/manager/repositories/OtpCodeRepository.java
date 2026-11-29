package tz.tante.auth.manager.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tz.tante.auth.manager.models.entities.OtpCode;
import java.util.Optional;

@Repository
public interface OtpCodeRepository extends JpaRepository<OtpCode, Long>
{
  Optional<OtpCode> findOtpCodeByPhoneNumberOrderByIdDesc(String phoneNumber);
}

