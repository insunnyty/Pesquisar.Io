package metasearch.util;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class JsonParser {
    private JsonParser() {
    }

    public static Object parse(String json) throws IOException {
        // A small strict parser keeps this Java 21 MVP free of third-party JSON dependencies.
        Parser parser = new Parser(json);
        Object value = parser.readValue();
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw parser.error("Conteúdo extra após o valor JSON");
        }
        return value;
    }

    public static String stringify(Object value) {
        StringBuilder json = new StringBuilder();
        appendValue(json, value);
        return json.toString();
    }

    private static void appendValue(StringBuilder json, Object value) {
        if (value == null) {
            json.append("null");
        } else if (value instanceof String text) {
            appendString(json, text);
        } else if (value instanceof Number || value instanceof Boolean) {
            json.append(value);
        } else if (value instanceof Map<?, ?> map) {
            json.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw new IllegalArgumentException("Chaves JSON precisam ser texto.");
                }
                if (!first) {
                    json.append(',');
                }
                appendString(json, key);
                json.append(':');
                appendValue(json, entry.getValue());
                first = false;
            }
            json.append('}');
        } else if (value instanceof Iterable<?> values) {
            json.append('[');
            boolean first = true;
            for (Object item : values) {
                if (!first) {
                    json.append(',');
                }
                appendValue(json, item);
                first = false;
            }
            json.append(']');
        } else {
            throw new IllegalArgumentException("Tipo não suportado para JSON: " + value.getClass().getName());
        }
    }

    private static void appendString(StringBuilder json, String text) {
        json.append('"');
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\b' -> json.append("\\b");
                case '\f' -> json.append("\\f");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (character < 0x20) {
                        json.append(String.format("\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
                }
            }
        }
        json.append('"');
    }

    private static final class Parser {
        private final String input;
        private int position;

        private Parser(String input) {
            this.input = input;
        }

        private Object readValue() throws IOException {
            skipWhitespace();
            if (isAtEnd()) {
                throw error("JSON vazio");
            }

            return switch (input.charAt(position)) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> readNumber();
            };
        }

        private Map<String, Object> readObject() throws IOException {
            expect('{');
            skipWhitespace();
            Map<String, Object> result = new LinkedHashMap<>();
            if (consume('}')) {
                return result;
            }

            while (true) {
                skipWhitespace();
                if (isAtEnd() || input.charAt(position) != '"') {
                    throw error("Esperada uma chave de objeto");
                }
                String key = readString();
                skipWhitespace();
                expect(':');
                if (result.containsKey(key)) {
                    throw error("Chave duplicada");
                }
                result.put(key, readValue());
                skipWhitespace();
                if (consume('}')) {
                    return result;
                }
                expect(',');
            }
        }

        private List<Object> readArray() throws IOException {
            expect('[');
            skipWhitespace();
            List<Object> result = new ArrayList<>();
            if (consume(']')) {
                return result;
            }

            while (true) {
                result.add(readValue());
                skipWhitespace();
                if (consume(']')) {
                    return result;
                }
                expect(',');
            }
        }

        private String readString() throws IOException {
            expect('"');
            StringBuilder result = new StringBuilder();
            while (!isAtEnd()) {
                char character = input.charAt(position++);
                if (character == '"') {
                    return result.toString();
                }
                if (character < 0x20) {
                    throw error("Caractere de controle em texto JSON");
                }
                if (character != '\\') {
                    result.append(character);
                    continue;
                }
                if (isAtEnd()) {
                    throw error("Escape incompleto");
                }

                char escaped = input.charAt(position++);
                switch (escaped) {
                    case '"', '\\', '/' -> result.append(escaped);
                    case 'b' -> result.append('\b');
                    case 'f' -> result.append('\f');
                    case 'n' -> result.append('\n');
                    case 'r' -> result.append('\r');
                    case 't' -> result.append('\t');
                    case 'u' -> result.append(readUnicodeEscape());
                    default -> throw error("Escape JSON inválido");
                }
            }
            throw error("Texto JSON não terminado");
        }

        private char readUnicodeEscape() throws IOException {
            if (position + 4 > input.length()) {
                throw error("Escape Unicode incompleto");
            }
            String digits = input.substring(position, position + 4);
            try {
                char decoded = (char) Integer.parseInt(digits, 16);
                position += 4;
                return decoded;
            } catch (NumberFormatException exception) {
                throw error("Escape Unicode inválido");
            }
        }

        private Object readNumber() throws IOException {
            int start = position;
            consume('-');
            if (consume('0')) {
                if (!isAtEnd() && Character.isDigit(input.charAt(position))) {
                    throw error("Número JSON inválido");
                }
            } else {
                readDigits();
            }
            if (consume('.')) {
                readDigits();
            }
            if (consume('e') || consume('E')) {
                if (!consume('+')) {
                    consume('-');
                }
                readDigits();
            }
            if (position == start) {
                throw error("Valor JSON inválido");
            }
            try {
                return Double.parseDouble(input.substring(start, position));
            } catch (NumberFormatException exception) {
                throw error("Número JSON inválido");
            }
        }

        private void readDigits() throws IOException {
            int start = position;
            while (!isAtEnd() && Character.isDigit(input.charAt(position))) {
                position++;
            }
            if (position == start) {
                throw error("Número JSON inválido");
            }
        }

        private Object readLiteral(String literal, Object value) throws IOException {
            if (!input.startsWith(literal, position)) {
                throw error("Valor JSON inválido");
            }
            position += literal.length();
            return value;
        }

        private void skipWhitespace() {
            while (!isAtEnd() && Character.isWhitespace(input.charAt(position))) {
                position++;
            }
        }

        private boolean consume(char expected) {
            if (!isAtEnd() && input.charAt(position) == expected) {
                position++;
                return true;
            }
            return false;
        }

        private void expect(char expected) throws IOException {
            if (!consume(expected)) {
                throw error("Esperado '" + expected + "'");
            }
        }

        private boolean isAtEnd() {
            return position >= input.length();
        }

        private IOException error(String message) {
            return new IOException(message + " na posição " + position + ".");
        }
    }
}
