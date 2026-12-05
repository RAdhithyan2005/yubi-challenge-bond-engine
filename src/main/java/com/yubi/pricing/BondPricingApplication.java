package com.yubi.pricing;

import com.yubi.pricing.calendar.HolidayCalendar;
import com.yubi.pricing.domain.BondTermSheet;
import com.yubi.pricing.domain.BusinessDayConvention;
import com.yubi.pricing.domain.DayCountConvention;
import com.yubi.pricing.domain.PricingResult;
import com.yubi.pricing.engine.BondPricingEngine;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.io.BufferedReader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@SpringBootApplication
public class BondPricingApplication implements CommandLineRunner {

    public static void main(String[] args) {
        SpringApplication.run(BondPricingApplication.class, args);
    }

    @Bean
    public HolidayCalendar holidayCalendar() {
        return new HolidayCalendar(Set.of(
                LocalDate.of(2026, 1, 26),
                LocalDate.of(2026, 8, 15),
                LocalDate.of(2026, 10, 2),
                LocalDate.of(2026, 12, 25)
        ));
    }

    @Bean
    public BondPricingEngine bondPricingEngine(HolidayCalendar calendar) {
        return new BondPricingEngine(calendar);
    }

    @Override
    public void run(String... args) throws Exception {
        if (Arrays.asList(args).contains("--server")) {
            System.out.println("Yubi Bond Pricing Engine running in interactive REST API mode...");
            return;
        }

        BondPricingEngine engine = bondPricingEngine(holidayCalendar());
        Path inputPath = Path.of("data/sample_bonds.csv");
        List<BondTermSheet> bonds = loadBondsFromCsv(inputPath);

        System.out.println("=================================================================");
        System.out.println(" YUBI HIGH-PRECISION BOND PRICING ENGINE (DECIMAL128 / JAVA 21)");
        System.out.println("=================================================================");

        List<PricingResult> results = engine.priceBatch(bonds);
        for (PricingResult r : results) {
            System.out.printf("Bond %-10s | Clean: %10s | Dirty: %10s | Accrued: %8s | YTM: %8s | ModDur: %7s | Conv: %8s | Ed: %6s%n",
                    r.bondId(), r.cleanPrice(), r.dirtyPrice(), r.accruedInterest(),
                    r.yieldToMaturity(), r.modifiedDuration(), r.convexity(), r.priceElasticityOfDemand());
        }

        // Throughput & latency micro-benchmark (5,000 bonds)
        List<BondTermSheet> stressBatch = new ArrayList<>(5000);
        for (int i = 0; i < 5000; i++) {
            stressBatch.add(bonds.get(i % bonds.size()));
        }
        engine.priceBatch(stressBatch.subList(0, 500)); // JVM warmup

        long startNs = System.nanoTime();
        engine.priceBatch(stressBatch);
        long elapsedNs = System.nanoTime() - startNs;
        double elapsedMs = elapsedNs / 1_000_000.0;
        double throughput = (5000.0 / elapsedMs) * 1000.0;

        System.out.println("-----------------------------------------------------------------");
        System.out.printf("Stress Benchmark (5,000 bonds): %.2f ms | Throughput: %.0f bonds/sec%n",
                elapsedMs, throughput);
        System.out.println("=================================================================");
    }

    private List<BondTermSheet> loadBondsFromCsv(Path path) throws Exception {
        List<BondTermSheet> list = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(path)) {
            String header = br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split(",");
                list.add(new BondTermSheet(
                        p[0].trim(),
                        new BigDecimal(p[1].trim()),
                        new BigDecimal(p[2].trim()),
                        Integer.parseInt(p[3].trim()),
                        LocalDate.parse(p[4].trim()),
                        LocalDate.parse(p[5].trim()),
                        LocalDate.parse(p[6].trim()),
                        DayCountConvention.valueOf(p[7].trim()),
                        BusinessDayConvention.valueOf(p[8].trim()),
                        p[9].trim().isEmpty() ? null : new BigDecimal(p[9].trim()),
                        p[10].trim().isEmpty() ? null : new BigDecimal(p[10].trim()),
                        new BigDecimal(p[11].trim()),
                        new BigDecimal(p[12].trim())
                ));
            }
        }
        return list;
    }
}