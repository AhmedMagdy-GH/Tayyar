# Initial AWS Frankfurt cost estimate

This illustrative on-demand subtotal uses 730 hours per month and the proposed eu-central-1 region. It is for sizing review before approval and does not authorize any spend. Recalculate when workload, retention, and recovery-region inputs are known.

| Component | Staging assumptions | Monthly staging USD | Production assumptions | Monthly production USD |
| --- | --- | ---: | --- | ---: |
| ECS Linux x86 Fargate | One 0.25 vCPU / 0.5 GB frontend and one 0.5 vCPU / 1 GB backend | 31.09 | Two tasks per service | 62.17 |
| PostgreSQL compute | One db.t4g.medium, Single-AZ | 54.02 | db.t4g.medium, Multi-AZ | 108.77 |
| PostgreSQL gp3 | 30 GB, Single-AZ | 4.11 | 30 GB, Multi-AZ | 8.22 |
| Application Load Balancer | One ALB and one average LCU | 25.55 | One ALB and one average LCU | 25.55 |
| NAT gateway hours | One gateway | 37.96 | Two gateways | 75.92 |
| **Base subtotal** | | **152.73** | | **280.63** |

The scenario excludes NAT data processing, internet and inter-region transfer, public IPv4 addresses, WAF web ACL and request charges, ECR storage/scanning, Secrets Manager, KMS, CloudWatch logs and metrics, snapshots and cross-region backups, Lambda sampling, build minutes, tax, and currency conversion. Measure usage for these categories before committing to a budget. The 90-day backup copy cost depends on measured changed-block volume, retention and the approved destination. Capture both test environments and disallow public provisioning until the actual two-environment estimate is approved. [AWS Pricing Calculator](https://calculator.aws/) · [Amazon VPC pricing](https://aws.amazon.com/vpc/pricing/) · [AWS Backup pricing](https://aws.amazon.com/backup/pricing/) · [AWS WAF pricing](https://aws.amazon.com/waf/pricing/)

Regional rates used for the subtotal were read from the AWS Fargate, ELB and RDS Price Lists dated December 10–15, 2026. The NAT estimate uses the Frankfurt public rate of USD 0.052 per gateway hour. [Fargate regional catalog](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonECS/current/eu-central-1/index.json) · [ELB regional catalog](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AWSELB/current/eu-central-1/index.json) · [RDS regional catalog](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonRDS/current/eu-central-1/index.json) · [NAT Frankfurt rate](https://clowdey.ai/aws-bill/vpc/natgateway-hours/)
