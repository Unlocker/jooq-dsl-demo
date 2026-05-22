package ru.unlocker.jooq.dsl.demo;

import org.jooq.ExecuteContext;
import org.jooq.ExecuteType;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DefaultExecuteListener;

public class ReadOnlyExecuteListener extends DefaultExecuteListener {

    @Override
    public void renderStart(ExecuteContext ctx) {
        if (ctx.type() == ExecuteType.WRITE) {
            throw new DataAccessException("INSERT/UPDATE/DELETE запрещён");
        }
    }
}
