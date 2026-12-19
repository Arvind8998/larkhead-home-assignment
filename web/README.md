# Coach web view

Next.js 15 (App Router) + TypeScript + axios. Talks to the Spring Boot API over HTTP; it has
no database or server-side data of its own.

```bash
npm install
cp .env.local.example .env.local     # NEXT_PUBLIC_API_BASE_URL=http://localhost:8081
npm run dev                          # http://localhost:3000
```

The API must be running on port 8081, and the contact-policy stub on 8080 if you want the
outreach page to do anything live. Without the API, every page shows a readable error naming
the URL it could not reach rather than a stack trace.

```
src/
  app/
    page.tsx                  All coaches, the day's shape, why today's calls are on the list
    coach/[coachId]/page.tsx  One coach's morning list
    outreach/page.tsx         Trigger a run; what policy allowed, blocked and why
    clients/page.tsx          Engagement per client, for the renewal conversation
  components/CallRow.tsx      One call: who, why, how to open, and the arithmetic
  lib/api.ts                  axios client and typed calls
  lib/types.ts                Mirrors the API's DTOs
```

Three things the UI is deliberately doing:

- **Every row explains itself.** The reason, the window countdown, and a disclosure showing
  each factor in the priority. A coach who disagrees with a row can say exactly where.
- **The omissions are visible.** Each coach's page ends with everyone they are *not* being
  asked to call, counted and categorised. A list whose exclusions are hidden is one a coach
  has to second-guess.
- **Empty slots are explained, not filled.** When only ten members clear the bar, the page
  says so and says why, rather than padding to thirty.

The DTO types in `lib/types.ts` are hand-written rather than generated from the OpenAPI
document at `/v3/api-docs`. Seven endpoints did not justify the generator; past a dozen it
would.
