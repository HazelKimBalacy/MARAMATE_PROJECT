package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

	List<AuditLog> findTop500ByOrderByCreatedAtDesc();
}
