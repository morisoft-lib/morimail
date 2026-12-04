# API Coverage — Amazon SES API v2 (Phase 10, SES transport)

> Full coverage by default. Opt-outs are explicit, reasoned decisions. Sources: REQUIREMENTS.md (Out of Scope, Future Requirements SESF-01 to SESF-03), 10-CONTEXT.md, spec Rule 0 (the library sends one mail; batching, campaigns and setup belong to the consumer or the owner).

| capability | decision | reason |
|---|---|---|
| SendEmail Simple content: from, to, cc, bcc, reply-to, subject, html, text | INTEGRATE | |
| SendEmail Simple content: attachments and inline images (BASE64) | INTEGRATE | |
| SendEmail and common error responses mapped to the four categories | INTEGRATE | |
| Signature Version 4 with access key, secret, optional session token | INTEGRATE | |
| SendEmail Raw content | OPT-OUT | explicitly out of scope (REQUIREMENTS): Simple content carries the whole mail model |
| SendEmail Template content | OPT-OUT | explicitly out of scope (REQUIREMENTS): the library renders its own templates |
| SendEmail ConfigurationSetName | OPT-OUT | not needed yet: SESF-01 deferred; a default configuration set on the identity covers it |
| SendEmail EmailTags | OPT-OUT | explicitly out of scope (REQUIREMENTS) |
| SendEmail custom Headers | OPT-OUT | explicitly out of scope (REQUIREMENTS) |
| SendEmail ListManagementOptions, contact lists and contacts | OPT-OUT | explicitly out of scope (REQUIREMENTS): list management belongs to the consumer |
| SendEmail EndpointId and multi-region endpoints | OPT-OUT | explicitly out of scope (REQUIREMENTS): needs SigV4a |
| SendEmail feedback-forwarding address and identity ARN fields | OPT-OUT | not needed: SES default feedback forwarding applies, and no ARN travels in the options |
| Display names on recipient addresses | OPT-OUT | not needed yet: SESF-02 deferred (unverified for v2) |
| SendBulkEmail | OPT-OUT | explicitly out of scope: the library sends one mail at a time |
| Account operations (GetAccount, PutAccount details, quotas) | OPT-OUT | explicitly out of scope (REQUIREMENTS): SES enforces sandbox and quotas on the server |
| Email identities, DKIM, MAIL FROM, policies, custom verification email | OPT-OUT | not needed: the owner sets up identities in the AWS console; documented in Phase 12 (docs/ses-setup.md) |
| Configuration sets and event destinations | OPT-OUT | not needed yet: SESF-01 deferred; set up by the owner |
| Email templates (create, get, update, delete, test render) | OPT-OUT | not needed: templates are rendered by morimail |
| Suppression list operations | OPT-OUT | not needed: SES applies the account suppression list on send |
| Dedicated IPs, pools and warm-up | OPT-OUT | not needed: account infrastructure owned by the AWS account owner |
| Deliverability dashboard, insights, metrics, import and export jobs | OPT-OUT | not needed: the library reports one send result, not analytics |
| Tenants, reputation entities, resource tagging | OPT-OUT | not needed: account administration outside a mail library |
| AWS credential chain (environment, profiles, SSO, roles, AssumeRole) | OPT-OUT | not needed yet: SESF-03 deferred; credentials are explicit options |
| SES API v1 and the SES SMTP interface | OPT-OUT | explicitly out of scope (REQUIREMENTS): no new dependency, v2 REST only |
