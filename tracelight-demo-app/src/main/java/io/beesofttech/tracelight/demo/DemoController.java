package io.beesofttech.tracelight.demo;

import io.beesofttech.tracelight.Trace;
import io.beesofttech.tracelight.demolib.LoyaltyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class DemoController {

    private final OrderService orderService;
    private final CatalogService catalogService;
    private final LoyaltyService loyaltyService;

    public DemoController(
            OrderService orderService, CatalogService catalogService, LoyaltyService loyaltyService) {
        this.orderService = orderService;
        this.catalogService = catalogService;
        this.loyaltyService = loyaltyService;
    }

    @PostMapping("/order")
    @Trace("POST /order")
    public ResponseEntity<Map<String, Object>> order(@RequestBody Order order) {
        if (!orderService.validate(order)) {
            return ResponseEntity.badRequest().body(Map.of("status", "rejected"));
        }
        orderService.checkInventory(order);
        orderService.charge(order);
        orderService.ship(order);
        // A "third-party" @Trace with reactive internals, merged into this request flow.
        loyaltyService.award(order.amount(), order.premium());
        // Runs after the nested trace returns — on the graph this continues the flow from the
        // library's last node (accrue), so the whole path is one connected graph.
        orderService.confirm(order);
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    @GetMapping("/search")
    @Trace("GET /search")
    public Map<String, Object> search(@RequestParam(required = false, defaultValue = "") String q) {
        catalogService.search(q);
        return Map.of("status", "ok");
    }
}
