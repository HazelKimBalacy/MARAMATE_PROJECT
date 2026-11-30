package edu.cit.balacy.MaraMate.dto;

import edu.cit.balacy.MaraMate.model.AccountStatus;
import edu.cit.balacy.MaraMate.model.PaymentStatus;
import edu.cit.balacy.MaraMate.model.Role;
import edu.cit.balacy.MaraMate.model.SmsStatus;
import edu.cit.balacy.MaraMate.model.SmsType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

/** Administrator screens (FR-006, FR-067 to FR-070). */
public final class AdminDtos {

	private AdminDtos() {
	}

	public record AdminUserView(Long id, String fullName, String email, String mobileNumber, Role role,
								AccountStatus status, Instant createdAt) {
	}

	public record StaffRequest(
			@NotBlank(message = "Enter the staff member's full name.")
			@Size(max = 120, message = "Full name must be 120 characters or fewer.")
			String fullName,

			@NotBlank(message = "Enter an email address.")
			@Email(message = "Enter a valid email address, like name@example.com.")
			@Size(max = 160, message = "Email must be 160 characters or fewer.")
			String email,

			@NotBlank(message = "Enter a mobile number.")
			@Pattern(regexp = "^(09|\\+639)\\d{9}$", message = "Use a Philippine mobile number, like 09171234567.")
			String mobileNumber,

			@NotBlank(message = "Enter a temporary password.")
			@Size(min = 8, max = 72, message = "Password must be 8 to 72 characters.")
			String password
	) {
	}

	public record AdminPaymentView(Long id, String reference, String eventTitle, String guestName, BigDecimal amount,
								   String method, PaymentStatus status, boolean needsReview, Instant createdAt) {
	}

	public record SmsLogView(Long id, String recipient, SmsType type, SmsStatus status, int attempts, String message,
							 String error, Instant createdAt, Instant sentAt) {
	}

	public record AuditView(Long id, String actor, String action, String entityType, Long entityId, String details,
							Instant createdAt) {
	}
}
