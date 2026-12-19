# Larkfield Health — take-home data (product)

Larkfield Health is a fictional company. All data here is synthetic; no real people are represented.

The data covers 8 weeks, 2026-10-05 to 2026-11-29. All timestamps are UTC, in ISO-8601 format.

## Files

### `data/members.csv` — one row per member
| Field | Description |
| --- | --- |
| member_id | Member identifier |
| client_id | The employer or health plan that offers the program to the member (see `clients.csv`) |
| program | `WEIGHT`, `GLP1` (GLP-1 medication support) or `GI` (gut health) |
| enrolled_at | When the member enrolled |
| status | `active`, `terminated` (no longer eligible through their employer) or `deleted` (account deleted) |
| status_changed_at | When the status last changed; blank if it never changed |
| timezone | The member's IANA time zone, as captured at enrollment |
| device_os | `ios` or `android` |

### `data/clients.csv` — one row per employer or health plan
| Field | Description |
| --- | --- |
| client_id | Client identifier |
| name | Client name |
| launch_date | When the client's program launched |

### `data/coach_assignments.csv` — one row per assignment of a member to a coach
| Field | Description |
| --- | --- |
| member_id | Member identifier |
| coach_id | Coach identifier |
| effective_from | When the assignment started |

### `data/app_events.csv` — one row per member action in the app
| Field | Description |
| --- | --- |
| member_id | Member identifier |
| event_type | `APP_OPEN`, `PUSH_OPENED`, `MEAL_LOGGED`, `WEIGHT_LOGGED`, `WATER_LOGGED`, `LESSON_COMPLETED` or `CHAT_MESSAGE_SENT` |
| occurred_at | When it happened |

### `data/messages.csv` — one row per chat message
| Field | Description |
| --- | --- |
| message_id | Message identifier |
| thread_id | Conversation identifier; each member has one thread with their coach and one with the AI assistant |
| member_id | The member in the conversation |
| sender_type | `member`, `coach` or `ai_assistant` |
| sent_at | When it was sent |

### `data/outreach_log.csv` — one row per message or call already sent to a member
| Field | Description |
| --- | --- |
| member_id | Member identifier |
| source_system | `campaigns`, `ai_assistant`, `coach`, `clinical_ops` or `transactional` |
| channel | `email`, `sms`, `push`, `in_app` or `call` |
| category | `marketing`, `engagement`, `clinical` or `transactional` |
| template_id | The message template used |
| sent_at | When it was sent |

### `data/consent_events.csv` — one row per change to a member's contact preferences
| Field | Description |
| --- | --- |
| member_id | Member identifier |
| channel | `email`, `sms`, `push` or `call` |
| event | `opt_in` or `opt_out` |
| occurred_at | When the change happened |
| source | Where the change came from |

## Contact-policy service (stub)

Another team owns Larkfield's contact-policy service. This folder includes a local stand-in so you can call it. You can't change its behaviour.

Run it (Python 3.9 or later, no dependencies):

```
python3 policy_stub/server.py --data ./data --port 8080
```

`POST /check` with a JSON body:

```json
{"member_id": "M00042", "channel": "sms", "category": "engagement", "send_at": "2026-11-29T16:00:00Z"}
```

`channel` is one of `email`, `sms`, `push`, `in_app`. `category` is one of `marketing`, `engagement`, `clinical`, `transactional`.

Response:

```json
{"decision": "allow"}
{"decision": "block", "reason": "frequency_limit"}
```

Possible reasons: `member_not_active`, `opted_out`, `timezone_unknown`, `quiet_hours`, `frequency_limit`.

An `allow` counts as a send: the service assumes the message will go out. Like any network service, it can occasionally return an error.
