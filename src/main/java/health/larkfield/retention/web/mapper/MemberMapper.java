package health.larkfield.retention.web.mapper;

import health.larkfield.retention.domain.enums.Program;
import health.larkfield.retention.engagement.EngagementSnapshot;
import health.larkfield.retention.web.dto.MemberSummaryDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

/**
 * Snapshot to wire format.
 *
 * <p>The web view never sees an entity. Entities carry a database shape and a lazy-loading
 * contract that has no business crossing an HTTP boundary, and the snapshot is the thing the
 * scoring actually ran on — so the view and the score can never disagree about what was true.
 */
@Mapper(componentModel = "spring")
public interface MemberMapper {

    @Mapping(target = "programLabel", source = "program", qualifiedByName = "programLabel")
    MemberSummaryDto toSummary(EngagementSnapshot snapshot);

    @Named("programLabel")
    default String programLabel(Program program) {
        if (program == null) {
            return null;
        }
        return switch (program) {
            case WEIGHT -> "Weight management";
            case GLP1 -> "GLP-1 medication support";
            case GI -> "Gut health";
        };
    }
}
