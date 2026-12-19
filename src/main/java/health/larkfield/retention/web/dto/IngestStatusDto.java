package health.larkfield.retention.web.dto;

import lombok.Builder;

@Builder
public record IngestStatusDto(
        int clients,
        int members,
        int coachAssignments,
        int appEvents,
        int messages,
        int outreachRecords,
        int consentEvents,
        long loadMillis,
        boolean contactPolicyReachable,
        long policyChecksMade,
        long policyRetriesMade) {
}
