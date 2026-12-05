# High-Precision Deterministic Bond Pricing Engine

**Yubi Engineering Campus Challenge — Problem Statement 1**

A deterministic, arbitrary-precision fixed-income valuation and risk analytics engine built with **Java 21**, **Spring Boot 3.4.1**, and **128-bit `BigDecimal` (`DECIMAL128`)** arithmetic.

## Key Capabilities
- **Zero Floating-Point Drift:** Eliminates IEEE-754 binary rounding error using custom `DECIMAL128` natural logarithm, exponential, and fractional power series (`DecimalMath`).
- **Fixed-Income Conventions:** Supports `ACT/360`, `ACT/365`, `30/360` (US Bond Basis), and `ACT/ACT` (ICMA) day-count fractions alongside `Unadjusted`, `Following`, and `Modified Following` holiday roll conventions.
- **Full Valuation & Sensitivity Suite:** Computes Clean Price, Dirty Price, Accrued Interest, Yield-to-Maturity (hybrid Newton-Raphson + Bisection fallback), Macaulay Duration, Modified Duration, Convexity, DV01, and Institutional Price Elasticity of Demand ($E_d$).
- **Lock-Free Parallel Throughput:** Uses immutable Java `record` term sheets executed across Java 21 Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`).

## Repository Layout
```text
yubi-challenge-bond-engine/
├── README.md
├── SUBMISSION.md
├── Dockerfile
├── pom.xml
├── data/
│   └── sample_bonds.csv
└── src/
    ├── main/java/com/yubi/pricing/
    │   ├── BondPricingApplication.java
    │   ├── api/PricingController.java
    │   ├── calendar/HolidayCalendar.java
    │   ├── domain/
    │   │   ├── BondTermSheet.java
    │   │   ├── BusinessDayConvention.java
    │   │   ├── DayCountConvention.java
    │   │   └── PricingResult.java
    │   ├── engine/BondPricingEngine.java
    │   ├── math/
    │   │   ├── DecimalMath.java
    │   │   └── YtmSolver.java
    │   └── schedule/
    │       ├── CashFlow.java
    │       └── CashFlowScheduleGenerator.java
    ├── main/resources/application.properties
    └── test/java/com/yubi/pricing/InvariantVerificationTest.java
```

## One-Command Execution Routine
Run the full JUnit 5 invariant test suite, package the production JAR, and execute the end-to-end sample pricing & stress benchmark:

```bash
mvn test package && java -jar target/bond-pricing-engine.jar
```

*(Alternative Docker execution)*:
```bash
docker build -t yubi-bond-engine . && docker run --rm yubi-bond-engine
```

### Interactive REST API Mode (Optional)
To expose live HTTP endpoints (`POST /api/v1/bonds/price` and `POST /api/v1/bonds/price-batch`):
```bash
java -jar target/bond-pricing-engine.jar --spring.main.web-application-type=servlet --server
```