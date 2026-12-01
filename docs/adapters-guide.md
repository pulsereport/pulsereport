# Adapters Guide

PulseReport adapters connect framework events to one reporting layer so each run produces consistent signal and evidence. Use this guide to choose the right adapter and register it with minimal setup.

## Overview

Adapters bridge the gap between testing frameworks and PulseReport's reporting layer. Each adapter:

- Listens to framework-specific test events
- Translates events into PulseReport's data model
- Captures framework-specific artifacts (screenshots, API responses, etc.)
- Records framework-specific metrics (page load times, response times, etc.)

## Available Adapters

| Adapter | Framework | Use Case | Auto-Capture | Status |
| --------- | ----------- | ---------- | -------------- | -------- |
| `CucumberAdapter` | Cucumber | BDD step tracking | Background steps, scenario outlines, feature-to-suite mapping | Stable |
| `RestAssuredAdapter` | REST-assured | API testing | Request/response, timing | Stable |
| `TestNGAdapter` | TestNG | Basic test reporting | Test results, timing | In development |
| `SeleniumAdapter` | Selenium WebDriver | Web UI testing | Steps, screenshots and video for drivers wrapped with `track(...)` | In development |
| `AppiumAdapter` | Appium | Mobile app testing | Screenshots, app metrics | In development |

> **Note:** Adapters marked *In development* may not behave as expected.

---

## TestNG Adapter

The foundation adapter that integrates with TestNG's listener system.

### Installation

```xml
<dependency>
    <groupId>io.github.pulsereport</groupId>
    <artifactId>pulsereport</artifactId>
    <version>${version}</version>
</dependency>
```

### Configuration

#### Option 1: testng.xml (Recommended)

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE suite SYSTEM "https://testng.org/testng-1.0.dtd">
<suite name="My Test Suite">
    <listeners>
        <listener class-name="io.github.pulsereport.adapters.testng.TestNGAdapter"/>
    </listeners>
    
    <test name="My Tests">
        <classes>
            <class name="com.example.MyTest"/>
        </classes>
    </test>
</suite>
```

#### Option 2: @Listeners Annotation

```java
import org.testng.annotations.Listeners;
import io.github.pulsereport.adapters.testng.TestNGAdapter;

@Listeners(TestNGAdapter.class)
public class MyTest {
    @Test
    public void testExample() {
        Assert.assertTrue(true);
    }
}
```

#### Option 3: Programmatic

```java
import org.testng.TestNG;
import io.github.pulsereport.adapters.testng.TestNGAdapter;

TestNG testng = new TestNG();
testng.addListener(new TestNGAdapter());
testng.setTestClasses(new Class[]{MyTest.class});
testng.run();
```

### Features

#### Automatic Test Capture

```java
@Test(description = "Test addition functionality")
public void testAddition() {
    int result = add(2, 3);
    assertEquals(result, 5);
}
// Automatically captured: test name, description, result, duration
```

#### Parameterized Tests

```java
@DataProvider(name = "testData")
public Object[][] provideData() {
    return new Object[][] {
        {1, 2, 3},
        {5, 5, 10}
    };
}

@Test(dataProvider = "testData")
public void testWithParameters(int a, int b, int expected) {
    assertEquals(add(a, b), expected);
}
// Each parameter combination is tracked separately
```

#### Groups

```java
@Test(groups = {"regression", "smoke"})
public class LoginTest {
    @Test(groups = "login")
    public void criticalTest() {
        // Test logic
    }
}
```

A method's own groups are the test's tags, shown in the test's header (`TestCase.tags`). The class's
groups, including those on its superclasses' `@Test`, are its class tags (`TestCase.classTags`), shown
when you hover the class in the sidebar. Both are searchable.

#### Assertions

Assertions in test methods are listed in the report with their expected and actual values, passing or failing, with no change to your tests. Each one is listed with the step it followed (the browser action, REST call or `step(...)` made just before it), so you can see what was checked after what. Assertions made before any step are listed in the test's **Assertions** section. Assertions in `@BeforeMethod`/`@AfterMethod` appear on that method's step.

A step is failed when it throws, when an assertion listed with it fails, or when a step inside it failed, however deep, so a failure shows on every step around it. When a test fails on something thrown outside its steps (for example a wait in a helper), the failure is added after its last step as an **Error** line. JUnit, TestNG, Hamcrest and AssertJ assertions and REST Assured `then()` checks are covered; see [Assertion Capture](#assertion-capture).

```java
@Test
public void userIsCreated() {
    assertEquals(response.statusCode(), 201, "status code");   // listed: expected 201, actual 201
    assertThat(user.getName()).as("user name").isEqualTo("Ann");
}
```

#### Run Information

`addRunInfo(name, value)` adds a field to the run's environment, shown at the top of the report,
for values only your framework knows, such as the target environment or the build under test:

```java
adapter.addRunInfo("Environment", "automation");
adapter.addRunInfo("Build Number", buildNumber);   // a blank value is ignored
```

#### Several Runs in One JVM

Each report covers every TestNG run that finished in the same JVM, so a second run started from a
listener, such as a rerun of the failed tests, adds its suite to the report instead of replacing the
first run's results. The totals count both runs.

#### Report File Name

`pulsereport.output.name` sets the base name of the HTML and JSON files (default `test-report`), for
example `-Dpulsereport.output.name=Smoke_1700000000` writes `Smoke_1700000000.html` and
`Smoke_1700000000.json` in the output directory.

### Adding Artifacts

```java
import io.github.pulsereport.core.model.Artifact;
import java.time.Instant;

public class MyTest {
    private static TestNGAdapter adapter;
    
    @BeforeClass
    public void setup() {
        // Get adapter instance (injected or via static field)
        adapter = getAdapterInstance();
    }
    
    @Test
    public void testWithLog() {
        // Test logic...
        
        // Attach log file
        Artifact logFile = Artifact.builder()
            .name("test.log")
            .type("log")
            .content("Test execution log content...")
            .mimeType("text/plain")
            .timestamp(Instant.now())
            .build();
        
        adapter.addArtifact("testWithLog", logFile);
    }
}
```

### Adding Metrics

```java
import io.github.pulsereport.core.model.Metric;
import java.time.Instant;

@Test
public void testPerformance() {
    long start = System.currentTimeMillis();
    
    // Execute operation
    performOperation();
    
    long duration = System.currentTimeMillis() - start;
    
    // Record metric
    Metric metric = Metric.builder()
        .name("operation.duration")
        .value(duration)
        .unit("ms")
        .timestamp(Instant.now())
        .build();
    
    adapter.addMetric("testPerformance", metric);
}
```

---

## Selenium Adapter

Extends TestNGAdapter with Selenium WebDriver-specific features. The tracking
itself lives in `SeleniumTracker`, which also works in Cucumber step
definitions (see [Combining with Selenium](#combining-with-selenium)).

### Installation

Same as TestNGAdapter, plus Selenium dependency. Selenium is optional in PulseReport,
so add your own; 4.15.0 or newer is supported (built against 4.15.0, tested up to 4.51.0):

```xml
<dependency>
    <groupId>org.seleniumhq.selenium</groupId>
    <artifactId>selenium-java</artifactId>
    <version>4.51.0</version>
</dependency>
```

### Configuration

```xml
<suite name="Selenium Test Suite">
    <listeners>
        <listener class-name="io.github.pulsereport.adapters.selenium.SeleniumAdapter"/>
    </listeners>
    <!-- tests -->
</suite>
```

### Features

#### Automatic Capture with `track(...)`

Wrap the driver once and use the returned driver everywhere:

```java
@Listeners(SeleniumAdapter.class)
public class WebTest {
    private final SeleniumAdapter adapter = new SeleniumAdapter();
    private WebDriver driver;

    @BeforeMethod
    public void setUp() {
        driver = adapter.track(new ChromeDriver());
        driver.get("https://example.com/login");      // shown in the test's "BeforeMethod" section
    }

    @Test
    public void login() {
        adapter.step("Log in", () -> {                // one step, the actions as its sub-steps
            driver.findElement(By.id("user")).sendKeys("demo");
            driver.findElement(By.id("password")).sendKeys(secret);   // shown as ••••••
            driver.findElement(By.id("login")).click();
        });
        adapter.step("Open profile", "id: profile",    // a detail shown under the step name
                () -> driver.findElement(By.id("profile")).click());
        adapter.waitFor("dashboard", Duration.ofSeconds(10),
                ExpectedConditions.visibilityOfElementLocated(By.id("dashboard")));
        adapter.screenshot("Dashboard");
    }

    @AfterMethod(alwaysRun = true)
    public void tearDown() {
        driver.quit();
    }
}
```

What gets recorded:

- **Actions as steps**: clicks, typing, clearing, submitting, navigation, frame/window/alert
  switches, `Actions` gestures (hover, drag, double/right click, key presses, scrolling) and
  closed windows, each with its element, locator, URL change and duration. Actions inside
  `step(...)` become that step's sub-steps; nested `step(...)` calls keep their own sub-steps.
- **Configuration methods**: actions in `@BeforeMethod`/`@AfterMethod` (and class, test, suite and
  group configuration methods) appear in a collapsed section of the test, named after the
  annotation (**BeforeMethod**, **AfterClass**); the method name is in the section's tooltip. A failed
  configuration method keeps its steps, screenshot and page details, so a skipped test shows why.
  In the JSON report each one is a step of the test with the annotation as its keyword
  (`@BeforeMethod setUp`).
- **Failures**: when a test fails because an element was never found, the report adds a failed
  "Find element By.id: …" step; when a `WebDriverWait` timed out on a lookup, a "Wait for By.id: …"
  step. Failed tests also get a screenshot, the page URL, title and window size, browser console
  errors (Chromium-based browsers) and the page source.
- **Page load times**: every navigation that loads a new document records `page.load.time` and
  `page.ttfb` metrics, labelled with the URL. Single-page-app route changes are not counted.
- **Browser**: name, version and platform are read from the driver's capabilities and shown in
  the run metadata (all browsers, for cross-browser runs). Each test shows its browser and OS
  under its name and in its Details, and keeps the browser as a tag, e.g. `Chrome 131`.
- **Sensitive data**: typed text is masked for password, one-time-code and card fields, and for
  fields whose name, id or label looks sensitive (`password`, `token`, `otp`, `pin`, `cvv`, plus
  `pulsereport.maskBody.fields`). Credentials and sensitive query parameters (`token`, `code`,
  `access_token`, …) are masked in URLs.

Screenshots are embedded in the report as Base64 by default; with
`pulsereport.screenshots.storage=path` they are written to `pulsereport.screenshots.directory` and shown
from there. Logs and page sources are written under the report folder (`artifacts/`), and videos to
`pulsereport.video.directory` (default `<output>/videos`). The report links files by relative path, so
keep those folders in place relative to the report. The S3 publisher uploads linked files that sit
inside the report folder.

| Key | Values | Default |
| --- | --- | --- |
| `pulsereport.screenshots.mode` | `all`, `failed`, `last`, `none` | `failed` |
| `pulsereport.video.mode` | `always`, `failed`, `none` (needs [ffmpeg](https://ffmpeg.org)) | `none` |
| `pulsereport.video.fps` | 1–30 | `2` |
| `pulsereport.screenshots.storage` | `embed` (Base64 in the report), `path` (files in `pulsereport.screenshots.directory`) | `embed` |
| `pulsereport.screenshots.directory` | folder for screenshot files when `storage=path` | `<output>/artifacts/screenshots` |
| `pulsereport.video.storage` | `path` (file in `pulsereport.video.directory`), `embed` (Base64 in the HTML, up to 50 MB per video and 200 MB in total), `url` (sent to the video uploader, see below) | `path` |
| `pulsereport.video.directory` | folder for recorded videos | `<output>/videos` |
| `pulsereport.selenium.stepDetail` | `full`, `minimal` (no extra browser calls per action; elements are named by locator) | `full` |
| `pulsereport.selenium.maskInputs` | `sensitive`, `all`, `none` | `sensitive` |
| `pulsereport.selenium.failureCapture` | any of `page`, `console`, `source`, or `none` | `page,console,source` |
| `pulsereport.selenium.pageMetrics` | `true`, `false` | `true` |
| `pulsereport.selenium.trackScripts` | record `executeScript` calls as steps | `false` |
| `pulsereport.selenium.autoSteps` | `false`: actions are not steps on their own; only `step(...)`, `waitFor(...)` and failures are | `true` |

See [Configuration](configuration.md) for details. Video frames are captured from the same
browser session; the adapter serializes them with your test's commands, and recording stops at
1 GB of frames per test. Videos are encoded in the background after each test, so neither the
next test nor `driver.quit()` waits for ffmpeg; the report waits for them when the suite ends.
In the report, steps that happened during a recording get a "Play from here" button.

> **Note:** The adapter's stores are **static**, so any `SeleniumAdapter` instance you create in
> test code shares data with the TestNG-registered listener — no singleton plumbing required.

#### Log Lines

`log(...)`, `warn(...)` and `error(...)` write a line into the running step, or into the test
when no step is running, in the order they are written. Route your framework's logger to them to
keep its messages in the report:

```java
selenium.log("Fetched balance: 120");          // Info
selenium.warn("Balance below the limit");      // Warn: shown in amber, fails nothing
selenium.error("Post-test cleanup failed");    // Error: fails the step, the steps around it and the test
```

- An `error(...)` line fails the step it is written in, and the steps around that step, even when
  nothing threw. The innermost failed step gets a screenshot.
- A test that passed (or passed on retry) but wrote an error line is reported as failed, with the
  line as its error message, and counts as failed in the totals. Its TestNG result is unchanged,
  so the build outcome stays TestNG's.
- Written in a configuration method (`@AfterMethod`, `@BeforeMethod`, ...), the line fails that
  method's step and the test it belongs to.
- A step whose only children are log lines shows them as its details; otherwise they are listed
  with its sub-steps.
- Lines are shown as written: don't log passwords, tokens or one-time codes.

#### Videos Stored Elsewhere (MinIO, S3, Selenium Grid)

To keep recordings out of the report folder, register an uploader. Each video PulseReport records is
passed to it after encoding; the report plays the URL it returns, and the local file is deleted:

```java
SeleniumAdapter.setVideoUploader((video, testKey) -> {
    String key = "runs/" + runId + "/" + video.getName();
    minio.uploadObject(UploadObjectArgs.builder().bucket("videos").object(key)
            .filename(video.getAbsolutePath()).contentType("video/mp4").build());
    return "https://minio.example.com/videos/" + key;   // or a presigned URL
});
```

If the upload throws or returns nothing, the local file is kept and linked instead.

Recordings made by something else (Selenium Grid, Selenoid, a cloud provider) can be attached by URL,
as many per test as you like:

```java
adapter.attachVideo("https://minio.example.com/videos/run-42/login.mp4");
adapter.attachVideo("Grid recording", gridVideoUrl, recordingStartedAt);  // start time lines steps up
```

Pass the recording's start time to get "Play from here" buttons on the steps it covers.
`SeleniumTracker.attachVideo(...)` does the same without TestNG, e.g. in Cucumber. A recording is
always attached to the test or scenario, even when attached from `@AfterMethod` or a Cucumber `@After`
hook (the usual place to upload one after the browser closes), so its steps still line up with it.

#### Screenshots and Page Source

```java
adapter.screenshot("After login");    // from the tracked driver, attached to the current step or test
adapter.capturePageSource();
```

#### Browser and Console Logs

Attach browser-level logs, JavaScript console output, or HAR network captures to the current
step or test. Each is written to `<output>/artifacts/<type>/` and shown inline in the report
when it is 1 MB or smaller (larger files are linked). HAR files are shown as a request table;
error lines in logs are highlighted and counted in the test header:

```java
adapter.captureBrowserLogs("browser.log", logContent);
adapter.captureConsoleLogs("console.log", consoleContent);
adapter.captureHarFile("network.har", harContent);
```

#### Browser Information

Usually nothing to do: `track(...)` reads the browser from the driver's capabilities. To
override what the report header shows, call `recordBrowserMetadata(browserName, browserVersion,
platform)`; values given here win over detected ones.

### Example

See [Selenium Example](../examples/selenium-example/) for a complete working project.

---

## Appium Adapter

Extends `SeleniumAdapter` with Appium-specific features for mobile testing.

### Installation

```xml
<dependency>
    <groupId>io.appium</groupId>
    <artifactId>java-client</artifactId>
    <version>10.1.1</version> <!-- automatic steps need 10.0.0 or newer -->
</dependency>
```

### Configuration

```xml
<suite name="Mobile Test Suite">
    <listeners>
        <listener class-name="io.github.pulsereport.adapters.appium.AppiumAdapter"/>
    </listeners>
    <!-- tests -->
</suite>
```

### Features

#### Automatic Steps

Create the driver through the adapter and it records every tap, typed text,
gesture and lookup as a step, like the [Selenium adapter](#selenium-adapter)
does for browser actions:

```java
@Listeners(AppiumAdapter.class)
public class MobileTest {
    private final AppiumAdapter appium = new AppiumAdapter();
    private AndroidDriver driver;

    @BeforeMethod
    public void setup() throws MalformedURLException {
        UiAutomator2Options options = new UiAutomator2Options().setApp("/path/to/app.apk");
        // instead of: new AndroidDriver(url, options)
        driver = appium.createDriver(AndroidDriver.class, new URL("http://localhost:4723"), options);
    }

    @AfterMethod(alwaysRun = true)
    public void teardown() {
        driver.quit();
    }
}
```

- `createDriver` takes the driver class and the arguments of the constructor you
  would otherwise call. It returns a real `AndroidDriver`/`IOSDriver`, so
  Appium-only methods (`activateApp`, `hideKeyboard`, context switching, ...)
  work as before.
- Already create the driver in your own factory (with retries, cloud setup and
  so on)? Keep that code and pass its driver to `trackDriver`. It returns a
  tracked driver of the same class joined to the same session, so no second
  session is started; use it from then on (quitting either one ends the
  session):

  ```java
  driver = appium.trackDriver(new AndroidDriver(url, options));
  ```

  Its `getCapabilities()` answers with the original session's capabilities.
  HTTP settings of the original driver (a custom client config or timeouts) are
  not carried over; use `createDriver` when you need them.
- Steps are named from the element's attributes: `Click Button "Log in"`, with
  the locator in the step details. Android uses `content-desc`, then `text`,
  then `resource-id`; iOS uses `label`, then `name`.
- Text typed into password fields (Android `password=true`, iOS
  `XCUIElementTypeSecureTextField`) is masked, as set by
  `pulsereport.selenium.maskInputs`.
- A failed step gets a screenshot; when the test fails, the page source is
  attached as well. `MobileDriverHolder` is not needed with a tracked driver.
- Each test shows its device, OS version and UDID under its name, and lists them with the
  app in its Details; the report's top bar shows only the platform.
- Set `pulsereport.screenshots.mode=all` for a screenshot after every step
  (the default, `failed`, takes them only for failed steps).
- `appium.log(...)`, `appium.warn(...)` and `appium.error(...)` write log lines into the
  running step; an error line fails the step and the test (see
  [Log Lines](#log-lines)).
- `appium.step("Log in", () -> ...)` and `appium.waitFor(...)` group and name
  steps, and checks made inside a step are listed with it.
- Video works as for browsers (screenshots encoded with ffmpeg; see the
  Selenium video settings).
- Naming each step costs 3 to 4 extra driver calls. Set
  `pulsereport.selenium.stepDetail=minimal` to name steps by locator only.
- Set `pulsereport.appium.autoSteps=false` to record only your own
  `appium.step(...)` and `appium.waitFor(...)` calls. Screenshots, video, the
  device per test and failure evidence keep working, and taps cost no extra
  driver calls. (`pulsereport.selenium.autoSteps` does the same for browsers.)

The automatic steps are built for native app contexts. In a `WEBVIEW` context
elements are still named from their attributes, not from the page.

#### Automatic Failure Capture

Register the driver once per test thread and the adapter automatically attaches
a **failure screenshot** and **page source** when a test fails:

```java
@Listeners(AppiumAdapter.class)
public class MobileTest {
    private AppiumDriver driver;
    
    @BeforeMethod
    public void setup() {
        DesiredCapabilities caps = new DesiredCapabilities();
        caps.setCapability("platformName", "Android");
        caps.setCapability("deviceName", "emulator-5554");
        caps.setCapability("app", "/path/to/app.apk");
        
        driver = new AndroidDriver(
            new URL("http://localhost:4723/wd/hub"), caps);
        MobileDriverHolder.set(driver);   // enable automatic failure capture
    }
    
    @AfterMethod(alwaysRun = true)
    public void teardown() {
        MobileDriverHolder.remove();      // always clean up
        driver.quit();
    }
}
```

#### Recording Steps

Add granular, ordered steps to any mobile test.

**Name-based (explicit test name):**

```java
@Test
public void testLogin() {
    long start = System.currentTimeMillis();
    driver.findElement(By.id("login")).click();
    adapter.recordStep("testLogin", "tap login button",
        System.currentTimeMillis() - start);

    adapter.recordStep("testLogin", "verify dashboard",
        TestStatus.PASSED, 80, "dashboard is visible");
}
```

**Name-free (recommended for shared utilities / loggers):**

When a helper (e.g. a logger or a `BasePage` action) doesn't know the test name,
use the name-free overload — the current test is resolved automatically from the
thread-local context set by the TestNG listener:

```java
adapter.recordStep("tap login button");                       // current test, PASSED
adapter.recordStep("tap login", TestStatus.FAILED, 40, "wrong screen");
```

> **How steps attach to the right test:** the adapter's step/artifact/metric
> stores and the per-thread test key are **static**. This means every adapter
> instance — the TestNG-created listener *and* any instance your code creates
> (e.g. `new AppiumAdapter()` inside a logger) — shares the same data. So a step
> recorded from a utility lands on the same test the listener is reporting on.
> You do **not** need a singleton; register the adapter normally via testng.xml
> (`<listener class-name="...AppiumAdapter"/>`) and call the capture methods from
> any instance.

#### Screen Recording (Video)

How the video is stored is **configurable** via `pulsereport.video.storage`:

| Mode | `captureVideo` 3rd arg | Report behavior |
| ---- | ---------------------- | --------------- |
| `path` (default) | local/hosted file path | inline `<video>` streaming from the path |
| `url` | external URL (Minio, S3, …) | inline `<video>` streaming from the URL |
| `embed` | raw Base64 video | bytes embedded in the HTML (self-contained, larger) |

```properties
# pulsereport.properties
pulsereport.video.storage=path   # or url, embed
```

```java
driver.startRecordingScreen();
// ... test actions ...
String base64 = driver.stopRecordingScreen();
// path mode: save to disk, pass the path
adapter.captureVideo("testLogin", "login-recording.mp4", "videos/testLogin.mp4");
// url mode: upload, pass the URL
// adapter.captureVideo("testLogin", "login-recording.mp4", minioUrl);
// embed mode: pass the base64 directly
// adapter.captureVideo("testLogin", "login-recording.mp4", base64);
```

The report renders an inline `<video>` player in all modes. Attaching in an
`@AfterMethod` captures the recording for both passed and failed tests.

#### Crash / ANR Reports

```java
String crashLog = // ... read from logcat crash buffer / iOS crash logs
adapter.captureCrashReport("testLogin", "crash.log", crashLog);
```

#### Session Metadata (Device per Test)

Tests in one run can use different devices, so the report header shows only the
platform (`Android`, `iOS`, or `Android, iOS`). The device, OS version and UDID are shown
under each test's name; those, the app and the automation name are listed in its **Details**.

With `createDriver` or `trackDriver` this happens automatically. With a driver
you create yourself and don't track, record it after creating the driver; it applies to every test that
thread runs from then on:

```java
@BeforeMethod
public void setUp() {
    driver = new AndroidDriver(url, options);
    adapter.recordSessionMetadata(MobileSessionMetadata.fromCapabilities(driver.getCapabilities()));
}
```

`MobileSessionMetadata.builder()` sets the same fields by hand (for example the
app version or the Appium server version, which the capabilities don't carry).

#### Device Health Metrics

```java
adapter.recordDeviceHealth("testLogin", 85, 512.0); // battery %, memory MB
```

#### Manual Capture

All manual capture methods remain available: `captureScreenshot`,
`captureAppLogs`, `captureDeviceInfo`, `capturePageSource`.

#### App Performance Metrics

```java
@Test
public void testAppLaunch() {
    long start = System.currentTimeMillis();
    
    driver.launchApp();
    
    // Wait for app to be ready
    WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    wait.until(d -> d.findElement(By.id("main-screen")).isDisplayed());
    
    long launchTime = System.currentTimeMillis() - start;
    adapter.recordAppLaunchTime("testAppLaunch", launchTime);
}
```

---

## REST-assured Adapter

A standalone REST-assured filter that captures HTTP request/response data for reporting. It works independently — no TestNG dependency required — making it compatible with TestNG, Cucumber/JUnit, or any other test runner.

> **Note:** Sensitive header masking is enabled by default. The `Authorization`, `X-API-Key`, `Cookie`, and `Set-Cookie` headers are masked as `***REDACTED***` in captured artifacts. See [Configuration](#configuration-options) to customize.

### Installation

```xml
<dependency>
    <groupId>io.rest-assured</groupId>
    <artifactId>rest-assured</artifactId>
    <version>5.4.0</version>
</dependency>
```

### Registration

#### Option 1: Global filter (Recommended for Cucumber / JUnit)

Register the adapter as a global REST-assured filter in a `@Before` hook:

```java
import io.github.pulsereport.adapters.restassured.RestAssuredAdapter;
import io.restassured.RestAssured;
import io.cucumber.java.Before;

public class Hooks {
    @Before
    public void setUp() {
        RestAssured.filters(new RestAssuredAdapter());
    }
}
```

#### Option 2: With custom configuration

```java
import io.github.pulsereport.config.ReporterConfig;

ReporterConfig config = ReporterConfig.builder()
    .maskSensitiveData(true)
    .maskHeaderFields("Authorization,X-API-Key,Cookie,Set-Cookie,X-Custom-Secret")
    .build();

RestAssured.filters(new RestAssuredAdapter(config));
```

#### Option 3: With TestNG

`RestAssuredAdapter` is a REST-assured `Filter`, not a TestNG listener. Register `TestNGAdapter` as the listener; it attaches every exchange the filter captures to the test that was running:

```xml
<suite name="API Test Suite">
    <listeners>
        <listener class-name="io.github.pulsereport.adapters.testng.TestNGAdapter"/>
    </listeners>
    <!-- tests -->
</suite>
```

```java
@BeforeClass
public void setUp() {
    RestAssured.filters(new RestAssuredAdapter());
}
```

### Where Captures Go

Every exchange (and every artifact or metric added by hand) goes to whatever is running on the thread when the call is made:

| Call made in | Lands in |
|---|---|
| A `@Test` method | A step of its own, e.g. **GET /users/1**, holding the request and response |
| `@BeforeMethod` / `@BeforeClass` | A call step inside the method's **BeforeMethod** / **BeforeClass** section, on the next test |
| `@AfterMethod` | A call step inside the **AfterMethod** section, on the test that just finished |
| A Cucumber step | That step (the Gherkin step already names the action) |
| A Cucumber `@Before` / `@After` hook | The hook's **Before** / **After** section on the scenario |
| A Cucumber `@BeforeStep` / `@AfterStep` hook | The step that follows / the step it followed |

In TestNG tests, the response checks and assertions made after a call are listed with that call, so each request shows what was verified about it.

Metrics (`recordResponseTime`, `addMetric`, ...) go to the running test or scenario. A configuration method or hook that made no calls adds nothing to the report. Selenium actions follow the same rules, so a step that drives the browser and calls the API shows both.

Outside of any test (no TestNG or Cucumber adapter running on the thread), captures are kept under the test name you pass, for `RestAssuredAdapter.getArtifacts(name)` and `getMetrics(name)`.

### Features

#### Automatic Request/Response Capture

```java
public class ApiTest {
    
    @BeforeClass
    public void setup() {
        RestAssured.baseURI = "https://api.example.com";
        RestAssured.filters(new RestAssuredAdapter());
    }
    
    @Test
    public void testGetUser() {
        given()
            .pathParam("id", 1)
        .when()
            .get("/users/{id}")
        .then()
            .statusCode(200)
            .body("name", notNullValue());
        
        // Request and response automatically captured
    }
}
```

#### Manual Request/Response Logging

```java
@Test
public void testCreateUser() {
    String requestBody = "{ \"name\": \"John\", \"email\": \"john@example.com\" }";
    
    Response response = given()
        .contentType("application/json")
        .body(requestBody)
    .when()
        .post("/users")
    .then()
        .statusCode(201)
    .extract()
        .response();
    
    // Capture request
    Artifact requestArtifact = Artifact.builder()
        .name("create-user-request.json")
        .type("http-request")
        .content(requestBody)
        .mimeType("application/json")
        .timestamp(Instant.now())
        .build();
    
    adapter.addArtifact("testCreateUser", requestArtifact);
    
    // Capture response
    Artifact responseArtifact = Artifact.builder()
        .name("create-user-response.json")
        .type("http-response")
        .content(response.asString())
        .mimeType("application/json")
        .timestamp(Instant.now())
        .build();
    
    adapter.addArtifact("testCreateUser", responseArtifact);
}
```

#### Response Time Metrics

```java
@Test
public void testApiPerformance() {
    Response response = given()
        .when()
            .get("/users")
        .then()
            .statusCode(200)
        .extract()
            .response();
    
    long responseTime = response.getTime();
    
    Metric metric = Metric.builder()
        .name("api.response.time")
        .value(responseTime)
        .unit("ms")
        .timestamp(Instant.now())
        .build();
    
    adapter.addMetric("testApiPerformance", metric);
}
```

#### Authentication

```java
@Test
public void testWithAuth() {
    given()
        .auth()
            .basic("username", "password")
    .when()
        .get("/secure-endpoint")
    .then()
        .statusCode(200);
    
    // Authentication details captured (credentials masked)
}
```

#### Duration Formatting

Response durations are automatically formatted in human-readable units (e.g., `245ms`, `1.2s`, `2m 15s`) instead of always showing raw milliseconds.

### Configuration Options

In the PulseReport configuration file (`pulsereport.properties`):

```properties
# Sensitive data masking (enabled by default; see configuration.md
# for the full masking reference, including body, XML, and token masking)
pulsereport.maskSensitiveData=true
pulsereport.maskHeaders.enabled=true
pulsereport.maskHeaders.fields=Authorization,X-API-Key,Cookie,Set-Cookie
pulsereport.maskBody.enabled=true
pulsereport.maskBody.fields=password,secret,token,access_token,refresh_token,id_token,client_secret,api_key,apiKey,authorization
pulsereport.maskBody.maskTokens=true
pulsereport.maskXml.enabled=true
```

### Example

See [API Example](../examples/api-example/) for a complete working project.

---

## Cucumber Adapter

The Cucumber adapter integrates PulseReport with Cucumber JVM for BDD test reporting. It maps Gherkin features, scenarios, and steps to PulseReport's data model.

### Registration

Register the adapter as a Cucumber plugin. Choose one of these methods:

**Option 1: `@ConfigurationParameter` on a JUnit Platform suite** (recommended)

This is the approach used by the [Cucumber Example](../examples/cucumber-example/):
the runner class is the single canonical source for engine configuration.

```java
import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.FEATURES_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;

@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key = FEATURES_PROPERTY_NAME, value = "classpath:features")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "com.example.steps")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME,
        value = "io.github.pulsereport.adapters.cucumber.CucumberAdapter")
public class CucumberRunner { }
```

**Option 2: `junit-platform.properties`** (alternative — see warning)

```properties
cucumber.plugin=io.github.pulsereport.adapters.cucumber.CucumberAdapter
```

> **Warning — risk of double execution:** when using a `@Suite` runner with
> `@SelectClasspathResource`, do **not** also define `cucumber.features` /
> `cucumber.glue` / `cucumber.plugin` in `junit-platform.properties`. The
> Cucumber engine merges property-based feature selectors with the suite's
> selector, causing every scenario to be discovered and executed **twice**.
> The project's cucumber-example removed these properties from
> `junit-platform.properties` for exactly this reason.

**Option 3: `@CucumberOptions` annotation** (legacy TestNG/JUnit 4 runner)

```java
@CucumberOptions(
    plugin = {"io.github.pulsereport.adapters.cucumber.CucumberAdapter"},
    features = "classpath:features",
    glue = "com.example.steps"
)
public class CucumberRunner { }
```

**Option 4: CLI**

```bash
--plugin io.github.pulsereport.adapters.cucumber.CucumberAdapter
```

### Maven Dependency

```xml
<dependency>
    <groupId>io.github.pulsereport</groupId>
    <artifactId>pulsereport</artifactId>
    <version>${version}</version>
</dependency>

<!-- Cucumber (bring your own version) -->
<dependency>
    <groupId>io.cucumber</groupId>
    <artifactId>cucumber-java</artifactId>
    <version>7.15.0</version>
</dependency>
```

> **Note:** PulseReport declares Cucumber as a `provided` dependency — you must include your own Cucumber version.

### Data Model Mapping

| Gherkin Concept | PulseReport Model | Details |
| ----------------- | ------------------- | --------- |
| Feature | `TestSuite` | Feature name becomes suite name; file path in `secondaryText` |
| Scenario | `TestCase` | `bddType = "scenario"` |
| Scenario Outline | `TestCase` | `bddType = "scenario_outline"` |
| Step | `TestStep` | Includes keyword, name, status, duration |
| Assertion in a step | `TestStep.assertions` | `AssertionResult` with message, expected, actual, status |
| Background | `TestCase.backgroundSteps` | Background steps are attached to each scenario |
| Tags | `TestCase.tags` / `TestSuite.tags` | Feature tags propagate to suite; scenario tags to test case |

### Features

- **Automatic step tracking** — All Given/When/Then steps are captured with individual pass/fail status
- **Background step separation** — Background steps appear in a dedicated section per scenario
- **Scenario Outline support** — Each example row generates a separate test case
- **Feature-level grouping** — Tests are grouped by `.feature` file into suites
- **Data tables and doc strings** — Step arguments are captured and displayed in reports
- **Parallel execution support** — Thread-safe via `ThreadLocal` scenario context
- **Step-level artifacts** — HTTP artifacts captured by `RestAssuredAdapter` are automatically routed to the currently executing step (see below)
- **Assertion capture** — Every JUnit, TestNG, Hamcrest and AssertJ assertion and every REST Assured response check in a step or hook is listed under it, passing or failing, with no change to your step code (see below)

### Assertion Capture

You don't need to change your step definitions. Plain assertion calls are recorded on the step that runs them:

```java
@Then("the response status should be {int}")
public void statusShouldBe(int expected) {
    assertEquals(expected, response.statusCode(), "Login API status code");
}
```

The report lists each assertion under its step. Each entry shows the message, the method, the expected and actual values, and, for a failure, the library's error text. If any assertion in a step failed, its list opens automatically.

The TestNG adapter captures assertions too, so this works the same in TestNG, Selenium and REST Assured suites. Each assertion goes to whatever was running when it was evaluated:

| Assertion made in | Listed under |
| --- | --- |
| A Cucumber step | That step |
| A Cucumber `@Before` / `@After` hook | The hook's **Before** / **After** section |
| A Cucumber `@BeforeStep` / `@AfterStep` hook | The step that follows / the step it followed |
| A TestNG `@Test` method | The step it followed: the last browser action, REST call, mobile step or `step(...)` before it. Assertions made before any step go to the test's **Assertions** section |
| TestNG `@BeforeMethod` / `@AfterMethod` (and the other configuration methods) | The call or action it followed inside the method's **BeforeMethod** / **AfterMethod** section, else that section |
| Inside `SeleniumTracker.step("…", () -> …)` / `adapter.step(…)` | That step |

**Supported libraries:**

| Library | What is captured | Notes |
| --- | --- | --- |
| JUnit 5 | `org.junit.jupiter.api.Assertions` | Assertions inside `assertAll` are listed individually |
| JUnit 4 | `org.junit.Assert` | |
| TestNG | `org.testng.Assert` | Also covers `SoftAssert`, which delegates to `Assert` |
| Hamcrest | `org.hamcrest.MatcherAssert.assertThat` | The matcher description is shown as the expected value |
| AssertJ | Every check in a fluent chain: `assertThat(name).as("user name").isNotNull().startsWith("A")` is two entries | The `as(...)` text is the message. Soft assertions are listed as they are made. Checks inside `satisfies(...)` and similar are listed individually |
| REST Assured | Response checks after `then()`: `statusCode`, `statusLine`, `contentType`, `header(s)`, `cookie(s)`, `body`, `time`, `spec` | The actual value is read from the response. `body("id", equalTo(1), "name", equalTo("Ann"))` is one entry per path, and only the path that failed is marked failed |

**How it works.** When the adapter starts, it attaches a small Byte Buddy Java agent. The agent adds tracking code to the classes above so that each assertion call is recorded with its arguments and its result. Only the outermost call is recorded: a library calling its own overloads doesn't produce extra entries. If recording fails for any reason, the assertion itself behaves exactly as before.

**Recommended: load the agent at JVM startup.** If you don't, the adapter attaches the agent while tests are already running. On JDK 21 and later that makes the JVM print `WARNING: A Java agent has been loaded dynamically`. A library can't hide this warning, because the JVM prints it itself ([JEP 451](https://openjdk.org/jeps/451)). OpenJDK also plans to block attaching agents at runtime by default ([draft JEP 8388877](https://openjdk.org/jeps/8388877)). No release has done so yet, and no target release has been set. When it does happen, capture switches itself off: the adapter logs a warning, your tests still run, and the report has no assertion lists. Loading the agent at startup avoids both problems. Mockito asks for the same setup:

```xml
<!-- Exposes the jar's location as ${io.github.pulsereport:pulsereport:jar} -->
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-dependency-plugin</artifactId>
    <executions>
        <execution>
            <goals>
                <goal>properties</goal>
            </goals>
        </execution>
    </executions>
</plugin>
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-surefire-plugin</artifactId>
    <configuration>
        <argLine>-javaagent:${io.github.pulsereport:pulsereport:jar}</argLine>
    </configuration>
</plugin>
```

If you'd rather keep runtime attach and only hide the warning, use `<argLine>-XX:+EnableDynamicAgentLoading</argLine>` instead.

**Limitations:**

- **Values, not source code.** The report shows the values that were passed. For example, `assertTrue(user.isActive())` is shown as expected `true`, actual `true`. A message such as `assertTrue(user.isActive(), "user is active")` makes the entry readable.
- **Not covered:** REST Assured's older `expect().statusCode(200).when().get(...)` style (use `then()`), and assertion libraries not listed above.
- **Threads.** Assertions on a thread started during a step (directly, or by an executor created in the step) are listed under that step until it ends. Threads that already existed, and the shared fork/join pool used by parallel streams and `CompletableFuture`, are not captured: they serve other tests too.

To turn capture off, set `pulsereport.assertions.capture=false` in `pulsereport.properties`, or pass `-Dpulsereport.assertions.capture=false`.

### Attaching Artifacts to Steps

Step-level attachment is **implicit**: `CucumberAdapter` exposes a per-thread
artifact buffer via `CucumberStepContext.currentStepArtifacts` while a step is
executing, and `RestAssuredAdapter.addArtifact` checks that buffer first — so
HTTP request/response artifacts land on the current step automatically, with no
extra code in your step definitions:

```java
import io.github.pulsereport.adapters.restassured.RestAssuredAdapter;
import io.restassured.RestAssured;
import io.cucumber.java.Before;
import io.cucumber.java.en.When;

public class Hooks {
    @Before
    public void setUp() {
        RestAssured.filters(new RestAssuredAdapter());
    }
}

public class ApiSteps {
    @When("I call the API")
    public void iCallTheApi() {
        given().when().get("/api/users").then().statusCode(200);
        // Request/response artifacts are attached to this step automatically
    }
}
```

Advanced: to attach a custom artifact to the current step, add it to the public
buffer `CucumberStepContext.currentStepArtifacts.get()` (non-`null` while a step
is executing on the current thread):

```java
import io.github.pulsereport.adapters.cucumber.CucumberStepContext;
import io.github.pulsereport.core.model.Artifact;
import java.util.List;

@When("I call the API")
public void iCallTheApi() {
    // ... your step logic ...
    
    List<Artifact> stepArtifacts = CucumberStepContext.currentStepArtifacts.get();
    if (stepArtifacts != null) {  // null when no Cucumber step is active
        stepArtifacts.add(Artifact.builder()
            .name("POST /api/users")
            .type("http-request")
            .content("POST /api/users\nContent-Type: application/json\n\n{\"name\":\"John\"}")
            .mimeType("text/plain")
            .build());
    }
}
```

### Combining with REST-assured Adapter

For API testing with Cucumber, register the REST-assured adapter as a global filter:

```java
import io.github.pulsereport.adapters.restassured.RestAssuredAdapter;
import io.restassured.RestAssured;
import io.cucumber.java.Before;

@Before
public void setUp() {
    RestAssured.filters(new RestAssuredAdapter());
}
```

HTTP request/response artifacts captured by the REST-assured filter are automatically attached to the current BDD step. Sensitive headers (`Authorization`, `X-API-Key`, `Cookie`, `Set-Cookie`) are masked by default.

### Combining with Selenium

Track the driver with `SeleniumTracker` (no TestNG needed). Browser actions in a step
definition become sub-steps of that Gherkin step, actions in `@Before`/`@After` hooks are listed in
"Before"/"After" sections of the scenario, and a failing step gets the failed lookup, a screenshot and the page
details:

```java
import io.github.pulsereport.adapters.selenium.SeleniumTracker;

@Before
public void openBrowser() {
    driver = SeleniumTracker.track(new ChromeDriver());
}

@When("I log in as {string}")
public void logIn(String user) {
    driver.findElement(By.id("user")).sendKeys(user);
    driver.findElement(By.id("login")).click();
}
```

`SeleniumTracker.step(...)`, `waitFor(...)`, `screenshot(...)` and `capturePageSource()` work
the same as on `SeleniumAdapter`. Video recording and the `last` screenshot mode need the TestNG
`SeleniumAdapter`.

### Report Output

On test run completion, the adapter generates:

- `target/pulsereport/test-report.html` — Interactive HTML report with BDD step display
- `target/pulsereport/test-report.json` — Machine-readable JSON

### Configuration

The Cucumber adapter auto-detects `pulsereport.properties` from the working directory, `src/main/resources/`, or the classpath — no client-side configuration code is needed. To customize the output directory, set `pulsereport.output.directory` in that file, or override it with a system property (highest precedence):

```bash
mvn test -Dpulsereport.output.directory=custom/output/path
```

Precedence: `-Dpulsereport.output.directory` system property > `pulsereport.properties` value > default `target/pulsereport`.

---

## Adapter Comparison

| Feature | TestNG | Selenium | Appium | REST-assured |
| --------- | -------- | ---------- | -------- | -------------- |
| Test Results | ✅ | ✅ | ✅ | ✅ |
| Timing Metrics | ✅ | ✅ | ✅ | ✅ |
| Screenshots | ❌ | ✅ Auto (`track`) + Manual | ✅ Auto (on failure) | ❌ |
| Steps | ✅ Manual | ✅ Auto (`track`) + Manual | ✅ Manual | ❌ |
| Video Recording | ❌ | ✅ (`track` + ffmpeg) | ✅ | ❌ |
| Crash / ANR Reports | ❌ | ❌ | ✅ | ❌ |
| Page Source | ❌ | ❌ | ✅ Auto (on failure) | ❌ |
| Session Metadata | ❌ | ✅ Browser | ✅ Device/App | ❌ |
| Device Health | ❌ | ❌ | ✅ | ❌ |
| Page Metrics | ❌ | ✅ | ✅ | ❌ |
| Request/Response | ❌ | ❌ | ❌ | ✅ Auto |
| Device Info | ❌ | ✅ | ✅ | ❌ |
| Custom Artifacts | ✅ | ✅ | ✅ | ✅ |
| Custom Metrics | ✅ | ✅ | ✅ | ✅ |

---

## Best Practices

### 1. Choose the Right Adapter

- **Unit/Integration Tests**: Use `TestNGAdapter`
- **Web UI Tests**: Use `SeleniumAdapter`
- **Mobile Tests**: Use `AppiumAdapter`
- **API Tests**: Use `RestAssuredAdapter`

### 2. Clean Up Resources

Always close drivers and connections in `@AfterMethod` or `@AfterClass`:

```java
@AfterMethod
public void teardown() {
    if (driver != null) {
        driver.quit();
    }
}
```

### 3. Use Descriptive Test Names

```java
@Test(description = "Verify user can login with valid credentials")
public void testValidLogin() {
    // Clear intent from description
}
```

### 4. Capture Context on Failure

```java
@Test
public void testWithContext() {
    try {
        // Test logic
    } catch (AssertionError e) {
        // Capture additional context on failure
        capturePageSource();
        captureLogs();
        throw e;
    }
}
```

### 5. Limit Artifact Size

Large artifacts can slow down report generation:

```java
// Good: Capture essential data
Artifact screenshot = captureScreenshot();

// Bad: Capture entire video (MB in size)
Artifact video = captureFullVideo(); // Avoid unless necessary
```

---

## Troubleshooting

### Adapter Not Capturing Tests

**Problem**: Tests run but no report is generated.

**Solution**: Verify adapter is registered in `testng.xml` or via `@Listeners`.

### Screenshots Not Captured (Selenium/Appium)

**Problem**: Tests run but screenshots are missing.

**Solution**:

- **Selenium** — screenshots are automatic only for drivers wrapped with
  `adapter.track(driver)`, and only as `pulsereport.screenshots.mode` allows
  (default: failures). `adapter.screenshot(name)` takes one on demand
  (see [Screenshots and Page Source](#screenshots-and-page-source)).
- **Appium** — automatic failure capture requires registering the driver with
  `MobileDriverHolder.set(driver)` in setup (and `MobileDriverHolder.remove()`
  in teardown).

### Request/Response Not Captured (REST-assured)

**Problem**: API tests run but request/response not in report.

**Solution**: Enable logging:

```properties
pulsereport.restassured.logging.request=true
pulsereport.restassured.logging.response=true
```

### Memory Issues with Large Suites

**Problem**: OutOfMemoryError when running many tests.

**Solution**: Use streaming aggregator:

```properties
pulsereport.aggregator.type=streaming
pulsereport.aggregator.streaming.flushInterval=100
```

---

## Next Steps

- [Configuration Reference](configuration.md) - Customize adapter behavior
- [Output Formats](output-formats.md) - View captured data in reports
- [Integrations](integrations.md) - Publish reports to external systems
- [Complete Examples](../examples/) - Working example projects
