# Tayyar technical presentation

**Audience:** Engineering interviewers and hiring teams. **Duration:** approximately 6–8 minutes plus questions. Use a clean layout, one takeaway per slide and the actual [screenshots](../../demo/README.md#screenshots-from-the-working-application).

| Slide | Visual | Speaking points |
| --- | --- | --- |
| 1. Tayyar at a glance | Four-workspace screenshots | A full-stack food-delivery marketplace for customers, restaurant teams, drivers and platform administrators. |
| 2. System boundaries | [Architecture diagram](architecture.md) | Java 21, Spring Boot, React/TypeScript, PostgreSQL. Modular monolith with domain-owned services and a shared transaction boundary. |
| 3. Transactional checkout | [Checkout sequence](sequences.md) | Server-authoritative quote, permanent idempotency, row locks, immutable snapshots and all-or-nothing commit. Explain the lost-response retry. |
| 4. Cash delivery and security | [Purchase ERD](data-model.md) and delivery sequence | Scoped staff permissions, assignment constraints, audited order/payment transitions, atomic delivery and collectible balance. |
| 5. Working demonstration | Customer → restaurant → admin → driver → delivered order | Use one fictional 145 EGP order and show the state visible from each workspace. |
| 6. Engineering evidence | [Test and metrics table](verification.md) | 330 backend and 153 frontend tests; four image scans with zero HIGH/CRITICAL findings at the accepted milestone; 33.7% smaller initial JS and 96% lower rendered assignment-control upper bound. |
| 7. Delivery readiness | [Release evidence](verification.md) and repository link | Pinned Docker builds, CI, migrations and synthetic demo. Production AWS, operational load and restore evidence remain future prerequisites. |

## Discussion prompts

- Why use a modular monolith for financial consistency?
- What happens when two checkouts race, a driver uses a stale version, or a restaurant rejects an order?
- How does the system protect tenant data and avoid duplicate cash effects?
- What evidence would be needed to operate the application in production?

For expanded answers, use the [technical interview guide](interview-guide.md). Keep the distinction between the verified application and its infrastructure design explicit.
