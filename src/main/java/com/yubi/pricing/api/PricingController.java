package com.yubi.pricing.api;

import com.yubi.pricing.domain.BondTermSheet;
import com.yubi.pricing.domain.PricingResult;
import com.yubi.pricing.engine.BondPricingEngine;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bonds")
public class PricingController {

    private final BondPricingEngine engine;

    public PricingController(BondPricingEngine engine) {
        this.engine = engine;
    }

    @PostMapping("/price")
    public PricingResult priceSingle(@RequestBody BondTermSheet termSheet) {
        return engine.price(termSheet);
    }

    @PostMapping("/price-batch")
    public List<PricingResult> priceBatch(@RequestBody List<BondTermSheet> termSheets) {
        return engine.priceBatch(termSheets);
    }
}