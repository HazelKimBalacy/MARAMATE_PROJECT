package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Record of an administrator or organizer action: create, update, cancel, approve (FR-070). */
@Entity
@Table(name = "audit_logs", indexes = @Index(name = "idx_audit_created", columnList = "created_at"))
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne
	@JoinColumn(name = "actor_id")
	private User actor;

	@Column(nullable = false, length = 40)
	private String action;

	@Column(nullable = false, length = 40)
	private String entityType;

	private Long entityId;

	@Column(length = 500)
	private String details;

	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
}
