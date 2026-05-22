package ru.unlocker.jooq.dsl.demo;

import org.jooq.Clause;
import org.jooq.VisitContext;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DefaultVisitListener;

public class NoJoinVisitListener extends DefaultVisitListener {

    @Override
    public void visitStart(VisitContext context) {
        // Clause.SELECT_JOIN соответствует JOIN-клаузе в SELECT
        if (context.clauses().length > 0) {
            for (Clause clause : context.clauses()) {
                if (clause == Clause.TABLE_JOIN) {
                    throw new DataAccessException("JOIN запрещён");
                }
            }
        }
    }
}
