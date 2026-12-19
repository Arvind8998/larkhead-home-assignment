/** Mirrors the DTOs the Spring API returns. Kept hand-written and small rather than
 *  generated from the OpenAPI document: the surface is seven endpoints, and a generated
 *  client would be more machinery than the thing it replaces. */

export type Program = 'WEIGHT' | 'GLP1' | 'GI';

export type ReasonCode =
  | 'NEVER_ACTIVATED'
  | 'SILENT_IN_FRAGILE_WEEK'
  | 'WINDOW_CLOSING'
  | 'AWAITING_COACH_REPLY'
  | 'AUTOMATION_EXHAUSTED'
  | 'UNREACHABLE_BY_AUTOMATION'
  | 'CLINICAL_CHECK_IN'
  | 'SLIPPING';

export interface MemberSummary {
  memberId: string;
  clientId: string;
  clientName: string;
  program: Program;
  programLabel: string;
  tenureDays: number;
  enrolledAt: string;
  timezone?: string;
  deviceOs?: string;
  daysSinceLastActivity?: number;
  lastActivityAt?: string;
  activeDaysLast7: number;
  activeDaysLast14: number;
  trackingActionsLast7: number;
  automatedTouchesLast14: number;
  daysSinceCoachCall?: number;
  awaitingCoachReply: boolean;
  daysAwaitingReply?: number;
  heldOut: boolean;
}

export interface ScoreFactor {
  label: string;
  detail: string;
  multiplier: number;
  contribution: number;
}

export interface CallCandidate {
  rank: number;
  member: MemberSummary;
  score: number;
  lapseRisk: number;
  reachability: number;
  reasonCode: ReasonCode;
  reasonHeadline: string;
  reasonDetail: string;
  daysLeftInWindow?: number;
  clinicalHandling: boolean;
  suggestedOpener: string;
  factors: ScoreFactor[];
}

export interface NotCalledSummary {
  steady: number;
  atRiskHandedToAutomation: number;
  beyondRecovery: number;
  inMeasurementHoldout: number;
}

export interface MorningList {
  coachId: string;
  date: string;
  callCapacity: number;
  caseloadSize: number;
  callThreshold: number;
  spareCapacity: number;
  calls: CallCandidate[];
  nextInLine: CallCandidate[];
  notCalled: NotCalledSummary;
}

export interface CoachSummary {
  coachId: string;
  caseloadSize: number;
  callsToday: number;
  atRiskNotCalled: number;
  urgentCount: number;
}

export interface DayOverview {
  date: string;
  activeMembers: number;
  coaches: number;
  callCapacityPerCoach: number;
  totalCallCapacity: number;
  callsScheduled: number;
  inRecoverableWindow: number;
  beyondRecovery: number;
  steady: number;
  neverActivated: number;
  withoutTimezone: number;
  callsByReason: Record<string, number>;
}

export interface TimelineEntry {
  at: string;
  kind: 'app' | 'message' | 'outreach';
  detail: string;
}

export interface MemberDetail {
  member: MemberSummary;
  coachId: string;
  assessment: CallCandidate;
  recentActivity: TimelineEntry[];
}

export interface OutreachRun {
  id: number;
  targetDate: string;
  startedAt: string;
  finishedAt?: string;
  dryRun: boolean;
  candidatesConsidered: number;
  plansMade: number;
  outcomeCounts: Record<string, number>;
  policyBlockReasons: Record<string, number>;
  engineSuppressionReasons: Record<string, number>;
  channelCounts: Record<string, number>;
  templateCounts: Record<string, number>;
}

export interface ClientEngagement {
  clientId: string;
  clientName: string;
  activeMembers: number;
  engagedLast7Days: number;
  engagementRateLast7Days: number;
  engagedLast14Days: number;
  engagementRateLast14Days: number;
  atRisk: number;
  inMeasurementHoldout: number;
}

export interface IngestStatus {
  members: number;
  appEvents: number;
  messages: number;
  outreachRecords: number;
  consentEvents: number;
  loadMillis: number;
  contactPolicyReachable: boolean;
  policyChecksMade: number;
  policyRetriesMade: number;
}
