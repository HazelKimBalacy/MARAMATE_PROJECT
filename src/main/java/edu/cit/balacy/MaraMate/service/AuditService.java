package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.model.AuditLog;
import edu.cit.balacy.MaraMate.repository.AuditLogRepository;
import edu.cit.balacy.MaraMate.repository.UserRepository;
import org.springframework.stereotype.Service;

/** Records administrator and organizer actions (FR-070). Joins the caller's transaction when there is one. */
@Service
public class AuditService {

	private final AuditLogRepository logs;
	private final UserRepository users;

	public AuditService(AuditLogRepository logs, UserRepository users) {
		this.logs = logs;
		this.users = users;
	}

	public void record(Long actorId, String action, String entityType, Long entityId, String details) {
		AuditLog entry = new AuditLog();
		entry.setActor(actorId == null ? null : users.getReferenceById(actorId));
		entry.setAction(action);
		entry.setEntityType(entityType);
		entry.setEntityId(entityId);
		entry.setDetails(details == null ? null : (details.length() > 500 ? details.substring(0, 500) : details));
		logs.save(entry);
	}
}
