# WebMCP Contract & Bidirectional State Verification Framework

![WebMCP Playwright Java Tests](https://github.com/shennar-lar/webmcp-playwright-java-demo/actions/workflows/webmcp-tests.yml/badge.svg)

An automated end-to-end verification suite for **WebMCP (Web Model Context Protocol)** browser-exposed tool interfaces, implemented in **Java 17**, **Playwright (`page.webmcp()`)**, **TestNG**, and **GitHub Actions**.

---

## 1. Architectural Rationale

Conventional browser-agent automation relies on brittle DOM traversal and heuristic selector inference. **WebMCP** replaces ad-hoc scraping with deterministic, JSON-Schema-constrained tool contracts registered directly in the browser's execution context (`document.modelContext` / `navigator.modelContext`).

To prevent contract drift and silent UI/agent desynchronization, this suite validates WebMCP integrations across three verification planes:
1. **Capability Discovery & Metadata Integrity:** Confirming expected tool registration, schema shape, and non-empty semantic descriptions.
2. **Negative & Boundary Fault Handling:** Verifying schema violations return structured MCP error envelopes (`isError: true`) without mutating application state, and unregistered invocations fail deterministically (`PlaywrightException`).
3. **Bidirectional State Coherence (Tool ↔ DOM):** Validating that programmatic WebMCP tool invocations mutate rendered UI state—and conversely, direct DOM user interactions propagate cleanly into subsequent WebMCP read queries.

---

## 2. System Under Test (SUT) & Ephemeral Fixture Topology

To eliminate external network non-determinism and avoid heavyweight runtime servers (e.g., Node.js/Webpack), the test harness embeds a lightweight fixture server directly in the JVM lifecycle:

* **Embedded Loopback Server:** `com.sun.net.httpserver.HttpServer` binds dynamically to `127.0.0.1:0` (ephemeral OS-assigned port) during `@BeforeClass`, serving `src/test/resources/webmcp-shop.html` over local HTTP and tearing down cleanly in `@AfterClass`.
* **Runtime Feature Detection:** The SUT registers tools against `document.modelContext || navigator.modelContext`, ensuring compatibility across Chromium WebMCP specification revisions when launched with `--enable-features=WebMCP`.

### Registered WebMCP Tool Contracts

| Tool Identifier | Input Schema Constraints | Annotations | Execution Semantics |
| :--- | :--- | :--- | :--- |
| `add_to_cart` | `{ sku: enum["apple", "banana"], qty: integer >= 1 }` (required) | — | Validates SKU and integer bounds; mutates cart state and DOM or returns `{ isError: true }` payload. |
| `get_cart` | `{}` (empty object) | `readOnlyHint: true` | Non-mutating state inspection returning serialized `{ count, total, cart }` JSON payload. |
| `clear_cart` | `{}` (empty object) | — | Resets cart counters to zero and re-renders DOM state. |

---

## 3. Test Execution Matrix (`WebMcpShopTest`)

Each TestNG method runs against an isolated `Browser` `Page` instance provisioned in `@BeforeMethod` and disposed in `@AfterMethod` to guarantee zero cross-test state leakage.

| Test Method | Verification Scope | Key Assertions |
| :--- | :--- | :--- |
| `testToolDiscovery` | Tool registry & metadata completeness | Asserts `add_to_cart`, `get_cart`, and `clear_cart` via `page.webmcp().tools()`; enforces non-blank descriptions. |
| `testAddToCartUpdatesToolAndUi` | Forward synchronization (WebMCP → DOM) | Invokes `callTool("add_to_cart", ...)` and validates both tool text payload and Playwright web-first DOM assertions (`#cart-count`, `#cart-total`). |
| `testNegativeInvalidInputAndMissingTool` | Fault tolerance & exception semantics | Validates `isError: true` on `qty: 0` with intact DOM state (`0`), plus `PlaywrightException` on unregistered tool invocation. |
| `testUiClickSyncsWithWebMcp` | Reverse synchronization (DOM → WebMCP) | Triggers native DOM click (`#add-apple-btn`) and verifies updated state consistency via `callTool("get_cart", {})`. |

---

## 4. Browser Footprint Optimization & CI/CD Pipeline

* **Single-Engine Provisioning:** To minimize disk and memory overhead, `Playwright.create(...)` injects `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1` via `CreateOptions`, restricting runtime execution strictly to Chromium while bypassing Firefox and WebKit binaries.
* **Local Bootstrap Utility:** `org.example.Main` invokes `com.microsoft.playwright.CLI.main(new String[]{"install", "chromium"})` directly from the JVM, enabling single-click browser provisioning in IDEs without requiring a global Maven PATH binary.
* **Continuous Integration (`.github/workflows/webmcp-tests.yml`):** Executes on `ubuntu-latest` with Eclipse Temurin JDK 17, Maven dependency caching, native Linux Chromium OS dependency provisioning (`install chromium --with-deps`), and automated Surefire TestNG execution (`mvn test`) on push and pull request events.

---

## 5. Technology Stack

* **Runtime & Build:** Java 17, Apache Maven, Maven Surefire Plugin `3.5.2`
* **Browser & WebMCP Driver:** Microsoft Playwright for Java `1.65.2` (`--enable-features=WebMCP`)
* **Test Framework:** TestNG `7.10.2`
* **CI/CD:** GitHub Actions (`ubuntu-latest`)
