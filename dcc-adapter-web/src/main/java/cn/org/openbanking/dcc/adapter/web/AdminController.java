package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.platform.PlatformUseCase;
import cn.org.openbanking.dcc.client.PlanRequest;
import cn.org.openbanking.dcc.client.TenantRequest;
import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.TenantRow;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.ADMIN)
public class AdminController {

    private final PlatformUseCase platform;

    public AdminController(PlatformUseCase platform) {
        this.platform = platform;
    }

    @GetMapping("/tenants")
    public List<TenantRow> tenants() {
        return platform.tenants();
    }

    @PostMapping("/tenants")
    public ResponseEntity<TenantRow> createTenant(@RequestBody TenantRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(platform.createTenant(request.code(), request.name(), request.planCode()));
    }

    @PostMapping("/tenants/{code}/plan")
    public TenantRow assignPlan(@PathVariable String code, @RequestBody PlanRequest request) {
        return platform.assignPlan(code, request.planCode());
    }

    @GetMapping("/tenants/{code}/usage")
    public Map<String, Integer> usage(@PathVariable String code,
                                      @RequestParam(required = false) String period) {
        return platform.usage(code, period);
    }

    @PostMapping("/tenants/{code}/invoices")
    public Invoice generateInvoice(@PathVariable String code,
                                   @RequestParam(required = false) String period) {
        return platform.generateInvoice(code, period);
    }

    @GetMapping("/tenants/{code}/invoices")
    public List<Invoice> invoices(@PathVariable String code) {
        return platform.invoices(code);
    }

    @PostMapping("/tenants/{code}/invoices/{id}/pay")
    public Invoice payInvoice(@PathVariable String code, @PathVariable UUID id) {
        return platform.payInvoice(code, id);
    }
}
