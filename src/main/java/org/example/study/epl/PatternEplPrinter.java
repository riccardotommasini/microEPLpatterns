package org.example.study.epl;

import com.espertech.esper.common.client.soda.EPStatementFormatter;
import com.espertech.esper.common.client.soda.EPStatementObjectModel;
import com.espertech.esper.common.client.soda.Filter;
import com.espertech.esper.common.client.soda.FromClause;
import com.espertech.esper.common.client.soda.PatternExpr;
import com.espertech.esper.common.client.soda.PatternExprPrecedenceEnum;
import com.espertech.esper.common.client.soda.PatternStream;
import com.espertech.esper.common.client.soda.SelectClause;
import org.example.study.pattern.AndPattern;
import org.example.study.pattern.AndProgressPattern;
import org.example.study.pattern.EventPattern;
import org.example.study.pattern.EveryPattern;
import org.example.study.pattern.EveryProgressPattern;
import org.example.study.pattern.FollowedByPattern;
import org.example.study.pattern.OrPattern;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.WithinPattern;

import java.io.StringWriter;

public final class PatternEplPrinter {
    private final PatternEplParser parser = new PatternEplParser();

    public String toPatternEpl(Pattern pattern) {
        PatternExpr expr = toSodaPattern(pattern);
        StringWriter writer = new StringWriter();
        expr.toEPL(writer, PatternExprPrecedenceEnum.MINIMUM, new EPStatementFormatter(false));
        return writer.toString();
    }

    public String toStatementEpl(Pattern pattern) {
        EPStatementObjectModel model = new EPStatementObjectModel();
        model.setSelectClause(SelectClause.createWildcard());
        model.setFromClause(FromClause.create(PatternStream.create(toSodaPattern(pattern))));
        return model.toEPL();
    }

    public PatternExpr toSodaPattern(Pattern pattern) {
        if (pattern instanceof EventPattern event) {
            Filter filter = event.filter()
                .map(expression -> Filter.create(event.type(), parser.parseSodaExpr(expression.toString())))
                .orElseGet(() -> Filter.create(event.type()));
            return event.tag()
                .map(tag -> com.espertech.esper.common.client.soda.Patterns.filter(filter, tag))
                .orElseGet(() -> com.espertech.esper.common.client.soda.Patterns.filter(filter));
        }
        if (pattern instanceof FollowedByPattern followedBy) {
            return com.espertech.esper.common.client.soda.Patterns.followedBy(
                toSodaPattern(followedBy.left()),
                toSodaPattern(followedBy.right())
            );
        }
        if (pattern instanceof EveryPattern every) {
            return com.espertech.esper.common.client.soda.Patterns.every(toSodaPattern(every.child()));
        }
        if (pattern instanceof AndPattern and) {
            return com.espertech.esper.common.client.soda.Patterns.and(
                toSodaPattern(and.left()),
                toSodaPattern(and.right())
            );
        }
        if (pattern instanceof OrPattern or) {
            return com.espertech.esper.common.client.soda.Patterns.or(
                toSodaPattern(or.left()),
                toSodaPattern(or.right())
            );
        }
        if (pattern instanceof WithinPattern within) {
            return com.espertech.esper.common.client.soda.Patterns.timerWithin(
                within.duration().toMillis() / 1_000d,
                toSodaPattern(within.child())
            );
        }
        if (pattern instanceof EveryProgressPattern || pattern instanceof AndProgressPattern) {
            throw new IllegalArgumentException("Internal runtime patterns cannot be rendered to EPL: " + pattern.debug());
        }
        throw new IllegalArgumentException("Unsupported pattern type: " + pattern.getClass().getSimpleName());
    }
}
