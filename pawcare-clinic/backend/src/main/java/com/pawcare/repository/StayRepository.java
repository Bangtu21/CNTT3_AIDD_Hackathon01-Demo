package com.pawcare.repository;

import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StayRepository extends JpaRepository<Stay, Long> {
  List<Stay> findAllByOrderByIdAsc();
  long countByCheckInDateAndKennelTypeAndStatus(LocalDate checkInDate, KennelType kennelType, StayStatus status);
  List<Stay> findByStatusAndCompletedDate(StayStatus status, LocalDate completedDate);
}
