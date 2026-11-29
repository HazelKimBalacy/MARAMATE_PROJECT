package edu.cit.balacy.MaraMate.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON reader/writer for the three external APIs (PayMongo, TMDB, Semaphore).
 * Objects become Map&lt;String,Object&gt;, arrays List&lt;Object&gt;, numbers Long or Double, plus String, Boolean, null.
 * Keeping this in plain Java avoids depending on a particular Jackson version for a few small payloads.
 */
public final class Json {

	private final String s;
	private int i;

	private Json(String s) {
		this.s = s;
	}

	public static Object parse(String text) {
		if (text == null) {
			throw new IllegalArgumentException("JSON text is null.");
		}
		Json p = new Json(text);
		p.ws();
		Object v = p.value();
		p.ws();
		if (p.i != p.s.length()) {
			throw p.error("Unexpected trailing characters");
		}
		return v;
	}

	/** Walks nested maps and lists: get(root, "data", "attributes", "payments", 0, "id"). Returns null if any step is missing. */
	@SuppressWarnings("unchecked")
	public static Object get(Object node, Object... path) {
		Object cur = node;
		for (Object step : path) {
			if (cur == null) {
				return null;
			}
			if (step instanceof Integer idx && cur instanceof List<?> list) {
				cur = idx >= 0 && idx < list.size() ? list.get(idx) : null;
			} else if (step instanceof String key && cur instanceof Map<?, ?> map) {
				cur = ((Map<String, Object>) map).get(key);
			} else {
				return null;
			}
		}
		return cur;
	}

	public static String str(Object node, Object... path) {
		Object v = get(node, path);
		return v == null ? null : String.valueOf(v);
	}

	public static Long lng(Object node, Object... path) {
		Object v = get(node, path);
		if (v instanceof Number n) {
			return n.longValue();
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	public static List<Object> list(Object node, Object... path) {
		Object v = get(node, path);
		return v instanceof List<?> l ? (List<Object>) l : List.of();
	}

	// ---------- writer ----------

	public static String write(Object value) {
		StringBuilder sb = new StringBuilder();
		write(sb, value);
		return sb.toString();
	}

	private static void write(StringBuilder sb, Object v) {
		if (v == null) {
			sb.append("null");
		} else if (v instanceof String str) {
			quote(sb, str);
		} else if (v instanceof Number || v instanceof Boolean) {
			sb.append(v);
		} else if (v instanceof Map<?, ?> map) {
			sb.append('{');
			boolean first = true;
			for (Map.Entry<?, ?> e : map.entrySet()) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				quote(sb, String.valueOf(e.getKey()));
				sb.append(':');
				write(sb, e.getValue());
			}
			sb.append('}');
		} else if (v instanceof Iterable<?> it) {
			sb.append('[');
			boolean first = true;
			for (Object o : it) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				write(sb, o);
			}
			sb.append(']');
		} else {
			quote(sb, String.valueOf(v));
		}
	}

	private static void quote(StringBuilder sb, String str) {
		sb.append('"');
		for (int k = 0; k < str.length(); k++) {
			char c = str.charAt(k);
			switch (c) {
				case '"' -> sb.append("\\\"");
				case '\\' -> sb.append("\\\\");
				case '\n' -> sb.append("\\n");
				case '\r' -> sb.append("\\r");
				case '\t' -> sb.append("\\t");
				default -> {
					if (c < 0x20) {
						sb.append(String.format("\\u%04x", (int) c));
					} else {
						sb.append(c);
					}
				}
			}
		}
		sb.append('"');
	}

	// ---------- parser ----------

	private void ws() {
		while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
			i++;
		}
	}

	private IllegalArgumentException error(String message) {
		return new IllegalArgumentException(message + " at position " + i + ".");
	}

	private Object value() {
		if (i >= s.length()) {
			throw error("Unexpected end of JSON");
		}
		char c = s.charAt(i);
		switch (c) {
			case '{':
				return object();
			case '[':
				return array();
			case '"':
				return string();
			case 't':
				return literal("true", Boolean.TRUE);
			case 'f':
				return literal("false", Boolean.FALSE);
			case 'n':
				return literal("null", null);
			default:
				if (c == '-' || (c >= '0' && c <= '9')) {
					return number();
				}
				throw error("Unexpected character '" + c + "'");
		}
	}

	private Object literal(String word, Object result) {
		if (!s.startsWith(word, i)) {
			throw error("Invalid literal");
		}
		i += word.length();
		return result;
	}

	private Map<String, Object> object() {
		Map<String, Object> map = new LinkedHashMap<>();
		i++; // {
		ws();
		if (i < s.length() && s.charAt(i) == '}') {
			i++;
			return map;
		}
		while (true) {
			ws();
			if (i >= s.length() || s.charAt(i) != '"') {
				throw error("Expected a property name");
			}
			String key = string();
			ws();
			if (i >= s.length() || s.charAt(i) != ':') {
				throw error("Expected ':'");
			}
			i++;
			ws();
			map.put(key, value());
			ws();
			if (i >= s.length()) {
				throw error("Unexpected end of JSON");
			}
			char c = s.charAt(i++);
			if (c == '}') {
				return map;
			}
			if (c != ',') {
				i--;
				throw error("Expected ',' or '}'");
			}
		}
	}

	private List<Object> array() {
		List<Object> list = new ArrayList<>();
		i++; // [
		ws();
		if (i < s.length() && s.charAt(i) == ']') {
			i++;
			return list;
		}
		while (true) {
			ws();
			list.add(value());
			ws();
			if (i >= s.length()) {
				throw error("Unexpected end of JSON");
			}
			char c = s.charAt(i++);
			if (c == ']') {
				return list;
			}
			if (c != ',') {
				i--;
				throw error("Expected ',' or ']'");
			}
		}
	}

	private String string() {
		StringBuilder sb = new StringBuilder();
		i++; // opening quote
		while (true) {
			if (i >= s.length()) {
				throw error("Unterminated string");
			}
			char c = s.charAt(i++);
			if (c == '"') {
				return sb.toString();
			}
			if (c != '\\') {
				sb.append(c);
				continue;
			}
			if (i >= s.length()) {
				throw error("Unterminated escape");
			}
			char e = s.charAt(i++);
			switch (e) {
				case '"' -> sb.append('"');
				case '\\' -> sb.append('\\');
				case '/' -> sb.append('/');
				case 'b' -> sb.append('\b');
				case 'f' -> sb.append('\f');
				case 'n' -> sb.append('\n');
				case 'r' -> sb.append('\r');
				case 't' -> sb.append('\t');
				case 'u' -> {
					if (i + 4 > s.length()) {
						throw error("Bad unicode escape");
					}
					try {
						sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
					} catch (NumberFormatException ex) {
						throw error("Bad unicode escape");
					}
					i += 4;
				}
				default -> throw error("Bad escape");
			}
		}
	}

	private Object number() {
		int start = i;
		if (s.charAt(i) == '-') {
			i++;
		}
		boolean fraction = false;
		while (i < s.length()) {
			char c = s.charAt(i);
			if (c >= '0' && c <= '9') {
				i++;
			} else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
				fraction = true;
				i++;
			} else {
				break;
			}
		}
		String text = s.substring(start, i);
		try {
			return fraction ? (Object) Double.valueOf(text) : (Object) Long.valueOf(text);
		} catch (NumberFormatException ex) {
			throw error("Bad number '" + text + "'");
		}
	}
}
