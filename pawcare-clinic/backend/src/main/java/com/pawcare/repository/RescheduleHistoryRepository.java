package com.pawcare.repository;

import com.pawcare.model.RescheduleHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RescheduleHistoryRepository extends JpaRepository<RescheduleHistory, Long> {
  List<RescheduleHistory> findByStayIdOrderByIdAsc(Long stayId);
}
