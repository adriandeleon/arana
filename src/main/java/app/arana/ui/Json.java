package app.arana.ui;

import com.fasterxml.jackson.databind.ObjectMapper;

final class Json {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private Json() {}

    /** Pretty-printed JSON; the text unchanged when it is not JSON (or holds {{variables}} outside strings). */
    static String pretty(String text) {
        try {
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(MAPPER.readTree(text));
        } catch (Exception e) {
            return text;
        }
    }
}
