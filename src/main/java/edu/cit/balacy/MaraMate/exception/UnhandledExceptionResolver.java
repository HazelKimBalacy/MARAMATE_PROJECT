package edu.cit.balacy.MaraMate.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Hardening: the last safety net. Runs only after every @ExceptionHandler and Spring's own resolvers have passed on an
 * exception, so it catches true bugs (NullPointerException, IllegalStateException...). The full stack trace goes to the
 * server log; the client gets a plain 500 with a generic message and no internal details.
 */
@Component
public class UnhandledExceptionResolver implements HandlerExceptionResolver, Ordered {

	private static final Logger log = LoggerFactory.getLogger(UnhandledExceptionResolver.class);
	static final String MESSAGE = "Something went wrong on our side. Please try again in a moment.";

	@Override
	public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response, Object handler,
										 Exception ex) {
		// Let Spring Security turn these into its own 401/403 JSON answers.
		if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException || response.isCommitted()) {
			return null;
		}
		log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
		try {
			response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			response.setContentType("application/json");
			response.setCharacterEncoding("UTF-8");
			response.getOutputStream().write(("{\"message\":\"" + MESSAGE + "\"}").getBytes(StandardCharsets.UTF_8));
		} catch (IOException io) {
			log.warn("Could not write the error response: {}", io.getMessage());
		}
		return new ModelAndView();
	}

	@Override
	public int getOrder() {
		return Ordered.LOWEST_PRECEDENCE;
	}
}
