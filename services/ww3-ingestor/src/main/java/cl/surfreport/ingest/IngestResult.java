package cl.surfreport.ingest;

import java.util.List;

public record IngestResult(String runAt, int spotCount, int publishedMessages, List<String> errors) {}

