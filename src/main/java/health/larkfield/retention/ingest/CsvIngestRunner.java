package health.larkfield.retention.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

/** Loads the extract once at startup and keeps the summary for the status endpoint. */
@Component
@RequiredArgsConstructor
@Slf4j
public class CsvIngestRunner implements ApplicationRunner {

    private final CsvIngestService ingestService;
    private final AtomicReference<CsvIngestService.IngestSummary> summary = new AtomicReference<>();

    @Override
    public void run(ApplicationArguments args) {
        summary.set(ingestService.ingestAll());
    }

    public CsvIngestService.IngestSummary summary() {
        return summary.get();
    }
}
