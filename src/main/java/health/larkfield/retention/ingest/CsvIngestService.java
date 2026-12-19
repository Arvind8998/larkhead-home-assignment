package health.larkfield.retention.ingest;

import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.ConsentAction;
import health.larkfield.retention.domain.enums.EventType;
import health.larkfield.retention.domain.enums.MemberStatus;
import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.enums.Program;
import health.larkfield.retention.domain.enums.SenderType;
import health.larkfield.retention.domain.enums.SourceSystem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Loads the eight weeks of CSV extracts into the in-memory database at startup.
 *
 * <p>Reference tables go through JPA; the three large event tables go through batched JDBC,
 * because loading roughly 250,000 rows one entity at a time is slow enough to be felt on
 * every restart. At the volumes the brief anticipates this whole class is a stand-in for
 * reading from the warehouse — nothing downstream depends on the data arriving as CSV.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CsvIngestService {

    private final LarkfieldProperties properties;
    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public IngestSummary ingestAll() {
        Path dir = Path.of(properties.getIngest().getDataDirectory());
        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException(
                    "Data directory not found: " + dir.toAbsolutePath()
                            + ". Set larkfield.ingest.data-directory to the folder holding the CSVs.");
        }
        long start = System.currentTimeMillis();

        int clients = loadClients(dir.resolve("clients.csv"));
        int members = loadMembers(dir.resolve("members.csv"));
        int assignments = loadCoachAssignments(dir.resolve("coach_assignments.csv"));
        int events = loadAppEvents(dir.resolve("app_events.csv"));
        int messages = loadMessages(dir.resolve("messages.csv"));
        int outreach = loadOutreach(dir.resolve("outreach_log.csv"));
        int consent = loadConsent(dir.resolve("consent_events.csv"));

        long millis = System.currentTimeMillis() - start;
        IngestSummary summary = new IngestSummary(
                clients, members, assignments, events, messages, outreach, consent, millis);
        log.info("Loaded Larkfield extract in {} ms: {}", millis, summary);
        return summary;
    }

    // ---------------------------------------------------------------- reference tables

    private int loadClients(Path file) {
        List<Object[]> rows = new ArrayList<>();
        readCsv(file, row -> rows.add(new Object[]{
                row.get("client_id"),
                row.get("name"),
                parseDate(row.get("launch_date"))
        }));
        batch("insert into client (client_id, name, launch_date) values (?, ?, ?)", rows,
                (ps, r) -> {
                    ps.setString(1, (String) r[0]);
                    ps.setString(2, (String) r[1]);
                    if (r[2] == null) {
                        ps.setNull(3, Types.DATE);
                    } else {
                        ps.setDate(3, java.sql.Date.valueOf((LocalDate) r[2]));
                    }
                });
        return rows.size();
    }

    private int loadMembers(Path file) {
        List<Object[]> rows = new ArrayList<>();
        readCsv(file, row -> rows.add(new Object[]{
                row.get("member_id"),
                row.get("client_id"),
                Program.valueOf(row.get("program").trim().toUpperCase()),
                parseInstant(row.get("enrolled_at")),
                MemberStatus.valueOf(row.get("status").trim().toUpperCase()),
                parseInstant(row.get("status_changed_at")),
                blankToNull(row.get("timezone")),
                blankToNull(row.get("device_os"))
        }));
        batch("""
                insert into member
                  (member_id, client_id, program, enrolled_at, status, status_changed_at, timezone, device_os)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, rows, (ps, r) -> {
            ps.setString(1, (String) r[0]);
            ps.setString(2, (String) r[1]);
            ps.setString(3, ((Program) r[2]).name());
            ps.setTimestamp(4, Timestamp.from((Instant) r[3]));
            ps.setString(5, ((MemberStatus) r[4]).name());
            setNullableTimestamp(ps, 6, (Instant) r[5]);
            ps.setString(7, (String) r[6]);
            ps.setString(8, (String) r[7]);
        });
        return rows.size();
    }

    private int loadCoachAssignments(Path file) {
        List<Object[]> rows = new ArrayList<>();
        readCsv(file, row -> rows.add(new Object[]{
                row.get("member_id"),
                row.get("coach_id"),
                parseInstant(row.get("effective_from"))
        }));
        batch("insert into coach_assignment (member_id, coach_id, effective_from) values (?, ?, ?)",
                rows, (ps, r) -> {
                    ps.setString(1, (String) r[0]);
                    ps.setString(2, (String) r[1]);
                    ps.setTimestamp(3, Timestamp.from((Instant) r[2]));
                });
        return rows.size();
    }

    // ---------------------------------------------------------------- event tables

    private int loadAppEvents(Path file) {
        List<Object[]> rows = new ArrayList<>();
        readCsv(file, row -> rows.add(new Object[]{
                row.get("member_id"),
                EventType.valueOf(row.get("event_type").trim().toUpperCase()),
                parseInstant(row.get("occurred_at"))
        }));
        batch("insert into app_event (member_id, event_type, occurred_at) values (?, ?, ?)",
                rows, (ps, r) -> {
                    ps.setString(1, (String) r[0]);
                    ps.setString(2, ((EventType) r[1]).name());
                    ps.setTimestamp(3, Timestamp.from((Instant) r[2]));
                });
        return rows.size();
    }

    private int loadMessages(Path file) {
        List<Object[]> rows = new ArrayList<>();
        readCsv(file, row -> rows.add(new Object[]{
                row.get("message_id"),
                row.get("thread_id"),
                row.get("member_id"),
                SenderType.valueOf(row.get("sender_type").trim().toUpperCase()),
                parseInstant(row.get("sent_at"))
        }));
        batch("""
                insert into chat_message (message_id, thread_id, member_id, sender_type, sent_at)
                values (?, ?, ?, ?, ?)
                """, rows, (ps, r) -> {
            ps.setString(1, (String) r[0]);
            ps.setString(2, (String) r[1]);
            ps.setString(3, (String) r[2]);
            ps.setString(4, ((SenderType) r[3]).name());
            ps.setTimestamp(5, Timestamp.from((Instant) r[4]));
        });
        return rows.size();
    }

    private int loadOutreach(Path file) {
        List<Object[]> rows = new ArrayList<>();
        readCsv(file, row -> rows.add(new Object[]{
                row.get("member_id"),
                SourceSystem.valueOf(row.get("source_system").trim().toUpperCase()),
                Channel.fromWire(row.get("channel")).orElseThrow(
                        () -> new IllegalArgumentException("Unknown channel: " + row.get("channel"))),
                MessageCategory.valueOf(row.get("category").trim().toUpperCase()),
                blankToNull(row.get("template_id")),
                parseInstant(row.get("sent_at"))
        }));
        batch("""
                insert into outreach_record
                  (member_id, source_system, channel, category, template_id, sent_at)
                values (?, ?, ?, ?, ?, ?)
                """, rows, (ps, r) -> {
            ps.setString(1, (String) r[0]);
            ps.setString(2, ((SourceSystem) r[1]).name());
            ps.setString(3, ((Channel) r[2]).name());
            ps.setString(4, ((MessageCategory) r[3]).name());
            ps.setString(5, (String) r[4]);
            ps.setTimestamp(6, Timestamp.from((Instant) r[5]));
        });
        return rows.size();
    }

    private int loadConsent(Path file) {
        List<Object[]> rows = new ArrayList<>();
        readCsv(file, row -> rows.add(new Object[]{
                row.get("member_id"),
                Channel.fromWire(row.get("channel")).orElseThrow(
                        () -> new IllegalArgumentException("Unknown channel: " + row.get("channel"))),
                ConsentAction.valueOf(row.get("event").trim().toUpperCase()),
                parseInstant(row.get("occurred_at")),
                blankToNull(row.get("source"))
        }));
        batch("""
                insert into consent_event (member_id, channel, action, occurred_at, source)
                values (?, ?, ?, ?, ?)
                """, rows, (ps, r) -> {
            ps.setString(1, (String) r[0]);
            ps.setString(2, ((Channel) r[1]).name());
            ps.setString(3, ((ConsentAction) r[2]).name());
            ps.setTimestamp(4, Timestamp.from((Instant) r[3]));
            ps.setString(5, (String) r[4]);
        });
        return rows.size();
    }

    // ---------------------------------------------------------------- plumbing

    private void readCsv(Path file, Consumer<Map<String, String>> rowHandler) {
        if (!Files.isReadable(file)) {
            throw new IllegalStateException("Expected CSV not found: " + file.toAbsolutePath());
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8);
             CSVReaderHeaderAware csv = new CSVReaderHeaderAware(reader)) {
            Map<String, String> row;
            long lineNumber = 1;
            while ((row = csv.readMap()) != null) {
                lineNumber++;
                try {
                    rowHandler.accept(row);
                } catch (RuntimeException e) {
                    throw new IllegalStateException(
                            "Could not read %s line %d: %s".formatted(file.getFileName(), lineNumber, e.getMessage()), e);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalStateException("Failed reading " + file.toAbsolutePath(), e);
        }
    }

    private void batch(String sql, List<Object[]> rows, RowBinder binder) {
        int batchSize = properties.getIngest().getBatchSize();
        for (int from = 0; from < rows.size(); from += batchSize) {
            List<Object[]> slice = rows.subList(from, Math.min(from + batchSize, rows.size()));
            jdbcTemplate.batchUpdate(sql, slice, slice.size(), binder::bind);
        }
    }

    @FunctionalInterface
    private interface RowBinder {
        void bind(PreparedStatement ps, Object[] row) throws SQLException;
    }

    private static void setNullableTimestamp(PreparedStatement ps, int index, Instant value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.TIMESTAMP);
        } else {
            ps.setTimestamp(index, Timestamp.from(value));
        }
    }

    static Instant parseInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return OffsetDateTime.parse(raw.trim()).toInstant();
    }

    static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return LocalDate.parse(raw.trim());
    }

    static String blankToNull(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }

    public record IngestSummary(int clients, int members, int coachAssignments, int appEvents,
                                int messages, int outreachRecords, int consentEvents, long millis) {
    }
}
