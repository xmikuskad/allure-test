package demo.allure;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;

@SpringBootApplication
public class TransferApplication {
    public static void main(String[] args) {
        SpringApplication.run(TransferApplication.class, args);
    }
}

record TransferRequest(String customerId, BigDecimal amount, String destinationCountry) {}
record TransferResponse(String status) {}
record Customer(String homeCountry) {}
record ClearingRequest(String country, String rail, BigDecimal amount, String currency) {}
enum Revision { BEFORE, AFTER }

interface CustomerDirectory {
    Customer lookup(String customerId);
}

interface ClearingGateway {
    void submit(ClearingRequest request);
}

@RestController
@Profile("demo")
class TransferController {
    private final CustomerDirectory customers;
    private final ClearingGateway clearing;
    private final Revision revision;

    TransferController(CustomerDirectory customers, ClearingGateway clearing,
                       @Value("${transfer.revision:AFTER}") Revision revision) {
        this.customers = customers;
        this.clearing = clearing;
        this.revision = revision;
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.ACCEPTED)
    TransferResponse transfer(@RequestBody TransferRequest input) {
        String home = customers.lookup(input.customerId()).homeCountry();
        String destination = input.destinationCountry();
        String market = revision == Revision.AFTER && destination != null && !destination.isBlank()
                ? destination : home;
        String rail = market.equals(home) ? "LOCAL" : "SEPA";
        clearing.submit(new ClearingRequest(market, rail, input.amount(), "EUR"));
        return new TransferResponse("ACCEPTED");
    }
}

@Component
@Profile("demo")
class DemoCustomerDirectory implements CustomerDirectory {
    @Override public Customer lookup(String customerId) {
        return new Customer("SK");
    }
}

@Component
@Profile("demo")
class DemoClearingGateway implements ClearingGateway {
    private final List<ClearingRequest> calls = new ArrayList<>();

    @Override public synchronized void submit(ClearingRequest request) {
        calls.add(request);
    }

    synchronized List<ClearingRequest> drain() {
        var captured = List.copyOf(calls);
        calls.clear();
        return captured;
    }
}
