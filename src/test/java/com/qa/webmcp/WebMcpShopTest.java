package com.qa.webmcp;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.WebMCPTool;
import com.sun.net.httpserver.HttpServer;
import org.testng.Assert;
import org.testng.annotations.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.*;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

public class WebMcpShopTest {
    private HttpServer server;
    private String baseUrl;
    private Playwright playwright;
    private Browser browser;
    private Page page;

    @BeforeClass
    public void setUpClass() throws Exception {
        // Serve webmcp-shop.html on a lightweight local HTTP port (no Node server needed)
        byte[] htmlBytes;
        try (InputStream is = getClass().getResourceAsStream("/webmcp-shop.html")) {
            Assert.assertNotNull(is, "webmcp-shop.html not found in src/test/resources");
            htmlBytes = is.readAllBytes();
        }

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, htmlBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(htmlBytes);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/";

        // Skip downloading extra browsers (Firefox/WebKit); use the Chromium we already installed
        playwright = Playwright.create(
                new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"))
        );

        // WebMCP requires Chromium's --enable-features=WebMCP flag
        browser = playwright.chromium().launch(
                new BrowserType.LaunchOptions()
                        .setHeadless(true)
                        .setSlowMo(800)
                        .setArgs(List.of("--enable-features=WebMCP"))
        );

    }

    @BeforeMethod
    public void setUpTest() {
        page = browser.newPage();
        page.navigate(baseUrl);
    }

    @AfterMethod
    public void tearDownTest() {
        if (page != null) {
            page.close();
        }
    }

    @AfterClass
    public void tearDownClass() {
        if (browser != null) browser.close();
        if (playwright != null) playwright.close();
        if (server != null) server.stop(0);
    }

    @Test
    public void testToolDiscovery() {
        List<WebMCPTool> tools = page.webmcp().tools();
        List<String> toolNames = tools.stream().map(t -> t.name).toList();

        Assert.assertTrue(toolNames.containsAll(List.of("add_to_cart", "get_cart", "clear_cart")),
                "Expected all 3 WebMCP tools to be registered, found: " + toolNames);

        for (WebMCPTool tool : tools) {
            Assert.assertFalse(tool.description.isBlank(), "Tool missing description: " + tool.name);
        }
    }

    @Test
    public void testAddToCartUpdatesToolAndUi() {
        Object result = page.webmcp().callTool(
                "add_to_cart",
                Map.of("sku", "apple", "qty", 2)
        );

        Assert.assertTrue(String.valueOf(result).contains("Added 2 apple"),
                "Unexpected tool response: " + result);

        // Verify the WebMCP call actually updated the visible UI
        assertThat(page.locator("#cart-count")).hasText("2");
        assertThat(page.locator("#cart-total")).hasText("$4");
    }

    @Test
    public void testNegativeInvalidInputAndMissingTool() {
        @SuppressWarnings("unchecked")
        Map<String, Object> badQtyResult = (Map<String, Object>) page.webmcp().callTool(
                "add_to_cart",
                Map.of("sku", "apple", "qty", 0)
        );
        Assert.assertEquals(badQtyResult.get("isError"), Boolean.TRUE,
                "Expected isError=true for qty=0");

        // Cart should still be empty
        assertThat(page.locator("#cart-count")).hasText("0");

        // Calling an unregistered tool should throw PlaywrightException
        Assert.assertThrows(PlaywrightException.class, () ->
                page.webmcp().callTool("non_existent_tool", Map.of())
        );
    }

    @Test
    public void testUiClickSyncsWithWebMcp() {
        page.locator("#add-apple-btn").click();
        assertThat(page.locator("#cart-count")).hasText("1");

        Object cartResult = page.webmcp().callTool("get_cart", Map.of());
        String resultText = String.valueOf(cartResult);

        Assert.assertTrue(resultText.contains("\"count\":1"), "Expected count=1, got: " + resultText);
        Assert.assertTrue(resultText.contains("\"total\":2"), "Expected total=2, got: " + resultText);
    }
}
