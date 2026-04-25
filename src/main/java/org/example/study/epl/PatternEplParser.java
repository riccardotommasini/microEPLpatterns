package org.example.study.epl;

import org.example.study.expr.Expr;
import org.example.study.expr.Expressions;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class PatternEplParser {
    public Pattern parsePattern(String text) {
        TokenStream tokens = new TokenStream(extractPatternExpression(text));
        Pattern pattern = parseFollowedBy(tokens);
        tokens.expectEnd();
        return pattern;
    }

    public Expr parseExpr(String text) {
        TokenStream tokens = new TokenStream(text);
        Expr expression = parseExprOr(tokens, new ExprFactory());
        tokens.expectEnd();
        return expression;
    }

    com.espertech.esper.common.client.soda.Expression parseSodaExpr(String text) {
        TokenStream tokens = new TokenStream(text);
        com.espertech.esper.common.client.soda.Expression expression = parseExprOr(tokens, new SodaExprFactory());
        tokens.expectEnd();
        return expression;
    }

    private Pattern parseFollowedBy(TokenStream tokens) {
        Pattern left = parseOr(tokens);
        while (tokens.matchSymbol("->")) {
            left = left.followedBy(parseOr(tokens));
        }
        return left;
    }

    private Pattern parseOr(TokenStream tokens) {
        Pattern left = parseAnd(tokens);
        while (tokens.matchKeyword("or")) {
            left = left.or(parseAnd(tokens));
        }
        return left;
    }

    private Pattern parseAnd(TokenStream tokens) {
        Pattern left = parseUnary(tokens);
        while (tokens.matchKeyword("and")) {
            left = left.and(parseUnary(tokens));
        }
        return left;
    }

    private Pattern parseUnary(TokenStream tokens) {
        if (tokens.matchKeyword("every")) {
            return Patterns.every(parseUnary(tokens));
        }
        Pattern pattern = parsePrimary(tokens);
        while (tokens.matchKeyword("where")) {
            tokens.expectIdentifier("timer:within");
            tokens.expectSymbol("(");
            double seconds = tokens.expectNumber();
            if (tokens.peekIdentifier()) {
                String unit = tokens.expectIdentifier().toLowerCase(Locale.ROOT);
                if (!unit.equals("d")
                    && !unit.equals("f")
                    && !unit.equals("sec")
                    && !unit.equals("secs")
                    && !unit.equals("second")
                    && !unit.equals("seconds")) {
                    throw tokens.error("Expected timer unit sec/second/seconds but found '" + unit + "'");
                }
            }
            tokens.expectSymbol(")");
            pattern = pattern.within(durationFromSeconds(seconds));
        }
        return pattern;
    }

    private Pattern parsePrimary(TokenStream tokens) {
        if (tokens.matchSymbol("(")) {
            Pattern pattern = parseFollowedBy(tokens);
            tokens.expectSymbol(")");
            return pattern;
        }
        return parseEvent(tokens);
    }

    private Pattern parseEvent(TokenStream tokens) {
        String first = tokens.expectIdentifier();
        String tag = null;
        String type = first;
        if (tokens.matchSymbol("=")) {
            tag = first;
            type = tokens.expectIdentifier();
        }

        Patterns.EventBuilder builder = Patterns.event(type);
        if (tag != null) {
            builder = builder.as(tag);
        }
        if (tokens.matchSymbol("(")) {
            Expr filter = parseExprOr(tokens, new ExprFactory());
            tokens.expectSymbol(")");
            builder = builder.where(filter);
        }
        return builder.build();
    }

    private <T> T parseExprOr(TokenStream tokens, ExpressionFactory<T> factory) {
        List<T> parts = new ArrayList<>();
        parts.add(parseExprAnd(tokens, factory));
        while (tokens.matchKeyword("or")) {
            parts.add(parseExprAnd(tokens, factory));
        }
        return parts.size() == 1 ? parts.getFirst() : factory.or(parts);
    }

    private <T> T parseExprAnd(TokenStream tokens, ExpressionFactory<T> factory) {
        List<T> parts = new ArrayList<>();
        parts.add(parseExprNot(tokens, factory));
        while (tokens.matchKeyword("and")) {
            parts.add(parseExprNot(tokens, factory));
        }
        return parts.size() == 1 ? parts.getFirst() : factory.and(parts);
    }

    private <T> T parseExprNot(TokenStream tokens, ExpressionFactory<T> factory) {
        if (tokens.matchKeyword("not")) {
            return factory.not(parseExprNot(tokens, factory));
        }
        return parseExprComparison(tokens, factory);
    }

    private <T> T parseExprComparison(TokenStream tokens, ExpressionFactory<T> factory) {
        T left = parseExprPrimary(tokens, factory);
        if (tokens.matchKeyword("in")) {
            tokens.expectSymbol("(");
            List<T> options = new ArrayList<>();
            options.add(parseExprOr(tokens, factory));
            while (tokens.matchSymbol(",")) {
                options.add(parseExprOr(tokens, factory));
            }
            tokens.expectSymbol(")");
            return factory.in(left, options);
        }
        if (tokens.matchSymbol("=")) {
            return factory.eq(left, parseExprPrimary(tokens, factory));
        }
        if (tokens.matchSymbol("!=")) {
            return factory.ne(left, parseExprPrimary(tokens, factory));
        }
        if (tokens.matchSymbol("<=")) {
            return factory.lte(left, parseExprPrimary(tokens, factory));
        }
        if (tokens.matchSymbol(">=")) {
            return factory.gte(left, parseExprPrimary(tokens, factory));
        }
        if (tokens.matchSymbol("<")) {
            return factory.lt(left, parseExprPrimary(tokens, factory));
        }
        if (tokens.matchSymbol(">")) {
            return factory.gt(left, parseExprPrimary(tokens, factory));
        }
        return left;
    }

    private <T> T parseExprPrimary(TokenStream tokens, ExpressionFactory<T> factory) {
        if (tokens.matchSymbol("(")) {
            T expression = parseExprOr(tokens, factory);
            tokens.expectSymbol(")");
            return expression;
        }
        if (tokens.peek(TokenKind.STRING)) {
            return factory.value(tokens.expectString());
        }
        if (tokens.peek(TokenKind.NUMBER)) {
            return factory.value(parseNumericLiteral(tokens.expectNumberToken()));
        }
        String identifier = tokens.expectIdentifier();
        if (identifier.equalsIgnoreCase("true")) {
            return factory.value(Boolean.TRUE);
        }
        if (identifier.equalsIgnoreCase("false")) {
            return factory.value(Boolean.FALSE);
        }
        if (tokens.matchSymbol(".")) {
            return factory.tagField(identifier, tokens.expectIdentifier());
        }
        return factory.field(identifier);
    }

    private Duration durationFromSeconds(double seconds) {
        return Duration.ofMillis(Math.round(seconds * 1_000));
    }

    private Object parseNumericLiteral(String text) {
        return text.contains(".") ? Double.parseDouble(text) : Long.parseLong(text);
    }

    private String extractPatternExpression(String text) {
        String trimmed = text.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        int patternIndex = lower.indexOf("from pattern");
        if (patternIndex < 0) {
            return trimmed;
        }
        int open = trimmed.indexOf('[', patternIndex);
        int close = trimmed.lastIndexOf(']');
        if (open < 0 || close <= open) {
            throw new IllegalArgumentException("Unable to locate pattern brackets in EPL: " + text);
        }
        return trimmed.substring(open + 1, close).trim();
    }

    private interface ExpressionFactory<T> {
        T value(Object value);

        T field(String name);

        T tagField(String tag, String field);

        T eq(T left, T right);

        T ne(T left, T right);

        T lt(T left, T right);

        T lte(T left, T right);

        T gt(T left, T right);

        T gte(T left, T right);

        T in(T value, List<T> options);

        T and(List<T> expressions);

        T or(List<T> expressions);

        T not(T expression);
    }

    private static final class ExprFactory implements ExpressionFactory<Expr> {
        @Override
        public Expr value(Object value) {
            return Expressions.val(value);
        }

        @Override
        public Expr field(String name) {
            return Expressions.field(name);
        }

        @Override
        public Expr tagField(String tag, String field) {
            return Expressions.tag(tag, field);
        }

        @Override
        public Expr eq(Expr left, Expr right) {
            return Expressions.eq(left, right);
        }

        @Override
        public Expr ne(Expr left, Expr right) {
            return Expressions.ne(left, right);
        }

        @Override
        public Expr lt(Expr left, Expr right) {
            return Expressions.lt(left, right);
        }

        @Override
        public Expr lte(Expr left, Expr right) {
            return Expressions.lte(left, right);
        }

        @Override
        public Expr gt(Expr left, Expr right) {
            return Expressions.gt(left, right);
        }

        @Override
        public Expr gte(Expr left, Expr right) {
            return Expressions.gte(left, right);
        }

        @Override
        public Expr in(Expr value, List<Expr> options) {
            return Expressions.in(value, options.toArray(Expr[]::new));
        }

        @Override
        public Expr and(List<Expr> expressions) {
            return Expressions.and(expressions.toArray(Expr[]::new));
        }

        @Override
        public Expr or(List<Expr> expressions) {
            return Expressions.or(expressions.toArray(Expr[]::new));
        }

        @Override
        public Expr not(Expr expression) {
            return Expressions.not(expression);
        }
    }

    private static final class SodaExprFactory implements ExpressionFactory<com.espertech.esper.common.client.soda.Expression> {
        @Override
        public com.espertech.esper.common.client.soda.Expression value(Object value) {
            return com.espertech.esper.common.client.soda.Expressions.constant(value);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression field(String name) {
            return com.espertech.esper.common.client.soda.Expressions.property(name);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression tagField(String tag, String field) {
            return com.espertech.esper.common.client.soda.Expressions.property(tag + "." + field);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression eq(
            com.espertech.esper.common.client.soda.Expression left,
            com.espertech.esper.common.client.soda.Expression right
        ) {
            return com.espertech.esper.common.client.soda.Expressions.eq(left, right);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression ne(
            com.espertech.esper.common.client.soda.Expression left,
            com.espertech.esper.common.client.soda.Expression right
        ) {
            return com.espertech.esper.common.client.soda.Expressions.neq(left, right);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression lt(
            com.espertech.esper.common.client.soda.Expression left,
            com.espertech.esper.common.client.soda.Expression right
        ) {
            return com.espertech.esper.common.client.soda.Expressions.lt(left, right);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression lte(
            com.espertech.esper.common.client.soda.Expression left,
            com.espertech.esper.common.client.soda.Expression right
        ) {
            return com.espertech.esper.common.client.soda.Expressions.le(left, right);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression gt(
            com.espertech.esper.common.client.soda.Expression left,
            com.espertech.esper.common.client.soda.Expression right
        ) {
            return com.espertech.esper.common.client.soda.Expressions.gt(left, right);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression gte(
            com.espertech.esper.common.client.soda.Expression left,
            com.espertech.esper.common.client.soda.Expression right
        ) {
            return com.espertech.esper.common.client.soda.Expressions.ge(left, right);
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression in(
            com.espertech.esper.common.client.soda.Expression value,
            List<com.espertech.esper.common.client.soda.Expression> options
        ) {
            return com.espertech.esper.common.client.soda.Expressions.in(
                value,
                options.toArray(com.espertech.esper.common.client.soda.Expression[]::new)
            );
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression and(List<com.espertech.esper.common.client.soda.Expression> expressions) {
            return com.espertech.esper.common.client.soda.Expressions.and(
                expressions.get(0),
                expressions.get(1),
                expressions.subList(2, expressions.size()).toArray(com.espertech.esper.common.client.soda.Expression[]::new)
            );
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression or(List<com.espertech.esper.common.client.soda.Expression> expressions) {
            return com.espertech.esper.common.client.soda.Expressions.or(
                expressions.get(0),
                expressions.get(1),
                expressions.subList(2, expressions.size()).toArray(com.espertech.esper.common.client.soda.Expression[]::new)
            );
        }

        @Override
        public com.espertech.esper.common.client.soda.Expression not(com.espertech.esper.common.client.soda.Expression expression) {
            return com.espertech.esper.common.client.soda.Expressions.not(expression);
        }
    }

    private enum TokenKind {
        IDENTIFIER,
        NUMBER,
        STRING,
        SYMBOL,
        EOF
    }

    private record Token(TokenKind kind, String text, int offset) {
    }

    private static final class TokenStream {
        private final List<Token> tokens;
        private int index;

        private TokenStream(String text) {
            this.tokens = tokenize(text);
        }

        private static List<Token> tokenize(String text) {
            List<Token> tokens = new ArrayList<>();
            int index = 0;
            while (index < text.length()) {
                char c = text.charAt(index);
                if (Character.isWhitespace(c)) {
                    index++;
                    continue;
                }
                if (c == '\'') {
                    int start = index++;
                    StringBuilder builder = new StringBuilder();
                    while (index < text.length()) {
                        char next = text.charAt(index++);
                        if (next == '\\' && index < text.length()) {
                            builder.append(text.charAt(index++));
                            continue;
                        }
                        if (next == '\'') {
                            break;
                        }
                        builder.append(next);
                    }
                    tokens.add(new Token(TokenKind.STRING, builder.toString(), start));
                    continue;
                }
                if (Character.isDigit(c)) {
                    int start = index++;
                    while (index < text.length()) {
                        char next = text.charAt(index);
                        if (!Character.isDigit(next) && next != '.') {
                            break;
                        }
                        index++;
                    }
                    tokens.add(new Token(TokenKind.NUMBER, text.substring(start, index), start));
                    continue;
                }
                if (Character.isLetter(c) || c == '_') {
                    int start = index++;
                    while (index < text.length()) {
                        char next = text.charAt(index);
                        if (!Character.isLetterOrDigit(next) && next != '_' && next != ':') {
                            break;
                        }
                        index++;
                    }
                    tokens.add(new Token(TokenKind.IDENTIFIER, text.substring(start, index), start));
                    continue;
                }
                if (index + 1 < text.length()) {
                    String two = text.substring(index, index + 2);
                    if (two.equals("->") || two.equals("!=") || two.equals("<=") || two.equals(">=")) {
                        tokens.add(new Token(TokenKind.SYMBOL, two, index));
                        index += 2;
                        continue;
                    }
                }
                tokens.add(new Token(TokenKind.SYMBOL, String.valueOf(c), index));
                index++;
            }
            tokens.add(new Token(TokenKind.EOF, "<eof>", text.length()));
            return tokens;
        }

        private boolean peek(TokenKind kind) {
            return current().kind == kind;
        }

        private boolean peekIdentifier() {
            return peek(TokenKind.IDENTIFIER);
        }

        private boolean matchKeyword(String keyword) {
            if (peek(TokenKind.IDENTIFIER) && current().text.equalsIgnoreCase(keyword)) {
                index++;
                return true;
            }
            return false;
        }

        private boolean matchSymbol(String symbol) {
            if (peek(TokenKind.SYMBOL) && current().text.equals(symbol)) {
                index++;
                return true;
            }
            return false;
        }

        private String expectIdentifier() {
            Token token = current();
            if (token.kind != TokenKind.IDENTIFIER) {
                throw error("Expected identifier but found '" + token.text + "'");
            }
            index++;
            return token.text;
        }

        private void expectIdentifier(String identifier) {
            String actual = expectIdentifier();
            if (!actual.equalsIgnoreCase(identifier)) {
                throw error("Expected identifier '" + identifier + "' but found '" + actual + "'");
            }
        }

        private void expectSymbol(String symbol) {
            if (!matchSymbol(symbol)) {
                throw error("Expected symbol '" + symbol + "' but found '" + current().text + "'");
            }
        }

        private double expectNumber() {
            return Double.parseDouble(expectNumberToken());
        }

        private String expectNumberToken() {
            Token token = current();
            if (token.kind != TokenKind.NUMBER) {
                throw error("Expected number but found '" + token.text + "'");
            }
            index++;
            return token.text;
        }

        private String expectString() {
            Token token = current();
            if (token.kind != TokenKind.STRING) {
                throw error("Expected string literal but found '" + token.text + "'");
            }
            index++;
            return token.text;
        }

        private void expectEnd() {
            Token token = current();
            if (token.kind != TokenKind.EOF) {
                throw error("Unexpected trailing token '" + token.text + "'");
            }
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at offset " + current().offset);
        }

        private Token current() {
            return tokens.get(index);
        }
    }
}
