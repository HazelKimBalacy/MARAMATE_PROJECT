package edu.cit.balacy.MaraMate.util;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Computes each film's start and end time and the marathon's running time (FR-018).
 * Film k starts when film k-1 ends plus film k-1's break. The break after the last film does not count.
 */
public final class Schedule {

	/** Minimal view of a film so the rule can be tested without the database. */
	public interface Slot {
		int runtimeMinutes();

		int breakMinutes();

		void setTimes(Instant start, Instant end);
	}

	public record Result(Instant endTime, int totalMinutes) {
	}

	private Schedule() {
	}

	public static Result compute(Instant eventStart, List<? extends Slot> filmsInPlayOrder) {
		Instant cursor = eventStart;
		Instant end = eventStart;
		for (int k = 0; k < filmsInPlayOrder.size(); k++) {
			Slot film = filmsInPlayOrder.get(k);
			Instant filmEnd = cursor.plus(Duration.ofMinutes(film.runtimeMinutes()));
			film.setTimes(cursor, filmEnd);
			end = filmEnd;
			cursor = filmEnd.plus(Duration.ofMinutes(film.breakMinutes()));
		}
		long minutes = Duration.between(eventStart, end).toMinutes();
		return new Result(end, (int) minutes);
	}
}
