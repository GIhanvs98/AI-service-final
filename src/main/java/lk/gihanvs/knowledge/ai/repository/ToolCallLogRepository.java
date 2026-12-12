package lk.gihanvs.knowledge.ai.repository;

import lk.gihanvs.knowledge.ai.entity.ToolCallLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ToolCallLogRepository extends JpaRepository<ToolCallLog, UUID> {
    List<ToolCallLog> findTop20ByOrderByCreatedAtDesc();
}
