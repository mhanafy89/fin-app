package app.finapp;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/** MockMvc helpers. Each test uses fresh random user subjects, so tests never share data. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestInfrastructure.class)
public abstract class ApiTestSupport {

    @Autowired
    protected MockMvc mvc;

    protected static String newSubject() {
        return "test|" + UUID.randomUUID();
    }

    protected ResultActions postJson(String subject, String path, String idempotencyKey, String json) throws Exception {
        var request = post(path).with(jwt().jwt(j -> j.subject(subject)))
                .contentType(MediaType.APPLICATION_JSON).content(json);
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return mvc.perform(request);
    }

    protected ResultActions putJson(String subject, String path, String json) throws Exception {
        return mvc.perform(put(path).with(jwt().jwt(j -> j.subject(subject)))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected ResultActions getAs(String subject, String path) throws Exception {
        return mvc.perform(get(path).with(jwt().jwt(j -> j.subject(subject))));
    }

    protected static String key() {
        return "key-" + UUID.randomUUID();
    }

    protected static String idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }

    protected String createAccount(String subject, String name, String currency, String opening) throws Exception {
        String openingJson = opening == null ? "null"
                : "{\"amount\":\"%s\",\"currency\":\"%s\"}".formatted(opening, currency);
        return idOf(postJson(subject, "/api/accounts", key(), """
                {"name":"%s","type":"CASH","currency":"%s","openingBalance":%s}
                """.formatted(name, currency, openingJson)));
    }

    protected String createCategory(String subject, String name) throws Exception {
        return idOf(postJson(subject, "/api/categories", key(), "{\"name\":\"%s\"}".formatted(name)));
    }

    protected ResultActions postTransaction(String subject, String key, String type, String accountId,
                                            String amount, String currency, String date, String categoryId)
            throws Exception {
        String category = categoryId == null ? "null" : "\"" + categoryId + "\"";
        return postJson(subject, "/api/transactions", key, """
                {"type":"%s","accountId":"%s","amount":{"amount":"%s","currency":"%s"},
                 "effectiveDate":"%s","categoryId":%s}
                """.formatted(type, accountId, amount, currency, date, category));
    }

    /** Posts a transfer or conversion. {@code feeJson} is a JSON object or {@code null}. */
    protected ResultActions postTransfer(String subject, String key, String sourceId, String sourceAmount,
                                         String sourceCurrency, String destinationId, String destinationAmount,
                                         String destinationCurrency, String feeJson, boolean confirm)
            throws Exception {
        return postJson(subject, "/api/transfers", key, """
                {"sourceAccountId":"%s","sourceAmount":{"amount":"%s","currency":"%s"},
                 "destinationAccountId":"%s","destinationAmount":{"amount":"%s","currency":"%s"},
                 "fee":%s,"effectiveDate":"2026-12-16","confirmOverAssign":%s}
                """.formatted(sourceId, sourceAmount, sourceCurrency, destinationId, destinationAmount,
                destinationCurrency, feeJson == null ? "null" : feeJson, confirm));
    }

    protected static String fee(String chargedTo, String amount, String currency, String categoryId) {
        return """
                {"chargedTo":"%s","amount":{"amount":"%s","currency":"%s"},"categoryId":"%s"}
                """.formatted(chargedTo, amount, currency, categoryId);
    }

    protected ResultActions assign(String subject, String period, String categoryId, String amount,
                                   String currency, boolean confirm) throws Exception {
        return putJson(subject, "/api/budget/periods/%s/categories/%s/assigned".formatted(period, categoryId), """
                {"amount":{"amount":"%s","currency":"%s"},"confirmOverAssign":%s}
                """.formatted(amount, currency, confirm));
    }
}
