package org.Lyosha008.radlink;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MathExpression {
    private static final int MAX_EXPRESSION_LENGTH = 4096;
    private static final int MAX_NESTING_DEPTH = 128;
    private static final int MAX_SUMMATION_TERMS = 10_000;

    private MathExpression() {}

    public static double evaluate(String expression) {
        validateExpression(expression);
        if (requiresComplexParser(expression)) {
            Complex result = new ComplexParser(expression).parse();
            if (!Double.isFinite(result.real) || !Double.isFinite(result.imaginary)) {
                throw new IllegalArgumentException("Expression result is not finite.");
            }
            double realTolerance = Math.max(1.0, Math.abs(result.real)) * 1.0e-12;
            if (Math.abs(result.imaginary) > realTolerance) {
                throw new IllegalArgumentException("A complex result cannot be compared in calc; use real(), imag(), abs(), or arg().");
            }
            return result.real;
        }
        Parser parser = new Parser(expression);
        double result = parser.parseExpression();
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw parser.error("Unexpected character '" + parser.peek() + "'.");
        }
        if (!Double.isFinite(result)) {
            throw new IllegalArgumentException("Expression result is not finite.");
        }
        return result;
    }

    public static Object evaluateForStorage(String expression) {
        validateExpression(expression);
        if (!requiresComplexParser(expression)) return evaluate(expression);

        Complex result = new ComplexParser(expression).parse();
        double realTolerance = Math.max(1.0, Math.abs(result.real)) * 1.0e-12;
        if (Math.abs(result.imaginary) <= realTolerance) return result.real;
        return formatComplex(result);
    }

    private static void validateExpression(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("Expression is empty.");
        }
        if (expression.length() > MAX_EXPRESSION_LENGTH) {
            throw new IllegalArgumentException("Expression is too long.");
        }
    }

    private static boolean requiresComplexParser(String expression) {
        for (int index = 0; index < expression.length();) {
            char character = expression.charAt(index);
            if (character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z' || character == '_') {
                int start = index++;
                while (index < expression.length()) {
                    char next = expression.charAt(index);
                    if (!(next >= 'a' && next <= 'z' || next >= 'A' && next <= 'Z' || next >= '0' && next <= '9'
                        || next == '_' || isSubscriptDigit(next))) break;
                    index++;
                }
                String identifier = expression.substring(start, index);
                if (identifier.equalsIgnoreCase("i")) return true;
                int next = index;
                while (next < expression.length() && Character.isWhitespace(expression.charAt(next))) next++;
                if (next < expression.length() && expression.charAt(next) == '(') return true;
            } else {
                index++;
            }
        }
        return false;
    }

    private static String formatComplex(Complex value) {
        double realTolerance = Math.max(1.0, Math.abs(value.real)) * 1.0e-12;
        if (Math.abs(value.real) <= realTolerance) {
            return (value.imaginary < 0.0 ? "-" : "") + formatImaginaryCoefficient(value.imaginary) + "i";
        }
        return Double.toString(value.real) + (value.imaginary < 0.0 ? "-" : "+")
            + formatImaginaryCoefficient(value.imaginary) + "i";
    }

    private static String formatImaginaryCoefficient(double value) {
        double magnitude = Math.abs(value);
        return Math.abs(magnitude - 1.0) <= 1.0e-12 ? "" : Double.toString(magnitude);
    }

    private static String normalizeSubscriptDigits(String identifier) {
        StringBuilder normalized = new StringBuilder(identifier.length());
        for (int index = 0; index < identifier.length(); index++) {
            char character = identifier.charAt(index);
            normalized.append(isSubscriptDigit(character) ? (char) ('0' + character - '\u2080') : character);
        }
        return normalized.toString();
    }

    private static boolean isSubscriptDigit(char character) {
        return character >= '\u2080' && character <= '\u2089';
    }

    private static Double indexedLogBase(String name) {
        String suffix;
        if (name.startsWith("log_")) suffix = name.substring(4);
        else if (name.startsWith("log")) suffix = name.substring(3);
        else return null;
        if (suffix.isEmpty()) return null;
        try {
            double base = Double.parseDouble(suffix);
            return Double.isFinite(base) ? base : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static void validateLogBase(String name, double base) {
        if (!Double.isFinite(base) || base <= 0.0 || base == 1.0) {
            throw new IllegalArgumentException("Logarithm '" + name + "' requires a positive base other than 1.");
        }
    }

    private record Complex(double real, double imaginary) {
        private static final Complex ZERO = new Complex(0.0, 0.0);
        private static final Complex ONE = new Complex(1.0, 0.0);
        private static final Complex I = new Complex(0.0, 1.0);

        private Complex add(Complex other) {
            return new Complex(real + other.real, imaginary + other.imaginary);
        }

        private Complex subtract(Complex other) {
            return new Complex(real - other.real, imaginary - other.imaginary);
        }

        private Complex multiply(Complex other) {
            return new Complex(real * other.real - imaginary * other.imaginary,
                real * other.imaginary + imaginary * other.real);
        }

        private Complex divide(Complex other) {
            if (other.real == 0.0 && other.imaginary == 0.0) {
                throw new IllegalArgumentException("Division by zero.");
            }
            if (Math.abs(other.real) >= Math.abs(other.imaginary)) {
                double ratio = other.imaginary / other.real;
                double denominator = other.real + other.imaginary * ratio;
                return new Complex((real + imaginary * ratio) / denominator,
                    (imaginary - real * ratio) / denominator);
            }
            double ratio = other.real / other.imaginary;
            double denominator = other.imaginary + other.real * ratio;
            return new Complex((real * ratio + imaginary) / denominator,
                (imaginary * ratio - real) / denominator);
        }

        private Complex negate() {
            return new Complex(-real, -imaginary);
        }

        private Complex conjugate() {
            return new Complex(real, -imaginary);
        }

        private double magnitude() {
            return Math.hypot(real, imaginary);
        }

        private double argument() {
            return Math.atan2(imaginary == 0.0 ? 0.0 : imaginary, real);
        }

        private Complex exponential() {
            double scale = Math.exp(real);
            return new Complex(scale * Math.cos(imaginary), scale * Math.sin(imaginary));
        }

        private Complex logarithm() {
            if (real == 0.0 && imaginary == 0.0) {
                throw new IllegalArgumentException("The complex logarithm is undefined at zero.");
            }
            return new Complex(Math.log(magnitude()), argument());
        }

        private Complex squareRoot() {
            if (imaginary == 0.0) {
                return real >= 0.0
                    ? new Complex(Math.sqrt(real), 0.0)
                    : new Complex(0.0, Math.sqrt(-real));
            }
            double magnitude = magnitude();
            double realPart = Math.sqrt(Math.max(0.0, (magnitude + real) / 2.0));
            double imaginaryPart = Math.copySign(Math.sqrt(Math.max(0.0, (magnitude - real) / 2.0)), imaginary);
            return new Complex(realPart, imaginaryPart);
        }

        private Complex power(Complex exponent) {
            if (exponent.imaginary == 0.0 && exponent.real == Math.rint(exponent.real)
                && Math.abs(exponent.real) <= 10000.0) {
                int integerPower = (int) exponent.real;
                if (integerPower == 0) return ONE;
                if (integerPower < 0) return ONE.divide(power(new Complex(-integerPower, 0.0)));
                Complex result = ONE;
                Complex factor = this;
                int remaining = integerPower;
                while (remaining > 0) {
                    if ((remaining & 1) != 0) result = result.multiply(factor);
                    remaining >>>= 1;
                    if (remaining > 0) factor = factor.multiply(factor);
                }
                return result;
            }
            if (real == 0.0 && imaginary == 0.0) {
                if (exponent.imaginary == 0.0 && exponent.real > 0.0) return ZERO;
                throw new IllegalArgumentException("Zero cannot be raised to this complex power.");
            }
            return logarithm().multiply(exponent).exponential();
        }
    }

    private static final class ComplexParser {
        private final String input;
        private final Map<String, Complex> summationVariables = new HashMap<>();
        private int index;
        private int nestingDepth;
        private int summationWork;

        private ComplexParser(String input) {
            this.input = input;
        }

        private Complex parse() {
            Complex result = parseExpression();
            skipWhitespace();
            if (!isAtEnd()) throw error("Unexpected character '" + peek() + "'.");
            if (!Double.isFinite(result.real) || !Double.isFinite(result.imaginary)) {
                throw error("Expression result is not finite.");
            }
            return result;
        }

        private Complex parseExpression() {
            Complex value = parseTerm();
            while (true) {
                if (take('+')) value = value.add(parseTerm());
                else if (take('-')) value = value.subtract(parseTerm());
                else return value;
            }
        }

        private Complex parseTerm() {
            Complex value = parseUnary();
            while (true) {
                if (take('*')) value = value.multiply(parseUnary());
                else if (take('/')) {
                    Complex divisor = parseUnary();
                    if (divisor.real == 0.0 && divisor.imaginary == 0.0) throw error("Division by zero.");
                    value = value.divide(divisor);
                } else if (take('%')) {
                    Complex remainder = parseUnary();
                    if (value.imaginary != 0.0 || remainder.imaginary != 0.0) {
                        throw error("The remainder operator only accepts real values.");
                    }
                    if (remainder.real == 0.0) throw error("Division by zero.");
                    value = new Complex(value.real % remainder.real, 0.0);
                } else if (startsPrimary()) {
                    value = value.multiply(parseUnary());
                } else {
                    return value;
                }
            }
        }

        private Complex parseUnary() {
            boolean negative = false;
            while (true) {
                if (take('+')) continue;
                if (take('-')) negative = !negative;
                else break;
            }
            Complex value = parsePower();
            return negative ? value.negate() : value;
        }

        private Complex parsePower() {
            Complex value = parsePostfix();
            if (take('^')) {
                enterNesting();
                value = value.power(parseUnary());
                leaveNesting();
            }
            return value;
        }

        private Complex parsePostfix() {
            Complex value = parsePrimary();
            while (true) {
                if (takeDoubleFactorial()) value = realFunction("doublefactorial", List.of(value));
                else if (take('!')) value = realFunction("factorial", List.of(value));
                else return value;
            }
        }

        private Complex parsePrimary() {
            skipWhitespace();
            if (take('(')) {
                enterNesting();
                Complex value = parseExpression();
                require(')');
                leaveNesting();
                return value;
            }
            if (take('Σ')) return parseSummation();
            if (isDigit(peek()) || peek() == '.') return new Complex(parseNumber(), 0.0);
            if (isIdentifierStart(peek())) return parseIdentifier();
            throw error("Expected a number, constant, function, or parenthesized expression.");
        }

        private double parseNumber() {
            int start = index;
            boolean decimalPoint = false;
            while (!isAtEnd()) {
                char character = peek();
                if (isDigit(character)) index++;
                else if (character == '.' && !decimalPoint) {
                    decimalPoint = true;
                    index++;
                } else break;
            }
            if (index == start || input.substring(start, index).equals(".")) throw error("Invalid number.");
            if (peek() == 'e' || peek() == 'E') {
                index++;
                if (peek() == '+' || peek() == '-') index++;
                int exponentStart = index;
                while (isDigit(peek())) index++;
                if (index == exponentStart) throw error("Invalid exponent.");
            }
            try {
                return Double.parseDouble(input.substring(start, index));
            } catch (NumberFormatException exception) {
                throw error("Invalid number.");
            }
        }

        private Complex parseIdentifier() {
            int start = index;
            while (isIdentifierPart(peek())) index++;
            String name = normalizeSubscriptDigits(input.substring(start, index).toLowerCase(Locale.ROOT));
            if (indexedLogBase(name) != null && peek() == '.' && isDigit(peekNext())) {
                index++;
                while (isDigit(peek())) index++;
                name = input.substring(start, index).toLowerCase(Locale.ROOT);
            }
            Complex summationVariable = summationVariables.get(name);
            if (summationVariable != null) return summationVariable;
            if (name.equals("log_")) return parseLogWithExpressionBase();
            if (name.equals("sigma")) return parseSummation();
            skipWhitespace();
            if (!take('(')) {
                return switch (name) {
                    case "i" -> Complex.I;
                    case "pi", "π" -> new Complex(Math.PI, 0.0);
                    case "e" -> new Complex(Math.E, 0.0);
                    case "tau", "τ" -> new Complex(Math.PI * 2.0, 0.0);
                    case "phi", "φ" -> new Complex((1.0 + Math.sqrt(5.0)) / 2.0, 0.0);
                    default -> throw error("Unknown constant '" + name + "'.");
                };
            }

            enterNesting();
            List<Complex> arguments = new ArrayList<>();
            if (!take(')')) {
                do {
                    arguments.add(parseExpression());
                } while (take(','));
                require(')');
            }
            leaveNesting();
            return applyFunction(name, arguments);
        }

        private Complex parseSummation() {
            require('(');
            enterNesting();
            if (!isIdentifierStart(peek())) throw error("Summation requires an index variable.");
            int variableStart = index;
            while (isIdentifierPart(peek())) index++;
            String variable = normalizeSubscriptDigits(input.substring(variableStart, index).toLowerCase(Locale.ROOT));
            require('=');
            int lower = summationBound(parseExpression(), variable);
            require(',');
            int upper = summationBound(parseExpression(), variable);
            require(',');
            long terms = upper >= lower ? (long) upper - lower + 1L : 0L;
            if (terms > MAX_SUMMATION_TERMS) {
                throw error("Summation is limited to " + MAX_SUMMATION_TERMS + " terms.");
            }

            int bodyStart = index;
            int bodyEnd = bodyStart;
            boolean hadPrevious = summationVariables.containsKey(variable);
            Complex previous = summationVariables.get(variable);
            Complex total = Complex.ZERO;
            try {
                long evaluations = Math.max(terms, 1L);
                for (long offset = 0; offset < evaluations; offset++) {
                    if (++summationWork > MAX_SUMMATION_TERMS) {
                        throw error("Total summation work is limited to " + MAX_SUMMATION_TERMS + " terms.");
                    }
                    long current = terms == 0 ? lower : (long) lower + offset;
                    summationVariables.put(variable, new Complex(current, 0.0));
                    index = bodyStart;
                    Complex term = parseExpression();
                    bodyEnd = index;
                    if (terms > 0) total = total.add(term);
                }
            } finally {
                if (hadPrevious) summationVariables.put(variable, previous);
                else summationVariables.remove(variable);
            }
            index = bodyEnd;
            require(')');
            leaveNesting();
            return total;
        }

        private int summationBound(Complex value, String variable) {
            if (value.imaginary != 0.0 || !Double.isFinite(value.real) || value.real != Math.rint(value.real)
                || value.real < Integer.MIN_VALUE || value.real > Integer.MAX_VALUE) {
                throw error("Summation bounds must be 32-bit integers (index '" + variable + "').");
            }
            return (int) value.real;
        }

        private Complex applyFunction(String name, List<Complex> arguments) {
            if (name.equals("real") || name.equals("re")) return new Complex(argument(name, arguments, 1).real, 0.0);
            if (name.equals("imag") || name.equals("im")) return new Complex(argument(name, arguments, 1).imaginary, 0.0);
            if (name.equals("abs") || name.equals("magnitude")) return new Complex(argument(name, arguments, 1).magnitude(), 0.0);
            if (name.equals("arg") || name.equals("phase")) return new Complex(argument(name, arguments, 1).argument(), 0.0);
            if (name.equals("conj") || name.equals("conjugate")) return argument(name, arguments, 1).conjugate();

            Double indexedBase = indexedLogBase(name);
            if (indexedBase != null) {
                requireArgumentCount(name, arguments, 1);
                validateLogBase(name, indexedBase);
                Complex value = arguments.get(0);
                if (value.imaginary == 0.0 && value.real > 0.0) return realFunction(name, arguments);
                return value.logarithm().divide(new Complex(Math.log(indexedBase), 0.0));
            }

            if (arguments.stream().allMatch(value -> value.imaginary == 0.0)
                && hasStableRealDomain(name, arguments)) {
                return realFunction(name, arguments);
            }

            if (arguments.stream().allMatch(value -> value.imaginary == 0.0)
                && !isComplexFunction(name)) {
                return realFunction(name, arguments);
            }

            return switch (name) {
                case "sqrt" -> argument(name, arguments, 1).squareRoot();
                case "cbrt" -> arguments.get(0).imaginary == 0.0
                    ? realFunction(name, arguments)
                    : arguments.get(0).power(new Complex(1.0 / 3.0, 0.0));
                case "root", "nroot", "nthroot" -> root(name, arguments);
                case "square", "sqr" -> argument(name, arguments, 1).power(new Complex(2.0, 0.0));
                case "cube" -> argument(name, arguments, 1).power(new Complex(3.0, 0.0));
                case "pow" -> argument(name, arguments, 2).power(arguments.get(0));
                case "sin" -> sine(argument(name, arguments, 1));
                case "cos" -> cosine(argument(name, arguments, 1));
                case "tan", "tg" -> sine(argument(name, arguments, 1)).divide(cosine(arguments.get(0)));
                case "cot", "cotan", "cotg", "cotangent", "ctg" -> cosine(argument(name, arguments, 1)).divide(sine(arguments.get(0)));
                case "sec" -> Complex.ONE.divide(cosine(argument(name, arguments, 1)));
                case "csc", "cosec" -> Complex.ONE.divide(sine(argument(name, arguments, 1)));
                case "sinh" -> hyperbolicSine(argument(name, arguments, 1));
                case "cosh" -> hyperbolicCosine(argument(name, arguments, 1));
                case "tanh" -> hyperbolicSine(argument(name, arguments, 1)).divide(hyperbolicCosine(arguments.get(0)));
                case "coth" -> hyperbolicCosine(argument(name, arguments, 1)).divide(hyperbolicSine(arguments.get(0)));
                case "sech" -> Complex.ONE.divide(hyperbolicCosine(argument(name, arguments, 1)));
                case "csch" -> Complex.ONE.divide(hyperbolicSine(argument(name, arguments, 1)));
                case "exp" -> argument(name, arguments, 1).exponential();
                case "expm1" -> argument(name, arguments, 1).exponential().subtract(Complex.ONE);
                case "ln" -> argument(name, arguments, 1).logarithm();
                case "log1p" -> argument(name, arguments, 1).add(Complex.ONE).logarithm();
                case "log", "log10" -> logarithm(name, arguments, 10.0);
                case "log2" -> logarithm(name, arguments, 2.0);
                default -> throw error("Function '" + name + "' only supports real arguments.");
            };
        }

        private boolean hasStableRealDomain(String name, List<Complex> arguments) {
            return switch (name) {
                case "exp", "expm1" -> arguments.size() == 1;
                case "ln" -> arguments.size() == 1 && arguments.get(0).real > 0.0;
                case "log1p" -> arguments.size() == 1 && arguments.get(0).real > -1.0;
                case "log" -> arguments.size() == 1 && arguments.get(0).real > 0.0
                    || arguments.size() == 2 && arguments.get(0).real > 0.0
                        && arguments.get(1).real > 0.0 && arguments.get(1).real != 1.0;
                case "log10", "log2" -> arguments.size() == 1 && arguments.get(0).real > 0.0;
                default -> false;
            };
        }

        private boolean isComplexFunction(String name) {
            return switch (name) {
                case "sqrt", "cbrt", "root", "nroot", "nthroot", "square", "sqr", "cube", "pow",
                     "sin", "cos", "tan", "tg", "cot", "cotan", "cotg", "cotangent", "ctg", "sec", "csc", "cosec",
                     "sinh", "cosh", "tanh", "coth", "sech", "csch", "exp", "expm1", "ln", "log1p", "log", "log10", "log2" -> true;
                default -> false;
            };
        }

        private Complex root(String name, List<Complex> arguments) {
            if (arguments.size() == 1) return argument(name, arguments, 1).squareRoot();
            requireArgumentCount(name, arguments, 2);
            if (arguments.get(0).imaginary == 0.0 && arguments.get(1).imaginary == 0.0) {
                return realFunction(name, arguments);
            }
            double degree = realArgument(arguments.get(1), name);
            if (!Double.isFinite(degree) || degree <= 0.0 || degree != Math.rint(degree) || degree > 1000.0) {
                throw error("Root degree must be a positive integer no greater than 1000.");
            }
            return arguments.get(0).power(new Complex(1.0 / degree, 0.0));
        }

        private Complex logarithm(String name, List<Complex> arguments, double base) {
            if (name.equals("log") && arguments.size() == 2) {
                Complex logarithmBase = arguments.get(1);
                if (logarithmBase.real == 1.0 && logarithmBase.imaginary == 0.0) {
                    throw error("Logarithm base must not be 1.");
                }
                return arguments.get(0).logarithm().divide(arguments.get(1).logarithm());
            }
            requireArgumentCount(name, arguments, 1);
            validateLogBase(name, base);
            return arguments.get(0).logarithm().divide(new Complex(Math.log(base), 0.0));
        }

        private Complex parseLogWithExpressionBase() {
            require('(');
            enterNesting();
            Complex base = parseExpression();
            require(')');
            leaveNesting();
            double realBase = realArgument(base, "log base");
            validateLogBase("log_", realBase);
            require('(');
            enterNesting();
            Complex value = parseExpression();
            require(')');
            leaveNesting();
            if (value.imaginary == 0.0 && value.real > 0.0) {
                return new Complex(Math.log(value.real) / Math.log(realBase), 0.0);
            }
            return value.logarithm().divide(new Complex(Math.log(realBase), 0.0));
        }

        private Complex sine(Complex value) {
            return new Complex(Math.sin(value.real) * Math.cosh(value.imaginary),
                Math.cos(value.real) * Math.sinh(value.imaginary));
        }

        private Complex cosine(Complex value) {
            return new Complex(Math.cos(value.real) * Math.cosh(value.imaginary),
                -Math.sin(value.real) * Math.sinh(value.imaginary));
        }

        private Complex hyperbolicSine(Complex value) {
            return new Complex(Math.sinh(value.real) * Math.cos(value.imaginary),
                Math.cosh(value.real) * Math.sin(value.imaginary));
        }

        private Complex hyperbolicCosine(Complex value) {
            return new Complex(Math.cosh(value.real) * Math.cos(value.imaginary),
                Math.sinh(value.real) * Math.sin(value.imaginary));
        }

        private Complex realFunction(String name, List<Complex> arguments) {
            List<Double> realArguments = new ArrayList<>(arguments.size());
            for (Complex argument : arguments) realArguments.add(realArgument(argument, name));
            return new Complex(new Parser(input).applyFunction(name, realArguments), 0.0);
        }

        private Complex argument(String name, List<Complex> arguments, int count) {
            requireArgumentCount(name, arguments, count);
            return arguments.get(0);
        }

        private double realArgument(Complex value, String function) {
            if (value.imaginary != 0.0) throw error("Function '" + function + "' requires a real argument.");
            return value.real;
        }

        private void requireArgumentCount(String name, List<Complex> arguments, int expected) {
            if (arguments.size() != expected) throw error("Function '" + name + "' expects " + expected + " argument(s).");
        }

        private boolean startsPrimary() {
            skipWhitespace();
            char character = peek();
            return isDigit(character) || character == '.' || character == '(' || isIdentifierStart(character);
        }

        private boolean takeDoubleFactorial() {
            skipWhitespace();
            if (index + 1 < input.length() && input.charAt(index) == '!' && input.charAt(index + 1) == '!') {
                index += 2;
                return true;
            }
            return false;
        }

        private boolean take(char expected) {
            skipWhitespace();
            if (peek() != expected) return false;
            index++;
            return true;
        }

        private void require(char expected) {
            if (!take(expected)) throw error("Expected '" + expected + "'.");
        }

        private void enterNesting() {
            if (++nestingDepth > MAX_NESTING_DEPTH) throw error("Expression nesting is too deep.");
        }

        private void leaveNesting() {
            nestingDepth--;
        }

        private void skipWhitespace() {
            while (!isAtEnd() && Character.isWhitespace(peek())) index++;
        }

        private boolean isAtEnd() {
            return index >= input.length();
        }

        private char peekNext() {
            return index + 1 >= input.length() ? '\0' : input.charAt(index + 1);
        }

        private char peek() {
            return isAtEnd() ? '\0' : input.charAt(index);
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " At position " + index + " in '" + input + "'.");
        }

        private static boolean isDigit(char character) {
            return character >= '0' && character <= '9';
        }

        private static boolean isIdentifierStart(char character) {
            return character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z'
                || character == '_' || character == 'π' || character == 'τ' || character == 'φ';
        }

        private static boolean isIdentifierPart(char character) {
            return isIdentifierStart(character) || isDigit(character) || isSubscriptDigit(character);
        }
    }

    private static final class Parser {
        private final String input;
        private final Map<String, Double> summationVariables = new HashMap<>();
        private int index;
        private int nestingDepth;
        private int summationWork;

        private Parser(String input) {
            this.input = input;
        }

        private double parseExpression() {
            double value = parseTerm();
            while (true) {
                if (take('+')) value += parseTerm();
                else if (take('-')) value -= parseTerm();
                else return value;
            }
        }

        private double parseTerm() {
            double value = parseUnary();
            while (true) {
                if (take('*')) value *= parseUnary();
                else if (take('/')) value /= parseUnary();
                else if (take('%')) value %= parseUnary();
                else return value;
            }
        }

        private double parseUnary() {
            boolean negative = false;
            while (true) {
                if (take('+')) continue;
                if (take('-')) negative = !negative;
                else break;
            }
            double value = parsePower();
            return negative ? -value : value;
        }

        private double parsePower() {
            double value = parsePostfix();
            if (take('^')) {
                enterNesting();
                value = Math.pow(value, parseUnary());
                leaveNesting();
            }
            return value;
        }

        private double parsePostfix() {
            double value = parsePrimary();
            while (true) {
                if (takeDoubleFactorial()) value = doubleFactorial(value);
                else if (take('!')) value = factorial(value);
                else return value;
            }
        }

        private double parsePrimary() {
            skipWhitespace();
            if (take('(')) {
                enterNesting();
                double value = parseExpression();
                require(')');
                leaveNesting();
                return value;
            }

            if (take('Σ')) return parseSummation();

            if (isDigit(peek()) || peek() == '.') return parseNumber();
            if (isIdentifierStart(peek()) || peek() == 'π' || peek() == 'τ' || peek() == 'φ') return parseIdentifier();
            throw error("Expected a number, constant, function, or parenthesized expression.");
        }

        private double parseNumber() {
            int start = index;
            boolean decimalPoint = false;
            while (!isAtEnd()) {
                char character = peek();
                if (isDigit(character)) {
                    index++;
                } else if (character == '.' && !decimalPoint) {
                    decimalPoint = true;
                    index++;
                } else {
                    break;
                }
            }
            if (index == start || input.substring(start, index).equals(".")) {
                throw error("Invalid number.");
            }
            if (peek() == 'e' || peek() == 'E') {
                index++;
                if (peek() == '+' || peek() == '-') index++;
                int exponentStart = index;
                while (isDigit(peek())) index++;
                if (index == exponentStart) throw error("Invalid exponent.");
            }
            try {
                return Double.parseDouble(input.substring(start, index));
            } catch (NumberFormatException exception) {
                throw error("Invalid number.");
            }
        }

        private double parseIdentifier() {
            int start = index;
            while (isIdentifierPart(peek())) index++;
            if (start == index && !isAtEnd()) index++;
            String name = normalizeSubscriptDigits(input.substring(start, index).toLowerCase(Locale.ROOT));
            if (indexedLogBase(name) != null && peek() == '.' && isDigit(peekNext())) {
                index++;
                while (isDigit(peek())) index++;
                name = input.substring(start, index).toLowerCase(Locale.ROOT);
            }
            Double summationVariable = summationVariables.get(name);
            if (summationVariable != null) return summationVariable;
            if (name.equals("π")) return Math.PI;
            if (name.equals("τ")) return Math.PI * 2.0;
            if (name.equals("φ")) return (1.0 + Math.sqrt(5.0)) / 2.0;
            if (name.equals("log_")) return parseLogWithExpressionBase();
            if (name.equals("sigma")) return parseSummation();
            skipWhitespace();
            if (!take('(')) {
                return switch (name) {
                    case "pi" -> Math.PI;
                    case "e" -> Math.E;
                    case "tau" -> Math.PI * 2.0;
                    case "phi" -> (1.0 + Math.sqrt(5.0)) / 2.0;
                    default -> throw error("Unknown constant '" + name + "'.");
                };
            }

            enterNesting();
            List<Double> arguments = new ArrayList<>();
            if (!take(')')) {
                do {
                    arguments.add(parseExpression());
                } while (take(','));
                require(')');
            }
            leaveNesting();
            return applyFunction(name, arguments);
        }

        private double parseSummation() {
            require('(');
            enterNesting();
            if (!isIdentifierStart(peek())) throw error("Summation requires an index variable.");
            int variableStart = index;
            while (isIdentifierPart(peek())) index++;
            String variable = normalizeSubscriptDigits(input.substring(variableStart, index).toLowerCase(Locale.ROOT));
            require('=');
            int lower = summationBound(parseExpression(), variable);
            require(',');
            int upper = summationBound(parseExpression(), variable);
            require(',');
            long terms = upper >= lower ? (long) upper - lower + 1L : 0L;
            if (terms > MAX_SUMMATION_TERMS) {
                throw error("Summation is limited to " + MAX_SUMMATION_TERMS + " terms.");
            }

            int bodyStart = index;
            int bodyEnd = bodyStart;
            boolean hadPrevious = summationVariables.containsKey(variable);
            Double previous = summationVariables.get(variable);
            double total = 0.0;
            try {
                long evaluations = Math.max(terms, 1L);
                for (long offset = 0; offset < evaluations; offset++) {
                    if (++summationWork > MAX_SUMMATION_TERMS) {
                        throw error("Total summation work is limited to " + MAX_SUMMATION_TERMS + " terms.");
                    }
                    long current = terms == 0 ? lower : (long) lower + offset;
                    summationVariables.put(variable, (double) current);
                    index = bodyStart;
                    double term = parseExpression();
                    bodyEnd = index;
                    if (terms > 0) total += term;
                }
            } finally {
                if (hadPrevious) summationVariables.put(variable, previous);
                else summationVariables.remove(variable);
            }
            index = bodyEnd;
            require(')');
            leaveNesting();
            return total;
        }

        private int summationBound(double value, String variable) {
            if (!Double.isFinite(value) || value != Math.rint(value)
                || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
                throw error("Summation bounds must be 32-bit integers (index '" + variable + "').");
            }
            return (int) value;
        }

        private double applyFunction(String name, List<Double> arguments) {
            Double indexedBase = indexedLogBase(name);
            if (indexedBase != null) return logWithBase(arguments, name, indexedBase);
            return switch (name) {
                case "sin" -> unary(name, arguments, Math::sin);
                case "cos" -> unary(name, arguments, Math::cos);
                case "tan", "tg" -> unary(name, arguments, Math::tan);
                case "cot", "cotan", "cotg", "cotangent", "ctg" -> unary(name, arguments, value -> Math.cos(value) / Math.sin(value));
                case "sec" -> unary(name, arguments, value -> 1.0 / Math.cos(value));
                case "csc", "cosec" -> unary(name, arguments, value -> 1.0 / Math.sin(value));
                case "asin", "arcsin" -> unary(name, arguments, Math::asin);
                case "acos", "arccos" -> unary(name, arguments, Math::acos);
                case "atan", "arctan", "arctg" -> unary(name, arguments, Math::atan);
                case "acot", "arccot", "arcctg" -> unary(name, arguments, value -> Math.atan2(1.0, value));
                case "asec", "arcsec" -> unary(name, arguments, value -> Math.acos(1.0 / value));
                case "acsc", "arccsc", "arccosec" -> unary(name, arguments, value -> Math.asin(1.0 / value));
                case "sinh" -> unary(name, arguments, Math::sinh);
                case "cosh" -> unary(name, arguments, Math::cosh);
                case "tanh" -> unary(name, arguments, Math::tanh);
                case "coth" -> unary(name, arguments, value -> Math.cosh(value) / Math.sinh(value));
                case "sech" -> unary(name, arguments, value -> 1.0 / Math.cosh(value));
                case "csch" -> unary(name, arguments, value -> 1.0 / Math.sinh(value));
                case "asinh" -> unary(name, arguments, this::asinh);
                case "acosh" -> unary(name, arguments, value -> Math.log(value) + Math.log1p(Math.sqrt(1.0 - 1.0 / (value * value))));
                case "atanh" -> unary(name, arguments, value -> 0.5 * Math.log((1.0 + value) / (1.0 - value)));
                case "sqrt" -> unary(name, arguments, Math::sqrt);
                case "cbrt" -> unary(name, arguments, Math::cbrt);
                case "root", "nroot", "nthroot" -> root(arguments);
                case "square", "sqr" -> unary(name, arguments, value -> value * value);
                case "cube" -> unary(name, arguments, value -> value * value * value);
                case "abs" -> unary(name, arguments, Math::abs);
                case "exp" -> unary(name, arguments, Math::exp);
                case "expm1" -> unary(name, arguments, Math::expm1);
                case "ln" -> unary(name, arguments, Math::log);
                case "log1p" -> unary(name, arguments, Math::log1p);
                case "log10", "log" -> log(arguments, name);
                case "log2" -> unary(name, arguments, value -> Math.log(value) / Math.log(2.0));
                case "floor" -> unary(name, arguments, Math::floor);
                case "ceil" -> unary(name, arguments, Math::ceil);
                case "round" -> round(arguments);
                case "rint" -> unary(name, arguments, Math::rint);
                case "trunc" -> unary(name, arguments, value -> value < 0 ? Math.ceil(value) : Math.floor(value));
                case "frac", "fraction" -> unary(name, arguments, value -> value - Math.floor(value));
                case "sign", "signum" -> unary(name, arguments, Math::signum);
                case "deg", "degrees" -> unary(name, arguments, Math::toDegrees);
                case "rad", "radians" -> unary(name, arguments, Math::toRadians);
                case "atan2" -> binary(name, arguments, Math::atan2);
                case "pow" -> binary(name, arguments, Math::pow);
                case "hypot" -> binary(name, arguments, Math::hypot);
                case "mod", "remainder" -> binary(name, arguments, (first, second) -> first % second);
                case "min" -> aggregate(name, arguments, true);
                case "max" -> aggregate(name, arguments, false);
                case "sum" -> sum(arguments);
                case "product" -> product(arguments);
                case "avg", "average", "mean" -> mean(arguments);
                case "median" -> median(arguments);
                case "gcd" -> gcd(arguments);
                case "lcm" -> lcm(arguments);
                case "ncr", "choose" -> combinations(arguments);
                case "npr", "permute" -> permutations(arguments);
                case "factorial", "fact" -> unary(name, arguments, this::factorial);
                case "doublefactorial", "dfact" -> unary(name, arguments, this::doubleFactorial);
                case "gamma" -> unary(name, arguments, this::gamma);
                case "erf" -> unary(name, arguments, this::erf);
                case "erfc" -> unary(name, arguments, value -> 1.0 - erf(value));
                case "percent" -> unary(name, arguments, value -> value / 100.0);
                case "roundto" -> roundTo(arguments);
                case "lerp" -> lerp(arguments);
                case "step" -> step(arguments);
                case "smoothstep" -> smoothstep(arguments);
                case "clamp" -> clamp(arguments);
                default -> throw error("Unknown function '" + name + "'.");
            };
        }

        private double log(List<Double> arguments, String name) {
            if (arguments.size() == 1) return logWithBase(arguments, name, 10.0);
            if (arguments.size() == 2 && name.equals("log")) {
                return logarithmValue(arguments.get(0), arguments.get(1), name);
            }
            throw error("Function '" + name + "' expects one argument" + (name.equals("log") ? " or two." : "."));
        }

        private double logWithBase(List<Double> arguments, String name, double base) {
            requireArgumentCount(name, arguments, 1);
            return logarithmValue(arguments.get(0), base, name);
        }

        private double logarithmValue(double value, double base, String name) {
            validateLogBase(name, base);
            if (value <= 0.0) throw error("Logarithm argument must be positive.");
            return Math.log(value) / Math.log(base);
        }

        private double parseLogWithExpressionBase() {
            require('(');
            enterNesting();
            double base = parseExpression();
            require(')');
            leaveNesting();
            validateLogBase("log_", base);
            require('(');
            enterNesting();
            double value = parseExpression();
            require(')');
            leaveNesting();
            return logarithmValue(value, base, "log_");
        }

        private double aggregate(String name, List<Double> arguments, boolean minimum) {
            if (arguments.size() < 2) throw error("Function '" + name + "' expects at least two arguments.");
            double result = arguments.get(0);
            for (int argument = 1; argument < arguments.size(); argument++) {
                result = minimum ? Math.min(result, arguments.get(argument)) : Math.max(result, arguments.get(argument));
            }
            return result;
        }

        private double root(List<Double> arguments) {
            if (arguments.size() == 1) return Math.sqrt(arguments.get(0));
            requireArgumentCount("root", arguments, 2);
            double value = arguments.get(0);
            int degree = signedIntegerArgument(arguments.get(1), "root degree");
            if (degree <= 0 || degree > 1000) throw error("Root degree must be between 1 and 1000.");
            if (value < 0) {
                if (degree % 2 == 0) throw error("An even root cannot have a negative radicand.");
                return -Math.pow(-value, 1.0 / degree);
            }
            return Math.pow(value, 1.0 / degree);
        }

        private double sum(List<Double> arguments) {
            if (arguments.isEmpty()) throw error("Function 'sum' expects at least one argument.");
            double result = 0.0;
            for (double argument : arguments) result += argument;
            return result;
        }

        private double product(List<Double> arguments) {
            if (arguments.isEmpty()) throw error("Function 'product' expects at least one argument.");
            double result = 1.0;
            for (double argument : arguments) result *= argument;
            return result;
        }

        private double mean(List<Double> arguments) {
            if (arguments.isEmpty()) throw error("Function 'mean' expects at least one argument.");
            double result = 0.0;
            for (double argument : arguments) result += argument / arguments.size();
            return result;
        }

        private double median(List<Double> arguments) {
            if (arguments.isEmpty()) throw error("Function 'median' expects at least one argument.");
            double[] values = arguments.stream().mapToDouble(Double::doubleValue).toArray();
            Arrays.sort(values);
            int middle = values.length / 2;
            return values.length % 2 == 0 ? values[middle - 1] / 2.0 + values[middle] / 2.0 : values[middle];
        }

        private double asinh(double value) {
            double absolute = Math.abs(value);
            if (absolute == 0.0) return value;
            double result;
            if (absolute < 1.0) {
                double root = Math.hypot(absolute, 1.0);
                result = Math.log1p(absolute + absolute * absolute / (1.0 + root));
            } else if (absolute > Double.MAX_VALUE / 2.0) {
                result = Math.log(absolute) + Math.log(2.0);
            } else {
                result = Math.log(absolute + Math.hypot(absolute, 1.0));
            }
            return Math.copySign(result, value);
        }

        private double gcd(List<Double> arguments) {
            if (arguments.size() < 2) throw error("Function 'gcd' expects at least two arguments.");
            long result = Math.abs((long) signedIntegerArgument(arguments.get(0), "gcd"));
            for (int index = 1; index < arguments.size(); index++) {
                long value = Math.abs((long) signedIntegerArgument(arguments.get(index), "gcd"));
                while (value != 0) {
                    long remainder = result % value;
                    result = value;
                    value = remainder;
                }
            }
            return result;
        }

        private double lcm(List<Double> arguments) {
            if (arguments.size() < 2) throw error("Function 'lcm' expects at least two arguments.");
            long result = Math.abs((long) signedIntegerArgument(arguments.get(0), "lcm"));
            for (int index = 1; index < arguments.size(); index++) {
                long value = Math.abs((long) signedIntegerArgument(arguments.get(index), "lcm"));
                if (result == 0 || value == 0) {
                    result = 0;
                } else {
                    try {
                        result = Math.multiplyExact(result / gcdTwo(result, value), value);
                    } catch (ArithmeticException exception) {
                        throw error("Function 'lcm' result is too large.");
                    }
                }
            }
            return result;
        }

        private long gcdTwo(long first, long second) {
            while (second != 0) {
                long remainder = first % second;
                first = second;
                second = remainder;
            }
            return first;
        }

        private double combinations(List<Double> arguments) {
            int[] values = combinatoricArguments(arguments, "nCr");
            int n = values[0];
            int r = Math.min(values[1], n - values[1]);
            double result = 1.0;
            for (int index = 1; index <= r; index++) result = result * (n - r + index) / index;
            return result;
        }

        private double permutations(List<Double> arguments) {
            int[] values = combinatoricArguments(arguments, "nPr");
            double result = 1.0;
            for (int index = 0; index < values[1]; index++) result *= values[0] - index;
            return result;
        }

        private int[] combinatoricArguments(List<Double> arguments, String name) {
            requireArgumentCount(name, arguments, 2);
            int n = integerArgument(arguments.get(0), name);
            int r = integerArgument(arguments.get(1), name);
            if (n > 170 || r > n) throw error("Function '" + name + "' requires 0 <= r <= n <= 170.");
            return new int[]{n, r};
        }

        private double gamma(double value) {
            if (value <= 0.0 && value == Math.rint(value)) {
                throw error("Function 'gamma' is undefined for non-positive integers.");
            }
            double[] coefficients = {
                676.5203681218851,
                -1259.1392167224028,
                771.32342877765313,
                -176.61502916214059,
                12.507343278686905,
                -0.13857109526572012,
                9.9843695780195716e-6,
                1.5056327351493116e-7
            };
            if (value < 0.5) return Math.PI / (Math.sin(Math.PI * value) * gamma(1.0 - value));
            double shifted = value - 1.0;
            double series = 0.99999999999980993;
            for (int index = 0; index < coefficients.length; index++) {
                series += coefficients[index] / (shifted + index + 1.0);
            }
            double t = shifted + coefficients.length - 0.5;
            return Math.sqrt(2.0 * Math.PI) * Math.pow(t, shifted + 0.5) * Math.exp(-t) * series;
        }

        private double erf(double value) {
            if (value == 0.0) return value;
            double sign = Math.copySign(1.0, value);
            double absolute = Math.abs(value);
            if (absolute > 6.0) return sign;
            double t = 1.0 / (1.0 + 0.3275911 * absolute);
            double polynomial = (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t
                - 0.284496736) * t + 0.254829592) * t;
            return sign * (1.0 - polynomial * Math.exp(-absolute * absolute));
        }

        private double roundTo(List<Double> arguments) {
            return roundTo(arguments, "roundTo");
        }

        private double round(List<Double> arguments) {
            if (arguments.size() == 1) return Math.floor(arguments.get(0) + 0.5);
            return roundTo(arguments, "round");
        }

        private double roundTo(List<Double> arguments, String functionName) {
            requireArgumentCount(functionName, arguments, 2);
            int places = signedIntegerArgument(arguments.get(1), functionName + " decimal places");
            if (places < -15 || places > 15) {
                throw error("Function '" + functionName + "' decimal places must be between -15 and 15.");
            }
            return BigDecimal.valueOf(arguments.get(0)).setScale(places, RoundingMode.HALF_UP).doubleValue();
        }

        private double lerp(List<Double> arguments) {
            requireArgumentCount("lerp", arguments, 3);
            double start = arguments.get(0);
            return start + (arguments.get(1) - start) * arguments.get(2);
        }

        private double step(List<Double> arguments) {
            requireArgumentCount("step", arguments, 2);
            return arguments.get(1) < arguments.get(0) ? 0.0 : 1.0;
        }

        private double smoothstep(List<Double> arguments) {
            requireArgumentCount("smoothstep", arguments, 3);
            double minimum = arguments.get(0);
            double maximum = arguments.get(1);
            if (minimum >= maximum) throw error("Function 'smoothstep' requires edge0 < edge1.");
            double x = Math.max(0.0, Math.min(1.0, (arguments.get(2) - minimum) / (maximum - minimum)));
            return x * x * (3.0 - 2.0 * x);
        }

        private double clamp(List<Double> arguments) {
            requireArgumentCount("clamp", arguments, 3);
            double minimum = arguments.get(1);
            double maximum = arguments.get(2);
            if (minimum > maximum) throw error("Function 'clamp' requires minimum <= maximum.");
            return Math.max(minimum, Math.min(maximum, arguments.get(0)));
        }

        private double unary(String name, List<Double> arguments, UnaryOperation operation) {
            requireArgumentCount(name, arguments, 1);
            return operation.apply(arguments.get(0));
        }

        private double binary(String name, List<Double> arguments, BinaryOperation operation) {
            requireArgumentCount(name, arguments, 2);
            return operation.apply(arguments.get(0), arguments.get(1));
        }

        private void requireArgumentCount(String name, List<Double> arguments, int expected) {
            if (arguments.size() != expected) {
                throw error("Function '" + name + "' expects " + expected + " argument(s).");
            }
        }

        private double factorial(double value) {
            int number = integerArgument(value, "factorial");
            if (number > 170) throw error("Factorial input must not exceed 170.");
            double result = 1.0;
            for (int factor = 2; factor <= number; factor++) result *= factor;
            return result;
        }

        private double doubleFactorial(double value) {
            int number = integerArgument(value, "double factorial");
            if (number > 300) throw error("Double factorial input must not exceed 300.");
            double result = 1.0;
            for (int factor = number; factor > 1; factor -= 2) result *= factor;
            return result;
        }

        private int integerArgument(double value, String operation) {
            if (!Double.isFinite(value) || value < 0 || value != Math.rint(value)) {
                throw error("The " + operation + " requires a non-negative integer.");
            }
            if (value > Integer.MAX_VALUE) throw error("The " + operation + " input is too large.");
            return (int) value;
        }

        private int signedIntegerArgument(double value, String operation) {
            if (!Double.isFinite(value) || value != Math.rint(value) || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
                throw error("The " + operation + " requires a 32-bit integer.");
            }
            return (int) value;
        }

        private boolean takeDoubleFactorial() {
            skipWhitespace();
            if (index + 1 < input.length() && input.charAt(index) == '!' && input.charAt(index + 1) == '!') {
                index += 2;
                return true;
            }
            return false;
        }

        private boolean take(char expected) {
            skipWhitespace();
            if (peek() != expected) return false;
            index++;
            return true;
        }

        private void require(char expected) {
            if (!take(expected)) throw error("Expected '" + expected + "'.");
        }

        private void enterNesting() {
            if (++nestingDepth > MAX_NESTING_DEPTH) throw error("Expression nesting is too deep.");
        }

        private void leaveNesting() {
            nestingDepth--;
        }

        private void skipWhitespace() {
            while (!isAtEnd() && Character.isWhitespace(peek())) index++;
        }

        private boolean isAtEnd() {
            return index >= input.length();
        }

        private char peekNext() {
            return index + 1 >= input.length() ? '\0' : input.charAt(index + 1);
        }

        private char peek() {
            return isAtEnd() ? '\0' : input.charAt(index);
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " At position " + index + " in '" + input + "'.");
        }

        private static boolean isDigit(char character) {
            return character >= '0' && character <= '9';
        }

        private static boolean isIdentifierStart(char character) {
            return character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z' || character == '_';
        }

        private static boolean isIdentifierPart(char character) {
            return isIdentifierStart(character) || isDigit(character) || isSubscriptDigit(character);
        }
    }

    @FunctionalInterface
    private interface UnaryOperation {
        double apply(double value);
    }

    @FunctionalInterface
    private interface BinaryOperation {
        double apply(double first, double second);
    }
}