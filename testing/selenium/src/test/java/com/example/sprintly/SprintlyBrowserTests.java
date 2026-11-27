package com.example.sprintly;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.openqa.selenium.By;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SprintlyBrowserTests {
    private static final String BASE_URL = System.getProperty("app.baseUrl", "http://localhost:1999");
    private static final String PASSWORD = "PracticalPass123";
    private WebDriver driver;
    private WebDriverWait wait;
    private String email;
    private String username;

    @BeforeEach
    void startBrowser() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage", "--window-size=1440,1000");
        driver = new org.openqa.selenium.chrome.ChromeDriver(options); // Selenium Manager resolves a compatible driver.
        wait = new WebDriverWait(driver, Duration.ofSeconds(12));
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        email = "selenium." + suffix + "@example.test";
        username = "selenium_" + suffix;
    }

    @AfterEach
    void captureScreenshotAndStopBrowser(TestInfo testInfo) {
        if (driver == null) return;
        try {
            Path directory = Path.of(System.getProperty("screenshot.dir", "../screenshots")).toAbsolutePath().normalize();
            Files.createDirectories(directory);
            String filename = testInfo.getTestMethod().orElseThrow().getName() + ".png";
            Files.write(directory.resolve(filename), ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
        } catch (Exception error) {
            System.err.println("Could not save Selenium screenshot: " + error.getMessage());
        } finally {
            driver.quit();
        }
    }

    private void signupThroughUi() {
        driver.get(BASE_URL + "/signup");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("username"))).sendKeys(username);
        driver.findElement(By.id("email")).sendKeys(email);
        driver.findElement(By.id("password")).sendKeys(PASSWORD);
        driver.findElement(By.cssSelector("button[type='submit']")).click();
        wait.until(ExpectedConditions.urlContains("/login"));
    }

    private void login() {
        driver.get(BASE_URL + "/login");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("email"))).sendKeys(email);
        driver.findElement(By.id("password")).sendKeys(PASSWORD);
        driver.findElement(By.cssSelector("button[type='submit']")).click();
        wait.until(ExpectedConditions.urlContains("/dashboard"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//*[normalize-space()='Dashboard']")));
    }

    @Test
    void signupAndSuccessfulLoginReachDashboard() {
        signupThroughUi();
        login();
        assertTrue(driver.getCurrentUrl().endsWith("/dashboard"));
    }

    @Test
    void invalidLoginShowsErrorAndDoesNotAuthenticate() {
        signupThroughUi();
        driver.get(BASE_URL + "/login");
        driver.findElement(By.id("email")).sendKeys(email);
        driver.findElement(By.id("password")).sendKeys("incorrect-password");
        driver.findElement(By.cssSelector("button[type='submit']")).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("[role='alert']")));
        assertTrue(driver.getCurrentUrl().endsWith("/login"));
        assertNull(((org.openqa.selenium.JavascriptExecutor) driver).executeScript("return localStorage.getItem('sprintly_token')"));
    }

    @Test
    void signupRequiresUsernameEmailAndPassword() {
        driver.get(BASE_URL + "/signup");
        WebElement form = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("form")));
        driver.findElement(By.cssSelector("button[type='submit']")).click();
        assertEquals("true", form.findElement(By.id("username")).getAttribute("required"));
        assertFalse((Boolean) ((org.openqa.selenium.JavascriptExecutor) driver).executeScript("return arguments[0].checkValidity()", form));
        assertTrue(driver.getCurrentUrl().endsWith("/signup"));
    }

    @Test
    void createProjectAndTaskOnBoard() {
        signupThroughUi();
        login();
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[contains(.,'New Project') or contains(.,'Create project')]"))).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("project-name"))).sendKeys("E2E " + username);
        driver.findElement(By.id("project-desc")).sendKeys("Created by Selenium practical");
        driver.findElement(By.xpath("//button[normalize-space()='Continue']")).click();
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[contains(.,'Custom Goals')]"))).click();
        wait.until(ExpectedConditions.urlContains("/board/"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//*[normalize-space()='To Do']")));
        driver.findElement(By.xpath("//*[normalize-space()='To Do']/ancestor::div[contains(@class,'sticky')]/button[@title='Add task']")).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("task-title"))).sendKeys("Selenium task " + username);
        driver.findElement(By.xpath("//button[normalize-space()='Create task']")).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//*[normalize-space()='Selenium task " + username + "']")));
    }
}
