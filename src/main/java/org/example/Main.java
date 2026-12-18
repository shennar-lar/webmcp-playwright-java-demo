package org.example;

import com.microsoft.playwright.CLI;

public class Main {
    public static void main(String[] args) throws Exception {
        CLI.main(new String[]{"install", "chromium"});
    }
}