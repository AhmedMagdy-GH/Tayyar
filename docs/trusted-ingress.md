# Trusted ingress and authentication limits

This reference documents the tested production security profile and former AWS proxy assumptions. The active portfolio uses loopback Compose, where rate limiting uses the direct peer and ignores untrusted forwarding headers. The former cloud topology is not a setup requirement.

This reference documents the tested production security profile and former AWS proxy assumptions. The active portfolio uses loopback Compose, where rate limiting uses the direct peer and ignores untrusted forwarding headers. The former cloud topology is not a setup requirement.

For the approved single-proxy topology, terminate HTTPS at the Application Load Balancer and expose the application on one origin. Restrict task ingress to the ALB security group, with tasks and PostgreSQL in private subnets. The database allows traffic only from the application and migration workload identities. Private networking and task security groups enforce direct-access prevention for the whole service.

Enable ALB X-Forwarded-For append mode and leave client port preservation disabled. Set TAYYAR_TRUSTED_ALB_SUBNET_CIDRS to the explicit subnet CIDRs of the approved ALB network interfaces. Production startup rejects missing or invalid trust configuration. Keep Spring forwarded-header processing disabled. The authentication rate limiter canonicalizes only the rightmost numeric address from a trusted peer. It rejects missing or ambiguous forwarding fields in that path. Local direct access derives limits from the transport peer and ignores untrusted forwarding headers. Keep the cookie Secure and use the existing CSRF and same-origin rules. [AWS ALB forwarding behavior](https://docs.aws.amazon.com/elasticloadbalancing/latest/application/x-forwarded-headers.html)

Backend replicas already use an atomic PostgreSQL upsert for the authentication rate counters. Point all replicas within one environment at the same application database. Login retains both its client and account-email quotas. No extra rate-limit store is required. WAF is a separate perimeter control with a separately approved capacity budget.

Staging acceptance must verify ALB attributes and security group reachability, successful IPv4 and IPv6 access, independent budgets for separate clients, a shared budget for a client across replicas, safe rejection of ambiguous or untrusted forwarding information, and HTTPS redirect, session, and CSRF behavior. These requirements describe the historical threat model. The portfolio makes no live ingress or staging claim.
