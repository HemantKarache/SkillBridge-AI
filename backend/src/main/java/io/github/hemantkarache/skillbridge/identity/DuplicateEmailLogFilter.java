package io.github.hemantkarache.skillbridge.identity;

import java.sql.SQLException;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.spi.FilterReply;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.LoggerFactory;
import org.slf4j.Marker;
import org.slf4j.helpers.MessageFormatter;
import org.springframework.stereotype.Component;

/** Hibernate reports a failed insert before the service can translate the exception. */
@Component
final class DuplicateEmailLogFilter extends TurboFilter {

	private static final String JDBC_ERRORS = "org.hibernate.orm.jdbc.error";

	@PostConstruct
	void install() {
		LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
		setContext(context);
		start();
		context.addTurboFilter(this);
	}

	@PreDestroy
	void remove() {
		((LoggerContext) getContext()).getTurboFilterList().remove(this);
		stop();
	}

	@Override
	public FilterReply decide(Marker marker, Logger logger, Level level, String message,
			Object[] arguments, Throwable cause) {
		if (!JDBC_ERRORS.equals(logger.getName())) {
			return FilterReply.NEUTRAL;
		}

		// Keep Hibernate's separate error code and SQL state. The detail contains the address.
		if (message != null && arguments != null && arguments.length != 0) {
			message = MessageFormatter.basicArrayFormat(message, arguments);
		}
		if (duplicateDetail(message)) {
			return FilterReply.DENY;
		}
		// At DEBUG Hibernate also attaches the original driver exception.
		if (cause instanceof SQLException sql && sql.getErrorCode() == 1062
				&& duplicateDetail(sql.getMessage())) {
			return FilterReply.DENY;
		}
		return FilterReply.NEUTRAL;
	}

	private static boolean duplicateDetail(String text) {
		return text != null && (text.startsWith("Duplicate entry ") || text.contains("@"))
				&& (text.endsWith("'accounts.uq_account_email'") || text.endsWith("'uq_account_email'"));
	}
}
