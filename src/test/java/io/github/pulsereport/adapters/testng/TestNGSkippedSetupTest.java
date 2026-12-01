package io.github.pulsereport.adapters.testng;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testng.ITestResult;
import org.testng.TestNG;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.xml.XmlSuite;

import io.github.pulsereport.adapters.selenium.SeleniumTracker;
import io.github.pulsereport.core.aggregator.TestResultAggregator;
import io.github.pulsereport.core.model.TestStep;

/** Setup goes on the test TestNG skipped after it, not on the next test that runs. */
class TestNGSkippedSetupTest {

    @TempDir
    File reportDir;

    /** Keeps each test's steps as it finishes, by method name (the end of the suite clears them). */
    private static final class RecordingAdapter extends TestNGAdapter {
        final Map<String, List<TestStep>> stepsByMethod = new ConcurrentHashMap<>();
        private final TestResultAggregator keys = new TestResultAggregator();

        @Override
        public void onTestSuccess(ITestResult result) {
            super.onTestSuccess(result);
            keep(result);
        }

        @Override
        public void onTestFailure(ITestResult result) {
            super.onTestFailure(result);
            keep(result);
        }

        @Override
        public void onTestSkipped(ITestResult result) {
            super.onTestSkipped(result);
            keep(result);
        }

        private void keep(ITestResult result) {
            stepsByMethod.put(result.getMethod().getMethodName(), recordedSteps(keys.getTestKey(result)));
        }
    }

    /** Starts a session for the class; the first test's data provider then fails. */
    public static class FailingDataFixture {
        @BeforeClass
        public void startSession() {
            SeleniumTracker.step("Start driver", () -> { });
        }

        @DataProvider
        public Object[][] accounts() {
            throw new IllegalStateException("no test data");
        }

        @org.testng.annotations.Test(dataProvider = "accounts", priority = 1)
        public void firstTest(String account) {
        }

        @org.testng.annotations.Test(priority = 2)
        public void secondTest() {
        }
    }

    /** Logs in before each test; the login before the first test fails. */
    public static class FailingLoginFixture {
        @BeforeMethod
        public void login(Method test) {
            SeleniumTracker.step("Open app", () -> { });
            if (test.getName().equals("firstTest")) {
                throw new IllegalStateException("login failed");
            }
        }

        @org.testng.annotations.Test(priority = 1)
        public void firstTest() {
        }

        @org.testng.annotations.Test(priority = 2)
        public void secondTest() {
        }
    }

    @BeforeEach
    void setUp() {
        System.setProperty("pulsereport.output.directory", reportDir.getAbsolutePath());
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("pulsereport.output.directory");
    }

    @Test
    void setupGoesOnATestSkippedBeforeItStarted() {
        // TestNG skips a test whose data provider fails without calling onTestStart for it
        RecordingAdapter adapter = run(FailingDataFixture.class);

        assertEquals(List.of("@BeforeClass startSession PASSED null"), describe(adapter.stepsByMethod.get("firstTest")),
                "the skipped test shows the setup that ran for it");
        assertEquals(List.of(), describe(adapter.stepsByMethod.get("secondTest")),
                "the next test does not inherit it");
    }

    @Test
    void failedSetupGoesOnTheSkippedTestNotTheNextOne() {
        RecordingAdapter adapter = run(FailingLoginFixture.class);

        assertEquals(List.of("@BeforeMethod login FAILED login failed"), describe(adapter.stepsByMethod.get("firstTest")),
                "the skipped test shows the setup that failed");
        assertEquals(List.of("@BeforeMethod login PASSED null"), describe(adapter.stepsByMethod.get("secondTest")),
                "the next test shows only its own setup");
    }

    private static RecordingAdapter run(Class<?> fixture) {
        RecordingAdapter adapter = new RecordingAdapter();
        TestNG testng = new TestNG(false);
        testng.setUseDefaultListeners(false);
        testng.setConfigFailurePolicy(XmlSuite.FailurePolicy.CONTINUE); // later tests run their own setup
        testng.setTestClasses(new Class<?>[] {fixture});
        testng.addListener(adapter);
        testng.run();
        return adapter;
    }

    private static List<String> describe(List<TestStep> steps) {
        return steps.stream()
                .map(s -> s.getKeyword() + " " + s.getName() + " " + s.getStatus() + " " + s.getErrorMessage())
                .toList();
    }
}
