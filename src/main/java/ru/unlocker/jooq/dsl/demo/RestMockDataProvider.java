package ru.unlocker.jooq.dsl.demo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jooq.*;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockDataProvider;
import org.jooq.tools.jdbc.MockExecuteContext;
import org.jooq.tools.jdbc.MockResult;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RestMockDataProvider implements MockDataProvider {

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String baseUrl;
    private final DSLContext helperDsl; // для построения Result без подключения

    public RestMockDataProvider(String baseUrl, SQLDialect dialect) {
        this.baseUrl = baseUrl;
        this.helperDsl = DSL.using(dialect);
    }

    @Override
    public MockResult[] execute(MockExecuteContext ctx) throws SQLException {
        try {
            String sql = inlineSql(ctx.sql(), ctx.bindings());

            // Формируем тело запроса
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("sql", sql);

            String requestJson = objectMapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/v2/queries/adhoc"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();

            HttpResponse<String> response = httpClient
                    .send(request, HttpResponse.BodyHandlers.ofString());

            // Парсим JSON-ответ — ожидаем массив объектов
            // [{"col1": "val1", "col2": 42}, ...]
            JsonNode responseJson = objectMapper.readTree(response.body());
            TypeReference<List<Map<String, Object>>> typeReference = new TypeReference<>() {
            };
            List<Map<String, Object>> rows = objectMapper.convertValue(
                    responseJson.at("/response/result"),
                    typeReference
            );

            // Строим jOOQ Result из распарсенных данных
            Result<Record> result = buildResult(rows);

            return new MockResult[]{new MockResult(result.size(), result)};

        } catch (Exception e) {
            throw new SQLException("REST fetch failed", e);
        }
    }

    private Result<Record> buildResult(List<Map<String, Object>> rows) {
        if (rows.isEmpty()) {
            return helperDsl.newResult();
        }

        // Определяем поля из первой строки
        Map<String, Object> firstRow = rows.get(0);
        Field<?>[] fields = firstRow.keySet().stream()
                .map(DSL::field)
                .toArray(Field[]::new);

        Result<Record> result = helperDsl.newResult(fields);

        for (Map<String, Object> row : rows) {
            Record record = helperDsl.newRecord(fields);
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                record.set(DSL.field(entry.getKey()), entry.getValue());
            }
            result.add(record);
        }

        return result;
    }

    public static String inlineSql(String sql, Object[] bindings) {
        if (bindings == null || bindings.length == 0) return sql;

        StringBuilder result = new StringBuilder();
        int bindIndex = 0;
        int i = 0;

        while (i < sql.length()) {
            char c = sql.charAt(i);
            if (c == '?' && bindIndex < bindings.length) {
                result.append(formatBinding(bindings[bindIndex++]));
            } else {
                result.append(c);
            }
            i++;
        }

        return result.toString();
    }

    private static String formatBinding(Object value) {
        return switch (value) {
            case null -> "NULL";
            case String s -> "'" + s.replace("'", "''") + "'";
            case java.util.Date d -> "'" + d + "'";
            case Boolean b -> b ? "TRUE" : "FALSE";
            default -> value.toString();
        };
    }
}