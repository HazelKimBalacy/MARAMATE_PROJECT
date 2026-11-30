package edu.cit.balacy.MaraMate.util;

/** CSV helpers for the organizer export (FR-065). Guards against spreadsheet formula injection. */
public final class Csv {

	private Csv() {
	}

	public static String cell(Object value) {
		if (value == null) {
			return "";
		}
		String text = String.valueOf(value);
		// A guest name such as "=HYPERLINK(...)" would run as a formula when the file is opened in Excel.
		if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
			text = "'" + text;
		}
		if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
			return "\"" + text.replace("\"", "\"\"") + "\"";
		}
		return text;
	}

	public static String row(Object... cells) {
		StringBuilder sb = new StringBuilder();
		for (int k = 0; k < cells.length; k++) {
			if (k > 0) {
				sb.append(',');
			}
			sb.append(cell(cells[k]));
		}
		return sb.append("\r\n").toString();
	}
}
