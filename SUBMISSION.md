Submission Header: Problem 1 - High-Precision Bond Pricing Engine

Candidate Name: R Adhithyan

Institution & Roll Identifier: Vellore Institute of Technology, Bhopal | 23BCE10139

GitHub Repository Link: (https://github.com/RAdhithyan2005/yubi-challenge-bond-engine.git)

Target Commit Hash: fed4c7dca193893dd985d7b6f44f8184b35bd96d

## 1. Problem Definition
- Institutional fixed-income platforms require deterministic, sub-millisecond bond valuation that strictly adheres to market day-count conventions, business-day roll rules, and exact accounting identities.
- Standard IEEE-754 `double` arithmetic introduces cumulative binary rounding drift across fractional discounting periods and iterative Yield-to-Maturity (YTM) solvers.
- This engine solves high-throughput bond pricing, inverse YTM solving, interest-rate sensitivity analytics (Duration, Convexity, DV01), and institutional price elasticity of demand using 128-bit decimal arithmetic (`DECIMAL128`).

## 2. Solution Approach with Use Case
**Workflow from User Perspective:**
1. **Term-Sheet Ingestion:** Users supply structured bond term sheets via CSV batch input (default CLI mode) or JSON payloads (`POST /api/v1/bonds/price-batch`).
2. **Schedule & Accrual Resolution:** The engine generates backward-aligned coupon schedules from maturity, applies holiday adjustments (`Modified Following`, `Following`), and computes exact day-count fractions (`ACT/360`, `ACT/365`, `30/360`, `ACT/ACT ICMA`).
3. **Valuation & Risk Output:** Depending on whether market yield or clean price is supplied, the engine computes Dirty/Clean Price, Accrued Interest, YTM, Macaulay/Modified Duration, Convexity, DV01, and demand elasticity metrics.

**Key Trade-Off Rationale:**
- Chose pure `BigDecimal` (`MathContext.DECIMAL128`) with custom Taylor/Newton transcendental functions over native `double` primitives.
- Traded raw hardware FPU speed for exact decimal determinism and zero floating-point drift.

## 3. User Interface Design
- Designed as a dual-mode backend service.
- Provides a zero-overhead `CommandLineRunner` batch processor for automated benchmarking pipelines.
- Provides a stateless REST API (`/api/v1/bonds/price` and `/api/v1/bonds/price-batch`) for integration with trading and wealth-management frontends.

## 4. System Architecture & Technical Approach
- **Immutable Data Structures:** Java `record` types (`BondTermSheet`, `CashFlow`, `PricingResult`) eliminate shared mutable state and enable lock-free concurrency across Java 21 Virtual Threads.
- **Dirty Price Formula:** $P_{\text{dirty}} = \sum_{i=1}^{N} CF_i (1 + y/f)^{-t_i}$, evaluated via identity $a^b = \exp(b \ln a)$ using range-reduced `DECIMAL128` Taylor series (`DecimalMath`).
- **Clean Price & Accrued Interest:** $P_{\text{clean}} = P_{\text{dirty}} - AI$, where $AI = F \cdot c \cdot \alpha_{\text{accrued}}$.
- **Hybrid YTM Solver:** Quadratic-convergence Newton-Raphson $y_{k+1} = y_k - \frac{P(y_k) - P_{\text{target}}}{P'(y_k)}$ guarded by an automatic Bisection fallback across $[-0.95, 10.0]$ when derivatives flatten in distressed yield regimes.
- **Price Elasticity of Demand:** $Q(P) = Q_0 (P / F)^{-\epsilon}$ yielding $E_d = -\epsilon$.

## 5. Invariants, Concurrency & Edge Conditions
Automated JUnit 5 verification (`InvariantVerificationTest`) enforces six non-negotiable invariants:
1. **Accounting Parity:** $|P_{\text{dirty}} - (P_{\text{clean}} + AI)| \le 10^{-8}$ across all day-count and roll permutations.
2. **Round-Trip YTM Identity:** $\text{SolveYTM}(\text{Price}(y)) = y$ within $10^{-6}$ across negative ($-1.5\%$), par ($7.5\%$), and distressed ($75\%$) yields.
3. **Par-Bond Rule:** $P_{\text{clean}} = P_{\text{dirty}} = \text{Face Value}$ when $y = c$ on coupon dates.
4. **Monotonicity & Convexity:** $\partial P / \partial y < 0$ and $\partial^2 P / \partial y^2 > 0$ across the yield curve.
5. **Concurrency Determinism:** Sequential evaluation produces bit-for-bit identical `BigDecimal` outputs to parallel Virtual Thread execution.
6. **Boundary Resilience:** Zero-coupon bonds, settlement-on-maturity ($N=0$), and month-end rollovers execute without exceptions.

## 6. Empirical Benchmarks & Performance Metrics
- **Environment:** Java 26.0.2 / Spring Boot 3.4.1, Windows 10 x64, `MathContext.DECIMAL128` (34-digit precision).
- **Sample Portfolio Accuracy:** Par bond `YUBI-IG-02` ($c = y = 7.5\%$) achieved exact `1000.00000000` valuation.
- **Inverse Solver Accuracy:** High-yield bond `YUBI-HY-04` (Clean `942.50`) converged to `15.993883%` YTM with exact `1.56250000` accrued interest.
- **Throughput Benchmark:** Evaluated **5,000 heterogeneous bonds in 1,574.20 ms** (**3,176 bonds/sec**, ~0.31 ms mean per-bond latency including full `DECIMAL128` transcendental series).

## 7. Trade-Off Analysis & Scalability Limits
- **Precision vs. Hardware Speed Trade-Off:** Custom software `BigDecimal` `exp`/`ln` series prioritizes 34-digit financial exactness over `double` hardware throughput (~15x slower than IEEE-754 floats, yet comfortably exceeding 3,000 bonds/sec).
- **10x Scale Bottleneck:** At 50,000+ concurrent bonds, repeated `DecimalMath.ln` evaluations on identical $(1 + y/f)$ discount bases become CPU-bound.
- **Scale Remediation:** Cache per-bond $\ln(1 + y/f)$ across cash flows (reducing $N$ logarithms per bond to $1$) and partition batch streams across bounded platform-thread pools sized to physical CPU cores.

## 8. AI Assistance Audit Log
- **AI Utilities Utilized:** Gemini (architecture scaffolding, financial convention verification, and JUnit 5 invariant test design).
- **Bug Diagnosis:** Initial schedule generation computed unadjusted coupon dates forward from `issueDate` (`issueDate.plusMonths(k)`), causing month-end bonds (`2025-01-31`) to drift to the 30th (`2025-04-30`, `2025-07-30`).
- **Resolution:** Refactored `CashFlowScheduleGenerator` to step backward from `maturityDate` (`maturity.minusMonths(step * monthsPerPeriod)`), preserving true end-of-month coupon alignment per ISDA/ICMA standards.