package ru.unlocker.jooq.dsl.demo;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.moex.pmh.jooq.tables.records.UserRecord;
import org.jooq.*;
import org.jooq.Record;
import org.jooq.conf.*;
import org.jooq.impl.DSL;
import org.jooq.impl.DefaultConfiguration;
import org.jooq.impl.DefaultExecuteListenerProvider;
import org.jooq.impl.DefaultVisitListenerProvider;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockDataProvider;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.moex.pmh.jooq.Tables.USER;


public class Main {

    public static final String SERVICE_URL = "http://localhost:9876";

    public static void setupWiremock() throws IOException {
        WireMockServer wireMock = new WireMockServer(
                WireMockConfiguration.wireMockConfig()
                        .port(9876)
//                        .withRootDirectory("src/main/resources")
        );

        try (InputStream is = Main.class
                .getClassLoader()
                .getResourceAsStream("user-data.json")) {

            wireMock.stubFor(
                    WireMock.post(urlEqualTo("/api/v2/queries/adhoc"))
                            .withHeader("Content-Type", equalTo("application/json"))
                            .willReturn(
                                    aResponse()
                                            .withStatus(200)
                                            .withHeader("Content-Type", "application/json")
                                            .withBody(new String(is.readAllBytes(), StandardCharsets.UTF_8))
                            )
            );
        }
        wireMock.start();

        System.out.println("WireMock запущен на порту: " + wireMock.port());

        // Остановка при завершении JVM
        Runtime.getRuntime().addShutdownHook(new Thread(wireMock::stop));
    }


    public static void main(String[] args) throws IOException {

        setupWiremock();

        MockDataProvider provider = new RestMockDataProvider(
                SERVICE_URL, SQLDialect.DEFAULT
        );

        // MockConnection реализует java.sql.Connection — jOOQ работает с ним прозрачно
        try (Connection mockConnection = new MockConnection(provider)) {

            Settings settings = new Settings()
                    .withRenderTable(RenderTable.NEVER)
                    .withRenderQuotedNames(RenderQuotedNames.NEVER)
                    .withRenderSchema(false)
                    .withRenderMapping(
                            new RenderMapping().withSchemata(
                                    new MappedSchema()
                                            .withInput("public")
                                            .withTables(
                                                    new MappedTable()
                                                            .withInput("user")
                                                            .withOutput("com.moex.esb.blackhole.model.fo.cgate.refdataext.User")
                                            )
                            )
                    );

            Configuration configuration = new DefaultConfiguration()
                    .set(SQLDialect.DEFAULT)
                    .set(settings)
                    .set(mockConnection)
                    .set(new DefaultExecuteListenerProvider(new ReadOnlyExecuteListener()))
                    .set(new DefaultVisitListenerProvider(new NoJoinVisitListener()));

            DSLContext create = DSL.using(configuration);
            SelectConditionStep<Record> query = create.select()
                    .from(USER)
                    .where(USER.LOGIN.eq("awesome_login"));

            System.out.println("Query: " + query.getSQL(ParamType.INLINED));

            Result<Record> result = query.fetch();
            System.out.println("Result: -> " + result.size());

            List<UserRecord> typedRes = result.into(UserRecord.class);
            System.out.println("Typed Result: " + typedRes);
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }
}
