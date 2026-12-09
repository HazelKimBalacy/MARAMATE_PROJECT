package edu.cit.balacy.MaraMate.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Hardening: one page of a list that can grow. page is 0-based. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages, boolean last) {

	public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
		return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
				page.getTotalElements(), page.getTotalPages(), page.isLast());
	}

	/** Pages a list that is already filtered and sorted in memory (small, bounded lists only). */
	public static <T> PageResponse<T> slice(List<T> all, int page, int size) {
		int from = (int) Math.min((long) page * size, all.size());
		int to = Math.min(from + size, all.size());
		int totalPages = all.isEmpty() ? 0 : (all.size() + size - 1) / size;
		return new PageResponse<>(List.copyOf(all.subList(from, to)), page, size, all.size(), totalPages,
				to >= all.size());
	}
}
