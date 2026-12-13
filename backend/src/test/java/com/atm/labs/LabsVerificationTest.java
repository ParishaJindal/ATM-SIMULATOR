package com.atm.labs;

import com.atm.database.DatabaseConnection;
import com.atm.labs.collections.Student;
import com.atm.labs.collections.StudentRecordManager;
import com.atm.labs.executors.CallableFutureDemo;
import com.atm.labs.executors.ExecutorServiceDemo;
import com.atm.labs.filehandling.GenericsFileHandlingDemo;
import com.atm.labs.functional.Employee;
import com.atm.labs.functional.LambdaDemo;
import com.atm.labs.generics.Box;
import com.atm.labs.jdbc.JdbcConnectionDemo;
import com.atm.labs.jdbc.JdbcCrudDemo;
import com.atm.labs.jdbc.JdbcStatementCrudDemo;
import com.atm.labs.jdbc.LabDatabaseHelper;
import com.atm.labs.jdbc.MetadataDemo;
import com.atm.labs.jdbc.PreparedStatementDemo;
import com.atm.labs.jdbc.ResultSetMappingDemo;
import com.atm.labs.streams.CollectorsDemo;
import com.atm.labs.streams.StreamApiDemo;
import com.atm.labs.synchronization.ProducerConsumerDemo;
import com.atm.labs.synchronization.RaceConditionDemo;
import com.atm.labs.synchronization.SynchronizedBlockDemo;
import com.atm.labs.threads.ThreadControlDemo;
import com.atm.labs.threads.ThreadCreationDemo;
import com.atm.labs.threads.ThreadLifecycleDemo;
import com.atm.labs.transactions.TransactionManagementDemo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("VaultX Labs 1-60 Verification Test Suite")
public class LabsVerificationTest {

    @BeforeAll
    static void initDatabase() {
        DatabaseConnection.initializeDatabase();
    }

    @Test
    @DisplayName("Labs 1-3: StudentRecordManager CRUD, uniqueness, and Comparator sorting")
    void testCollectionsStudentRecordManager() {
        StudentRecordManager mgr = new StudentRecordManager();
        assertTrue(mgr.addStudent(new Student(101, "Aarav", 82.0)));
        assertTrue(mgr.addStudent(new Student(102, "Diya", 95.0)));
        assertFalse(mgr.addStudent(new Student(101, "Duplicate ID", 70.0)));
        assertFalse(mgr.addStudent(new Student(103, "Aarav", 70.0)));

        assertEquals("Diya", mgr.searchById(102).orElseThrow().getName());
        assertTrue(mgr.updateStudent(101, "Aarav S", 99.0));
        assertEquals(101, mgr.sortByMarks(true).get(0).getRollNo());

        assertTrue(mgr.deleteStudent(102));
        assertTrue(mgr.searchById(102).isEmpty());
    }

    @Test
    @DisplayName("Labs 4-6: ThreadCreationDemo runs Thread subclass and Runnable concurrently")
    void testThreadCreationDemo() throws Exception {
        List<String> logs = ThreadCreationDemo.runConcurrentDemo(4);
        assertEquals(8, logs.size());
        assertTrue(logs.stream().anyMatch(s -> s.contains("[extends Thread]")));
        assertTrue(logs.stream().anyMatch(s -> s.contains("[implements Runnable]")));
    }

    @Test
    @DisplayName("Labs 7-9: ThreadControlDemo verifies sleep, join ordering, and interrupt")
    void testThreadControlDemo() throws Exception {
        ThreadControlDemo.ControlResult res = ThreadControlDemo.runControlSequence();
        assertTrue(res.thirdThreadInterrupted);
        int t1End = res.events.indexOf("T1-END");
        int t2End = res.events.indexOf("T2-END");
        assertTrue(t1End >= 0 && t2End > t1End);
        assertTrue(res.events.contains("T3-INTERRUPTED"));
    }

    @Test
    @DisplayName("Labs 10-12: ThreadLifecycleDemo observes states, daemon flag, and priorities")
    void testThreadLifecycleDemo() throws Exception {
        ThreadLifecycleDemo.LifecycleReport report = ThreadLifecycleDemo.runLifecycleObservation();
        assertTrue(report.observedStates.containsAll(Set.of(
                Thread.State.NEW,
                Thread.State.RUNNABLE,
                Thread.State.TERMINATED
        )));
        assertTrue(report.observedStates.contains(Thread.State.TIMED_WAITING)
                || report.observedStates.contains(Thread.State.WAITING));
        assertTrue(report.daemonConfigured);
        assertEquals(Thread.MAX_PRIORITY, report.highPriorityValue);
        assertEquals(Thread.MIN_PRIORITY, report.lowPriorityValue);
    }

    @Test
    @DisplayName("Labs 13-15: RaceConditionDemo synchronized account produces exact total")
    void testRaceConditionSynchronized() throws Exception {
        int expected = 6 * 1500;
        assertEquals(expected, RaceConditionDemo.runSynchronizedSimulation(6, 1500));
    }

    @Test
    @DisplayName("Labs 16-18: SynchronizedBlockDemo protects independent tasks accurately")
    void testSynchronizedBlockDemo() throws Exception {
        SynchronizedBlockDemo.FineGrainedService service = new SynchronizedBlockDemo.FineGrainedService();
        Thread t1 = new Thread(() -> {
            for (int i = 0; i < 10; i++) service.updateLedger(50);
        });
        Thread t2 = new Thread(() -> {
            for (int i = 0; i < 10; i++) service.recordAuditLog();
        });
        t1.start();
        t2.start();
        t1.join();
        t2.join();
        assertEquals(1500, service.getLedgerBalance());
        assertEquals(10, service.getAuditCount());
    }

    @Test
    @DisplayName("Labs 19-21: ProducerConsumerDemo transfers all bounded buffer items safely")
    void testProducerConsumerDemo() throws Exception {
        List<String> consumed = ProducerConsumerDemo.runSimulation(10, 3);
        assertEquals(10, consumed.size());
        assertEquals("TX-PACKET-1", consumed.get(0));
        assertEquals("TX-PACKET-10", consumed.get(9));
    }

    @Test
    @DisplayName("Labs 22-27: ExecutorService, Callable/Future, and ScheduledExecutorService")
    void testExecutorsAndCallables() throws Exception {
        List<String> poolRecords = ExecutorServiceDemo.runFixedPoolTasks(3, 6);
        assertEquals(6, poolRecords.size());

        CallableFutureDemo.CalculationResults calc = CallableFutureDemo.runCalculations(5, 9, 10);
        assertEquals(120, calc.factorial);
        assertEquals(81, calc.square);
        assertEquals(55, calc.sum);
        assertTrue(calc.scheduledTaskRan);
    }

    @Test
    @DisplayName("Labs 28-46: Complete JDBC Statement, PreparedStatement, Menu CRUD, Mapping & Metadata")
    void testJdbcLabsEndToEnd() throws Exception {
        // Labs 28-30: DriverManager + Statement
        List<Student> basic = JdbcConnectionDemo.runBasicStatementDemo();
        assertEquals(2, basic.size());

        try (Connection conn = LabDatabaseHelper.getConnection()) {
            LabDatabaseHelper.clearLabStudentsTable(conn);

            // Labs 31-33: executeUpdate & executeQuery
            assertEquals(1, JdbcStatementCrudDemo.insertStudent(conn, new Student(10, "Meera", 88.0, "Java")));
            assertEquals(1, JdbcStatementCrudDemo.updateStudentMarks(conn, 10, 92.0));
            assertEquals(92.0, JdbcStatementCrudDemo.selectAllStudents(conn).get(0).getMarks());
            assertEquals(1, JdbcStatementCrudDemo.deleteStudent(conn, 10));

            // Labs 34-36: PreparedStatement & SQL injection safety
            assertEquals(1, PreparedStatementDemo.insertPrepared(conn, new Student(201, "Sid", 89.5, "SQL")));
            assertTrue(PreparedStatementDemo.searchByIdPrepared(conn, 201).isPresent());
            assertEquals(1, PreparedStatementDemo.updateMarksPrepared(conn, 201, "Java 21", 94.0));
            assertEquals(0, PreparedStatementDemo.searchByNamePrepared(conn, "' OR '1'='1").size());
            assertTrue(PreparedStatementDemo.unsafeConcatenatedLookupCount(conn, "' OR '1'='1") >= 1);

            // Labs 37-39: Menu CRUD
            LabDatabaseHelper.clearLabStudentsTable(conn);
            JdbcCrudDemo crud = new JdbcCrudDemo();
            String script = String.join("\n",
                    "1", "301", "Ishaan", "Java", "85.0",
                    "2",
                    "3", "301",
                    "4", "301", "Ishaan", "Java 21", "91.0",
                    "5", "301",
                    "6"
            ) + "\n";
            crud.runMenuLoop(conn, new Scanner(new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8))));
            assertTrue(crud.displayAllStudents(conn).isEmpty());

            // Labs 40-42: ResultSet -> ArrayList<Student> mapping
            PreparedStatementDemo.insertPrepared(conn, new Student(401, "Devika", 93.5, "Design"));
            ArrayList<Student> mapped = ResultSetMappingDemo.fetchStudentsAsObjects(conn);
            assertEquals(1, mapped.size());
            assertEquals("Devika", mapped.get(0).getName());

            // Labs 43-46: ResultSetMetaData & DatabaseMetaData
            MetadataDemo.MetadataSnapshot meta = MetadataDemo.inspectMetadata(conn);
            assertEquals(4, meta.columnCount);
            assertTrue(meta.columnsWithTypes.containsKey("student_id")
                    || meta.columnsWithTypes.containsKey("STUDENT_ID"));
            assertNotNull(meta.dbProductName);
            assertFalse(meta.tables.isEmpty());
        }
    }

    @Test
    @DisplayName("Labs 47-49: TransactionManagementDemo commit and rollback integrity")
    void testTransactionCommitAndRollback() throws Exception {
        try (Connection conn = LabDatabaseHelper.getConnection()) {
            TransactionManagementDemo.ensureAndResetLabAccounts(conn);

            assertTrue(TransactionManagementDemo.executeTwoStepTransfer(conn, 1, 2, 1000.00, false));
            assertEquals(new BigDecimal("4000.00"), TransactionManagementDemo.getBalance(conn, 1));
            assertEquals(new BigDecimal("3000.00"), TransactionManagementDemo.getBalance(conn, 2));

            assertFalse(TransactionManagementDemo.executeTwoStepTransfer(conn, 1, 2, 1500.00, true));
            assertEquals(new BigDecimal("4000.00"), TransactionManagementDemo.getBalance(conn, 1));
            assertEquals(new BigDecimal("3000.00"), TransactionManagementDemo.getBalance(conn, 2));
        }
    }

    @Test
    @DisplayName("Labs 50-57: Lambdas, Stream API operations, and Collectors analytics")
    void testLambdasStreamsAndCollectors() {
        List<Employee> sample = LambdaDemo.createSampleEmployees();
        List<Employee> asc = LambdaDemo.sortWithAnonymousComparator(sample);
        List<Employee> desc = LambdaDemo.sortWithLambdaComparator(sample);
        assertEquals("Priya Menon", asc.get(0).getName());
        assertEquals("Rohan Das", desc.get(0).getName());

        StreamApiDemo.StreamReport sr = StreamApiDemo.runAllStreamOperations();
        assertEquals(List.of(20, 30, 40, 50), sr.distinctSortedTopNumbers);
        assertEquals(List.of(30, 40, 50), sr.skippedNumbers);
        assertEquals(3, sr.highEarnerCount);
        assertEquals("Manish", sr.lowestPaid.orElseThrow().getName());
        assertEquals("Zoya", sr.highestPaid.orElseThrow().getName());
        assertEquals("Asha", sr.firstEngineeringName.orElseThrow());
        assertTrue(sr.hasSixFigureSalary);
        assertEquals(sr.totalPayrollViaLoop, sr.totalPayrollViaStream, 0.001);

        CollectorsDemo.AnalyticsSnapshot cs = CollectorsDemo.computeStudentAnalytics(CollectorsDemo.sampleStudents(), 40.0);
        assertEquals(5, cs.namesList.size());
        assertEquals(Set.of("Java", "SQL", "Networks"), cs.coursesSet);
        assertEquals(2L, cs.countsByCourse.get("Java"));
        assertEquals(4, cs.passFailPartition.get(true).size());
        assertEquals(1, cs.passFailPartition.get(false).size());
        assertEquals(94.5, cs.marksStats.getMax(), 0.001);
        assertEquals(34.0, cs.marksStats.getMin(), 0.001);
    }

    @Test
    @DisplayName("Labs 58-60: Generics Box<T> and CSV BufferedReader/BufferedWriter integration")
    void testGenericsAndFileHandling() throws Exception {
        Box<String> strBox = new Box<>();
        strBox.store("VaultX");
        assertEquals("VaultX", strBox.get());

        Box<Integer> intBox = new Box<>();
        intBox.store(60);
        assertEquals(60, intBox.get());

        Box<Student> studentBox = new Box<>();
        studentBox.store(new Student(1, "Aarav", 90.0));
        assertEquals("Aarav", studentBox.get().getName());

        Path dir = Files.createTempDirectory("lab60-test-");
        Path inCsv = dir.resolve("in.csv");
        Path outCsv = dir.resolve("out.csv");

        Files.writeString(inCsv,
                "rollNo,name,course,marks\n101,Aarav,Java,80.0\ninvalid,row,bad,x\n102,Diya,SQL,95.0\n",
                StandardCharsets.UTF_8);

        ArrayList<Student> loaded = GenericsFileHandlingDemo.readStudentsFromCsv(inCsv);
        assertEquals(2, loaded.size());

        assertTrue(GenericsFileHandlingDemo.searchAndUpdateStudent(loaded, 101, 91.5).isPresent());
        GenericsFileHandlingDemo.writeStudentsToCsv(outCsv, loaded);

        List<String> lines = Files.readAllLines(outCsv, StandardCharsets.UTF_8);
        assertEquals(3, lines.size());
        assertTrue(lines.get(1).contains("91.50"));
    }
}
