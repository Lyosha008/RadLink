package org.Lyosha008.radlink;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MathExpressionTest {
    @Test
    void evaluatesArithmeticFunctionsAndConstants() {
        assertEquals(7.0, MathExpression.evaluate("sqrt(9) + max(2, 4)"), 1.0e-10);
        assertEquals(1.0, MathExpression.evaluate("sin(pi / 2)"), 1.0e-10);
        assertEquals(2.0, MathExpression.evaluate("log(100)"), 1.0e-10);
        assertEquals(4.0, MathExpression.evaluate("log(8, 2) + log2(2)"), 1.0e-10);
    }

    @Test
    void evaluatesEveryDocumentedLogarithmAndExponential() {
        assertEquals(Math.E, MathExpression.evaluate("exp(1)"), 1.0e-10);
        assertEquals(Math.expm1(1.0), MathExpression.evaluate("expm1(1)"), 1.0e-10);
        assertEquals(1.0, MathExpression.evaluate("ln(e)"), 1.0e-10);
        assertEquals(Math.log1p(0.5), MathExpression.evaluate("log1p(0.5)"), 1.0e-10);
        assertEquals(2.0, MathExpression.evaluate("log(100)"), 1.0e-10);
        assertEquals(3.0, MathExpression.evaluate("log10(1000)"), 1.0e-10);
        assertEquals(3.0, MathExpression.evaluate("log2(8)"), 1.0e-10);
        assertEquals(Math.log(3.0) / Math.log(5.0), MathExpression.evaluate("log(3, 5)"), 1.0e-10);
        assertEquals(4.0, MathExpression.evaluate("log3(81)"), 1.0e-10);
        assertEquals(4.0, MathExpression.evaluate("log_3(81)"), 1.0e-10);
        assertEquals(4.0, MathExpression.evaluate("log₃(81)"), 1.0e-10);
        assertEquals(2.0, MathExpression.evaluate("log2.5(6.25)"), 1.0e-10);
        assertEquals(2.0, MathExpression.evaluate("log_2.5(6.25)"), 1.0e-10);
        assertEquals(4.0, MathExpression.evaluate("log_(2 + 1)(81)"), 1.0e-10);
        assertEquals(4.0, MathExpression.evaluate("log_(sqrt(9))(81)"), 1.0e-10);
        assertEquals(Math.PI / Math.log(3.0), MathExpression.evaluate("imag(log₃(-1))"), 1.0e-10);

        assertEquals(1.0e-16, MathExpression.evaluate("expm1(1e-16)"), 1.0e-30);
        assertEquals(1.0e-16, MathExpression.evaluate("log1p(1e-16)"), 1.0e-30);
    }

    @Test
    void evaluatesGoldenRatioAndComplexExpressions() {
        assertEquals((1.0 + Math.sqrt(5.0)) / 2.0, MathExpression.evaluate("phi"), 1.0e-10);
        assertEquals((1.0 + Math.sqrt(5.0)) / 2.0, MathExpression.evaluate("φ"), 1.0e-10);
        assertEquals((1.0 + Math.sqrt(5.0)) / 2.0, MathExpression.evaluate("real(phi + i)"), 1.0e-10);
        assertEquals(-1.0, MathExpression.evaluate("i^2"), 1.0e-10);
        assertEquals(-1.0, MathExpression.evaluate("(2i)^2 / 4"), 1.0e-10);
        assertEquals(3.0, MathExpression.evaluate("real((3 + 4i) * (3 - 4i)) / 25 * 3"), 1.0e-10);
        assertEquals(3.0, MathExpression.evaluate("imag((3 + 4i) * i)"), 1.0e-10);
        assertEquals(5.0, MathExpression.evaluate("abs(3 + 4i)"), 1.0e-10);
        assertEquals(Math.PI / 2.0, MathExpression.evaluate("arg(i)"), 1.0e-10);
        assertEquals(-4.0, MathExpression.evaluate("imag(conj(3 + 4i))"), 1.0e-10);
        assertEquals(1.0, MathExpression.evaluate("imag(sqrt(-1))"), 1.0e-10);
        assertEquals(0.0, MathExpression.evaluate("real(sin(i))"), 1.0e-10);
        assertEquals(Math.sinh(1.0), MathExpression.evaluate("imag(sin(i))"), 1.0e-10);
        assertEquals(Math.cosh(1.0), MathExpression.evaluate("real(cos(i))"), 1.0e-10);
    }

    @Test
    void evaluatesTrigonometricAliasesAndReciprocalFunctions() {
        assertEquals(1.0, MathExpression.evaluate("tg(pi / 4)"), 1.0e-10);
        assertEquals(1.0, MathExpression.evaluate("cot(pi / 4)"), 1.0e-10);
        assertEquals(1.0, MathExpression.evaluate("ctg(pi / 4)"), 1.0e-10);
        assertEquals(1.0, MathExpression.evaluate("sec(0)"), 1.0e-10);
        assertEquals(1.0, MathExpression.evaluate("csc(pi / 2)"), 1.0e-10);
        assertEquals(Math.PI / 4.0, MathExpression.evaluate("arctg(1)"), 1.0e-10);
        assertEquals(Math.PI / 4.0, MathExpression.evaluate("acot(1)"), 1.0e-10);
        assertEquals(Math.log(1.0 + Math.sqrt(2.0)), MathExpression.evaluate("asinh(1)"), 1.0e-10);
        assertEquals(0.0, MathExpression.evaluate("acosh(1)"), 1.0e-10);
    }

    @Test
    void evaluatesRootsStatisticsAndIntegerMath() {
        assertEquals(-3.0, MathExpression.evaluate("root(-27, 3)"), 1.0e-10);
        assertEquals(2.0, MathExpression.evaluate("root(4)"), 1.0e-10);
        assertEquals(10.0, MathExpression.evaluate("nCr(5, 2)"), 1.0e-10);
        assertEquals(20.0, MathExpression.evaluate("nPr(5, 2)"), 1.0e-10);
        assertEquals(6.0, MathExpression.evaluate("gcd(-18, 24)"), 1.0e-10);
        assertEquals(12.0, MathExpression.evaluate("lcm(4, 6)"), 1.0e-10);
        assertEquals(6.0, MathExpression.evaluate("sum(1, 2, 3) - product(2, 2) + mean(8, 8) / 2"), 1.0e-10);
        assertEquals(3.0, MathExpression.evaluate("median(1, 3, 5)"), 1.0e-10);
        assertEquals(4.0, MathExpression.evaluate("median(1, 3, 5, 7)"), 1.0e-10);
        assertEquals(0.5, MathExpression.evaluate("smoothstep(0, 1, 0.5)"), 1.0e-10);
    }

    @Test
    void evaluatesSigmaNotationWithScopedIntegerIndices() {
        assertEquals(55.0, MathExpression.evaluate("Σ(i=1, 5, i^2)"), 1.0e-10);
        assertEquals(10.0, MathExpression.evaluate("sigma(n=1, 4, n)"), 1.0e-10);
        assertEquals(10.0, MathExpression.evaluate("Σ(i=1, 3, Σ(j=1, i, j))"), 1.0e-10);
        assertEquals(10.0, MathExpression.evaluate("Σ(k=-2, 2, k^2)"), 1.0e-10);
        assertEquals(0.0, MathExpression.evaluate("Σ(i=3, 1, i)"), 1.0e-10);
        assertEquals(3.0, MathExpression.evaluate("imag(Σ(n=1, 2, n*i))"), 1.0e-10);
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("Σ(i=1, 10001, i)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("Σ(i=1.5, 3, i)"));
    }

    @Test
    void roundsExpressionsToRequestedDecimalPlaces() {
        assertEquals(1.46, MathExpression.evaluate("round(log(5, 3), 2)"), 1.0e-10);
        assertEquals(1.46, MathExpression.evaluate("roundTo(log(5, 3), 2)"), 1.0e-10);
        assertEquals(1230.0, MathExpression.evaluate("round(1234, -1)"), 1.0e-10);
        assertEquals(-1.24, MathExpression.evaluate("round(-1.235, 2)"), 1.0e-10);
        assertEquals(3.0, MathExpression.evaluate("round(2.5)"), 1.0e-10);
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("round(1, 1.5)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("round(1, 16)"));
    }

    @Test
    void evaluatesGammaAndErrorFunctions() {
        assertEquals(24.0, MathExpression.evaluate("gamma(5)"), 1.0e-10);
        assertEquals(0.84270079, MathExpression.evaluate("erf(1)"), 2.0e-7);
        assertEquals(1.0, MathExpression.evaluate("erfc(0)"), 1.0e-10);
        assertEquals(9.0, MathExpression.evaluate("factorial(3) + doublefactorial(3)"), 1.0e-10);
    }

    @Test
    void evaluatesFactorialsAndOperatorPrecedence() {
        assertEquals(120.0, MathExpression.evaluate("5!"), 1.0e-10);
        assertEquals(15.0, MathExpression.evaluate("5!!"), 1.0e-10);
        assertEquals(-4.0, MathExpression.evaluate("-2^2"), 1.0e-10);
        assertEquals(0.25, MathExpression.evaluate("2^-2"), 1.0e-10);
    }

    @Test
    void rejectsInvalidExpressionsAndFactorialInputs() {
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("sin()"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("sqrt(-1)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("i"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("3 + 4i"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("3.5!"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("unknown(2)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("1 / 0"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("root(-16, 2)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("log_1(10)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("log_(0)(10)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("gamma(0)"));
        assertThrows(IllegalArgumentException.class, () -> MathExpression.evaluate("nCr(3, 4)"));
    }

    @Test
    void evaluatesScriptCalculationAndFormatsVariables() {
        ScriptCalculation.Result result = ScriptCalculation.evaluate(
            JsonParser.parseString("{\"expression\":\"${value} * 2\",\"store\":\"answer\"}"),
            expression -> expression.replace("${value}", "7"));
        ScriptCalculation.Result rounded = ScriptCalculation.evaluate(
            JsonParser.parseString("{\"expression\":\"round(log(5, 3), 2)\",\"store\":\"answer\"}"),
            expression -> expression);

        assertEquals("answer", result.target());
        assertEquals(14.0, ((Number) result.value()).doubleValue(), 1.0e-10);
        assertEquals(1.46, ((Number) rounded.value()).doubleValue(), 1.0e-10);
    }

    @Test
    void calculateStoresComplexResultsAndRecognizesUnaryRoot() {
        ScriptCalculation.Result imaginaryRoot = ScriptCalculation.evaluate(
            JsonParser.parseString("{\"expression\":\"root(-1)\",\"store\":\"answer\"}"),
            expression -> expression);
        ScriptCalculation.Result eulerIdentity = ScriptCalculation.evaluate(
            JsonParser.parseString("{\"expression\":\"e^(i*pi)+1\",\"store\":\"answer\"}"),
            expression -> expression);

        assertEquals("i", imaginaryRoot.value());
        assertEquals(0.0, ((Number) eulerIdentity.value()).doubleValue(), 1.0e-10);
    }

    @Test
    void rejectsMalformedScriptCalculation() {
        assertThrows(IllegalArgumentException.class, () -> ScriptCalculation.evaluate(
            JsonParser.parseString("{\"expression\":\"2 + 2\"}"), expression -> expression));
        assertThrows(IllegalArgumentException.class, () -> ScriptCalculation.evaluate(
            JsonParser.parseString("{\"expression\":\"2 + 2\",\"store\":\"answer\"}"), expression -> "1 / 0"));
    }
}