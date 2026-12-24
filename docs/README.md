# Tayyar documentation

Tayyar is a local Docker portfolio MVP. GitHub Pages serves these static documents. The full-stack application runs in the isolated demo or the separate development environment.

## Start here

| Need | Reference |
| --- | --- |
| Understand the complete system | [Engineering Handbook (PDF)](Tayyar-Software-Engineering-Handbook.pdf), [Markdown source](Tayyar-Software-Engineering-Handbook.md), [engineering cheat sheet](Tayyar-Engineering-Cheat-Sheet.md) |
| Run the four workspaces | [Guided demo](../demo/README.md), [Docker developer and runtime guide](docker-deployment-readiness.md), [frontend development](../frontend/README.md) |
| Study the architecture | [Module boundaries](portfolio/architecture.md), [data model](portfolio/data-model.md), [sequences](portfolio/sequences.md) |
| Study business rules | [Checkout](checkout.md), [order lifecycle](order-lifecycle.md), [restaurant operations](order-operations.md), [driver operations](driver-operations.md), [identity](identity.md) |
| Review the known boundary | [MVP acceptance](qa/mvp-acceptance.md), [verified evidence](portfolio/verification.md), [retention design](audit/data-retention-design.md) |

## Verification

The maintained workflows are [Application CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/ci.yml), [Docker demo](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/portfolio-demo.yml), and [Container verification](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/container-verification.yml). The container workflow keeps the lockfile audit, runtime scans and read-only smoke, and pull-request builder scans. It contains no cloud jobs. Use revision-specific Actions runs as evidence of a check.

The [load-test suite](../load-tests/README.md) is a separate synthetic workload. It keeps the fixtures, sanitization tests, measurement scripts and retained summaries. Its [baseline](module-21-local-load-baseline.md) and [query tuning evidence](module-22-evidence-driven-performance.md) describe their measurement constraints.

## Historical evidence

[Audit findings and references](audit/audit-report.md), the [remediation tracker](audit/remediation.md), and the [release-candidate report](audit/release-candidate-review.md) record earlier revisions. They may mention issues or tools that do not describe the current system. Obsolete deployment instructions and superseded raw scanner captures are recoverable via the pinned links from those reports.

The retired [AWS design and scripts](https://github.com/AhmedMagdy-GH/Tayyar/tree/131ead22dd10ade19bf9f967f9d3bd6fc8729230/infra/aws) and [operations proposal](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/aws-operations.md) remain in Git history. They are not part of local setup or current CI.
