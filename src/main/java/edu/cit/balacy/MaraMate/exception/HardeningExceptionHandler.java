package edu.cit.balacy.MaraMate.exception;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

/**
 * Hardening: covers the error types that {@link ApiExceptionHandler} does not, in the same { "message": ... } shape.
 * None of these types is a parent of a type handled there, so the two advices never compete for one exception.
 * Anything still unhandled is turned into a plain 500 by {@link UnhandledExceptionResolver}.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HardeningExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(HardeningExceptionHandler.class);

	/** A database constraint (unique, not-null, foreign key) refused the write: report a conflict, never the SQL. */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<Map<String, Object>> handleConstraint(DataIntegrityViolationException ex) {
		log.warn("Database constraint violation: {}", ex.getMostSpecificCause().getMessage());
		return body(HttpStatus.CONFLICT, "That conflicts with existing data. Refresh the page and try again.");
	}

	/** Two requests changed the same row at once. */
	@ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
	public ResponseEntity<Map<String, Object>> handleLock(RuntimeException ex) {
		log.warn("Concurrent update refused: {}", ex.getMessage());
		return body(HttpStatus.CONFLICT, "Someone else changed this at the same time. Refresh the page and try again.");
	}

	/** Unknown /api path. */
	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<Map<String, Object>> handleNotFound(NoResourceFoundException ex) {
		return body(HttpStatus.NOT_FOUND, "That page or resource does not exist.");
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<Map<String, Object>> handleMethod(HttpRequestMethodNotSupportedException ex) {
		return body(HttpStatus.METHOD_NOT_ALLOWED, "That action is not supported here.");
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<Map<String, Object>> handleMediaType(HttpMediaTypeNotSupportedException ex) {
		return body(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send the request as JSON.");
	}

	@ExceptionHandler({MissingRequestHeaderException.class, ConstraintViolationException.class,
			HandlerMethodValidationException.class})
	public ResponseEntity<Map<String, Object>> handleBadInput(Exception ex) {
		return body(HttpStatus.BAD_REQUEST, "A value in the request is missing or not valid.");
	}

	private static ResponseEntity<Map<String, Object>> body(HttpStatus status, String message) {
		return ResponseEntity.status(status).body(Map.of("message", message));
	}
}
