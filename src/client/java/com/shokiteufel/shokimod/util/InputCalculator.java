package com.shokiteufel.shokimod.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * The calculator behind UI & Visuals > Input Calculator: calculates what you type into a SkyBlock number sign (bid, Bazaar price, amount). Pure: no Minecraft types.
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, {@code SignCalculator}, {@code Calculator}). From there come the behavior (below the input, in green, is
 * "input = result" with thousands separator dots, an error is shown in red; when the sign is finished the result replaces the calculation; amounts are rounded to whole
 * numbers, prices to two decimal places) and the notation k, m, b for thousand, million, billion. The implementation is original work: a small parser with
 * precedence (power before multiplication/division before addition/subtraction, parentheses, one sign in front of a number), without functions and without constants; Skyblocker additionally knows sqrt, log, sin and more.
 *
 * <p>Characters: numbers (with a dot as the decimal point, never with a comma or underscore), {@code + - * / % ^}, parentheses, spaces between the parts; a {@code k}, {@code m},
 * {@code b} or {@code t} directly after a number (thousand, million, billion, trillion). Upper and lower case are the same.
 */
public final class InputCalculator {

    /** A line of a sign has room for this many characters */
    public static final int SIGN_LINE_LENGTH = 15;

    /** The result of a calculation: a number, or an error with text, or "nothing entered" (neither) */
    public record Result(boolean ok, double value, String error) {

        static Result of(double value) {
            return new Result(true, value, null);
        }

        static Result failed(String error) {
            return new Result(false, 0d, error);
        }

        /** Nothing was entered: no result and no error */
        public boolean isEmpty() {
            return !ok && error == null;
        }
    }

    private static final Result EMPTY = new Result(false, 0d, null);

    private InputCalculator() {
    }

    private static final class CalcException extends Exception {
        CalcException(String message) {
            super(message, null, false, false);
        }
    }

    /** Evaluates the input. Empty (or only spaces): {@link Result#isEmpty()}. An error has a short English text */
    public static Result evaluate(String input) {
        if (input == null || input.isBlank()) return EMPTY;
        Parser parser = new Parser(input);
        try {
            double value = parser.parseAll();
            if (Double.isNaN(value) || Double.isInfinite(value)) return Result.failed("Result is too large");
            return Result.of(value == 0d ? 0d : value);
        } catch (CalcException e) {
            return Result.failed(e.getMessage());
        }
    }

    /** The number with thousands commas and up to two decimal places: {@code 45,656,445,465}, {@code 1,500.5} */
    public static String format(double value) {
        DecimalFormat format = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
        return format.format(value == 0d ? 0d : value);
    }

    /** Is there a calculation (a character for an arithmetic operation or a parenthesis), and not just a number, even one with k, m, b? A minus at the front belongs to the number */
    public static boolean isExpression(String input) {
        if (input == null) return false;
        String text = input.trim();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '+' || c == '*' || c == '/' || c == '%' || c == '^' || c == '(' || c == ')') return true;
            if (c == '-' && i > 0) return true;
        }
        return false;
    }

    /**
     * What goes into the first line when the sign is finished: for a calculation its result (amount: whole number; price: up to two decimal places), otherwise what
     * was there - also in case of an error, a negative result or one that does not fit into a line ({@value #SIGN_LINE_LENGTH} characters). A number with k or m
     * stays as it is: Hypixel understands that itself.
     */
    public static String replacement(String input, boolean price) {
        if (input == null || !isExpression(input)) return input;
        Result result = evaluate(input);
        if (!result.ok() || result.value() < 0d) return input;
        String text = price
                ? new BigDecimal(result.value()).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                : Long.toString(Math.round(result.value()));
        return text.length() > SIGN_LINE_LENGTH ? input : text;
    }

    // ------------------------------------------------------------------ Parser

    private static final class Parser {
        private final String text;
        private int pos = 0;
        /** How many parentheses are currently open: a closing parenthesis in the middle of a calculation ("()") is an empty calculation, not a surplus parenthesis */
        private int depth = 0;

        Parser(String text) {
            this.text = text;
        }

        double parseAll() throws CalcException {
            double value = parseSum();
            skipSpaces();
            if (pos < text.length()) throw leftover(text.charAt(pos));
            return value;
        }

        /** Something else follows a complete calculation: one parenthesis too many, a wrong character, or a number without an operator in front of it */
        private CalcException leftover(char c) {
            if (c == ')') return new CalcException("Unbalanced parenthesis");
            if (c == ',' || c == '_') return new CalcException("Invalid number (use a dot for decimals, no separators)");
            if ((c >= '0' && c <= '9') || c == '.' || c == '(' || c == ' ') return new CalcException("Invalid equation");
            return new CalcException("Invalid character '" + c + "'");
        }

        private void skipSpaces() {
            while (pos < text.length() && text.charAt(pos) == ' ') pos++;
        }

        private boolean take(char c) {
            skipSpaces();
            if (pos < text.length() && text.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }

        /** Additive: sum and difference, from left to right */
        private double parseSum() throws CalcException {
            double value = parseProduct();
            while (true) {
                if (take('+')) value += parseProduct();
                else if (take('-')) value -= parseProduct();
                else return value;
            }
        }

        /** Multiplicative: times, divided, remainder, from left to right */
        private double parseProduct() throws CalcException {
            double value = parseSigned();
            while (true) {
                if (take('*')) {
                    value *= parseSigned();
                } else if (take('/')) {
                    double divisor = parseSigned();
                    if (divisor == 0d) throw new CalcException("Division by zero");
                    value /= divisor;
                } else if (take('%')) {
                    double divisor = parseSigned();
                    if (divisor == 0d) throw new CalcException("Division by zero");
                    value %= divisor;
                } else {
                    return value;
                }
            }
        }

        /** A sign in front of the power: {@code -2^2} is minus four */
        private double parseSigned() throws CalcException {
            if (take('-')) return -parseSigned();
            if (take('+')) return parseSigned();
            return parsePower();
        }

        /** Power: from right to left ({@code 2^3^2} is 2 to the 9th); the exponent may have a sign */
        private double parsePower() throws CalcException {
            double base = parseAtom();
            if (take('^')) return Math.pow(base, parseSigned());
            return base;
        }

        private double parseAtom() throws CalcException {
            skipSpaces();
            if (pos >= text.length()) throw new CalcException("Invalid equation");
            char c = text.charAt(pos);
            if (c == '(') {
                pos++;
                depth++;
                double value = parseSum();
                if (!take(')')) throw new CalcException("Unbalanced parenthesis");
                depth--;
                return value;
            }
            if ((c >= '0' && c <= '9') || c == '.') return parseNumber();
            if (c == ')') throw new CalcException(depth > 0 ? "Invalid equation" : "Unbalanced parenthesis");
            if (c == '*' || c == '/' || c == '%' || c == '^') throw new CalcException("Invalid equation");
            throw leftover(c);
        }

        private double parseNumber() throws CalcException {
            int start = pos;
            int dots = 0;
            while (pos < text.length() && ((text.charAt(pos) >= '0' && text.charAt(pos) <= '9') || text.charAt(pos) == '.')) {
                if (text.charAt(pos) == '.') dots++;
                pos++;
            }
            String digits = text.substring(start, pos);
            if (dots > 1 || digits.equals(".")) throw new CalcException("Invalid number");
            double value;
            try {
                value = Double.parseDouble(digits);
            } catch (NumberFormatException e) {
                throw new CalcException("Invalid number");
            }
            if (pos < text.length()) {
                double factor = switch (Character.toLowerCase(text.charAt(pos))) {
                    case 'k' -> 1e3;
                    case 'm' -> 1e6;
                    case 'b' -> 1e9;
                    case 't' -> 1e12;
                    default -> 0d;
                };
                if (factor != 0d) {
                    pos++;
                    value *= factor;
                }
            }
            return value;
        }
    }
}
