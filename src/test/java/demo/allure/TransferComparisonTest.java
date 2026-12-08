package demo.allure;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.qameta.allure.Allure;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TransferComparisonTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final BigDecimal AMOUNT = new BigDecimal("125.00");

    @Test
    @DisplayName("01 · Zadaná krajina určuje smerovanie platby")
    void destinationOverride() {
        compare("CZ",
                new ClearingRequest("SK", "LOCAL", AMOUNT, "EUR"),
                new ClearingRequest("CZ", "SEPA", AMOUNT, "EUR"),
                "Platba so zadanou krajinou CZ po novom používa SEPA namiesto domáceho smerovania.");
    }

    @Test
    @DisplayName("02 · Bez zadanej krajiny sa platba správa rovnako")
    void fallsBackToCustomerCountry() {
        var expected = new ClearingRequest("SK", "LOCAL", AMOUNT, "EUR");
        compare(null, expected, expected,
                "Ak krajina v požiadavke chýba, platba naďalej použije krajinu klienta a domáce smerovanie.");
    }

    private void compare(String destination, ClearingRequest expectedBefore,
                         ClearingRequest expectedAfter, String outcome) {
        Allure.epic("Spracovanie platieb");
        Allure.feature("Smerovanie platieb");
        Allure.description(outcome + "\n\nKlient naďalej dostáva HTTP 202 ACCEPTED. "
                + "Príloha Pred → Po ukazuje rozdiel z dvoch behov toho istého vstupu.");
        String body = destination == null
                ? """
                  {"customerId":"demo-customer","amount":125.00}
                  """
                : """
                  {"customerId":"demo-customer","amount":125.00,"destinationCountry":"CZ"}
                  """;
        Allure.addAttachment("Vstup pre oba behy", "application/json", body, ".json");
        var before = run(Revision.BEFORE, body, expectedBefore);
        var after = run(Revision.AFTER, body, expectedAfter);
        Allure.step("Porovnať verejný výsledok a výstup do integrácie", () -> {
            assertThat(after.response()).isEqualTo(before.response());
            var changes = new ArrayList<Row>();
            changed(changes, "Krajina", before.clearing().country(), after.clearing().country());
            changed(changes, "Platobná sieť", before.clearing().rail(), after.clearing().rail());
            changed(changes, "Suma", before.clearing().amount().toPlainString(), after.clearing().amount().toPlainString());
            changed(changes, "Mena", before.clearing().currency(), after.clearing().currency());
            assertThat(changes).hasSize(expectedBefore.equals(expectedAfter) ? 0 : 2);
            Allure.addAttachment("Pred → Po: čo sa zmenilo", "text/html",
                    comparisonHtml(outcome, changes), ".html");
        });
    }

    private Observation run(Revision revision, String body, ClearingRequest expected) {
        return Allure.step(revision == Revision.BEFORE ? "Pred · krajina klienta" : "Po · krajina z požiadavky má prednosť", () -> {
            var observations = new ArrayList<Observation>();
            new WebApplicationContextRunner()
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("demo"))
                    .withUserConfiguration(TransferApplication.class)
                    .withPropertyValues("transfer.revision=" + revision.name())
                    .run(context -> {
                        assertThat(context.getStartupFailure()).isNull();
                        var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
                        var response = mvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON).content(body))
                                .andExpect(status().isAccepted()).andReturn().getResponse();
                        var actualResponse = JSON.readTree(response.getContentAsString());
                        assertThat(actualResponse).isEqualTo(JSON.readTree("{\"status\":\"ACCEPTED\"}"));
                        var calls = context.getBean(DemoClearingGateway.class).drain();
                        assertThat(calls).containsExactly(expected);
                        Allure.addAttachment("Výstup do Clearing Gateway", "application/json",
                                JSON.writerWithDefaultPrettyPrinter().writeValueAsString(calls.getFirst()), ".json");
                        observations.add(new Observation(actualResponse, calls.getFirst()));
                    });
            assertThat(observations).hasSize(1);
            return observations.getFirst();
        });
    }

    private static void changed(List<Row> rows, String name, String before, String after) {
        if (!before.equals(after)) rows.add(new Row(name, before, after));
    }

    private static String comparisonHtml(String outcome, List<Row> rows) {
        var html = new StringBuilder("""
                <meta charset="utf-8">
                <style>
                body{font:16px/1.5 system-ui,sans-serif;color:#14213a;background:#fff;margin:0;padding:16px}
                table{width:100%%;border-collapse:collapse}
                th,td{text-align:left;padding:8px;border-bottom:1px solid #d5deeb}
                thead{background:#edf3fa} td:last-child{font-weight:700;color:#0c6747}
                </style>
                <h2>%s</h2><p>Verejné API: HTTP 202 ACCEPTED v oboch verziách.</p>
                """.formatted(escape(outcome)));
        if (rows.isEmpty()) return html.append("<p>Výstup do Clearing Gateway sa nezmenil.</p>").toString();
        html.append("<table><caption>Clearing Gateway · zmenené polia</caption><thead><tr>"
                + "<th scope='col'>Pole</th><th scope='col'>Pred</th><th scope='col'>Po</th>"
                + "</tr></thead><tbody>");
        rows.forEach(row -> html.append("<tr><th scope='row'>%s</th><td>%s</td><td>%s</td></tr>"
                .formatted(escape(row.name()), escape(row.before()), escape(row.after()))));
        return html.append("</tbody></table>").toString();
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    record Observation(JsonNode response, ClearingRequest clearing) {}
    record Row(String name, String before, String after) {}
}
