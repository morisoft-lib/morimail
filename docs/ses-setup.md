# Setting up Amazon SES for morimail

This guide takes you from an empty AWS account to a serial mail sent through Amazon SES whose second run sends nothing. It follows [spec section 10.5](spec.md), where the error table and the limits are. Follow the steps in order.

If you do only the console part, [admin-setup.md](admin-setup.md#amazon-ses) has the click-by-click steps and the list of values to hand over.

## Before you start

You need:

- An AWS account and a sign-in that may administer IAM and Amazon SES.
- A domain whose DNS you control. SES uses it for Easy DKIM.
- JDK 17 and a checkout of this repository.

The repository is public. Every file this guide creates stays outside the repository: the campaign copy with real addresses, and `account-ses.properties` with your real access key id. Create them in a directory of your own, for example `~/morimail-campaigns`. The secret access key is never written into any file.

All values shown are examples: the AWS documented example account ID `123456789012` and access key ID `AKIAIOSFODNN7EXAMPLE`, `example.com` and `example.org`. Replace them with your own.

The AWS console paths and numbers in this guide were read from the AWS pages on 2026-12-02. AWS renames console labels from time to time, so a label may differ a little.

## 1. Choose the region

Pick one AWS Region that offers SES, for example `eu-central-1`. Use the Region selector of the AWS console to stay in that Region for every SES step. Identities, the sandbox status, the sending quotas and the Easy DKIM records are all per Region.

The identity, the Region in the IAM policy ARN and the `region` key must name the same Region.

If they do not, you see these symptoms:

- `MessageRejected` when the From address is not verified in the Region that the `region` key names.
- `AccessDeniedException` when the IAM policy names another Region.

The `region` key takes a Region name such as `eu-central-1`.

## 2. Verify the sending identity

A domain identity with Easy DKIM is the main path. Every address and every subdomain of a verified domain can send, so `newsletter@example.com` needs no identity of its own.

1. Open the Amazon SES console and select your Region.
2. Go to Configuration > Identities > Create identity.
3. Choose Domain, and enter the domain without `www.`, for example `example.com`.
4. Keep the Easy DKIM default (2048-bit keys). The check box "Assign a default configuration set" belongs to the optional step 6; leave it empty for now.
5. Select Create identity.
6. Open the identity page > Authentication tab > Publish DNS records. SES shows three CNAME records. Create them at your DNS provider. With Route 53, SES can publish them itself.

DNS changes can take up to 72 hours. The identity is ready when its status reads "Verified" and DKIM reads "Successful". On some pages the list is titled "Verified identities".

Source: https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html (read 2026-12-02).

Side note: to try the sandbox, one verified email address is enough. Choose Create identity > Email address instead of Domain. SES sends a mail with a link within five minutes, and the link is valid for 24 hours. Addresses are case sensitive. In the sandbox each recipient must be verified the same way. For real campaigns, send from a domain.

## 3. The sandbox and production access

A new account starts in the sandbox, in each Region. In the sandbox, SES allows:

- sending only to verified addresses and domains, or to the AWS mailbox simulator;
- at most "200 messages per 24-hour period";
- at most "1 message per second".

The quota counts recipients, not messages, in a rolling 24-hour window. Source: https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html (read 2026-12-02).

The sample's default `--rate` of 20 mails per minute stays below the sandbox rate. `--rate 60` equals 1 message per second, and a higher rate exceeds it. SES then answers `ThrottlingException` (see step 7). While you are in the sandbox, verify each test recipient first, as in step 2 (Email address).

To leave the sandbox, request production access:

1. Open the Amazon SES console > Account dashboard.
2. In the box "Your Amazon SES account is in the sandbox", choose "View Get set up page".
3. Choose "Request production access".
4. Choose the mail type, Marketing or Transactional, whichever describes most of your mail.
5. Enter your Website URL, up to four additional contacts and the preferred contact language.
6. Tick the acknowledgement and select Submit request.

AWS answers within 96 hours for the first response. A verified domain helps. After approval any recipient works. The From identity still has to be verified, and the quota and the rate depend on your use case.

## 4. A minimal IAM policy, user and access key

### (a) The policy

1. Open the IAM console > Policies > Create policy.
2. In the Policy editor, choose JSON and paste this policy.
3. Select Next, enter the policy name `morimail-ses-send`, then select Create policy.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ses:SendEmail",
      "Resource": "arn:aws:ses:eu-central-1:123456789012:identity/example.com"
    }
  ]
}
```

The identity ARN has this format, quoted from the AWS service authorization page: `arn:${Partition}:ses:${Region}:${Account}:identity/${IdentityName}` (https://docs.aws.amazon.com/service-authorization/latest/reference/list_amazonsimpleemailservicev2.html, read 2026-12-02). Replace `eu-central-1` with your Region from step 1, `123456789012` with your 12-digit AWS account ID and `example.com` with your domain. Never use a wildcard resource.

### (b) The user

1. Open the IAM console > Users > Create user.
2. Enter the user name `morimail-ses` and select Next.
3. Attach the policy `morimail-ses-send` to the user, directly or through a group. Attach nothing else.
4. Select Create user.

Do not create access keys for the root user.

### (c) The access key

1. Open the IAM console > Users > `morimail-ses` > Security credentials tab.
2. In Access keys, choose Create access key.
3. Choose Other, then Next, then Create access key. You may add a description tag first.
4. Choose Show or Download .csv file.

This is the only time AWS shows the secret access key. Keep it outside the repository. Delete the key when you no longer need it. Each user can have two keys.

AWS recommends temporary credentials or IAM Identity Center over long-term user keys (https://docs.aws.amazon.com/IAM/latest/UserGuide/access-keys-admin-managed.html). The next step covers temporary credentials.

## 5. Credentials for the sample

The access key id goes literally into the account file in step 8. It is an identifier, not the secret. The secret goes only into the environment. The shell reads it without echoing it:

```bash
read -rs MAIL_SES_SECRET_ACCESS_KEY && export MAIL_SES_SECRET_ACCESS_KEY
```

Never put the secret on a command line, and never write it into a file.

Temporary credentials: a key id that starts with `ASIA` comes with a session token. Read the token the same way into `MAIL_SES_SESSION_TOKEN`, and remove the `#` before `sessionTokenEnv` in step 8. Temporary credentials expire, possibly during a long campaign. SES then answers `ExpiredTokenException`, the run stops with exit 3, and after you export fresh credentials the same command resumes from the journal. morimail reads no AWS profile, no `~/.aws` file and no credential chain. It uses only these values.

## 6. Optional: a default configuration set

A configuration set gives you event destinations, which publish deliveries, bounces and complaints to services such as SNS or Firehose. It also gives you reputation metrics in CloudWatch for the mails sent with it, with extra charges. The reputation of the whole account is visible without a set, on the Reputation metrics page and the Account dashboard.

morimail sends no `ConfigurationSetName`, so SES applies the default set of the sending identity.

Create a set: Amazon SES console > Configuration > Configuration sets > Create set, enter the name `morimail-events`, then select Create set. Add event destinations afterwards on the Event destinations tab of the set.

Make it the default: Configuration > Identities > `example.com` > Configuration set tab > Edit in "Default configuration set" > choose `morimail-events` > Save changes. You can also tick the check box "Assign a default configuration set" when you create the identity. Set it on the verified domain identity that matches the From address.

Rules from the AWS pages:

- SES uses the default only when the call names no set, and only on verified identities.
- A default on an address identity overrides the default on the domain identity.
- If you delete a set that is still a default, every send fails with a bad request. morimail treats that as permanent: every row fails and the run ends with exit 1. Remove the default first.

The policy from step 4 is enough: a live send on 2026-12-04 with a default configuration set on the identity succeeded without the configuration-set ARN in the policy.

A campaign works without this step.

## 7. Daily quota and at-least-once delivery

The daily quota counts recipients, in a rolling 24-hour window, per Region. The Account dashboard shows "Sending Limits" and "Daily email usage".

An exhausted daily quota or sending rate comes back as `ThrottlingException`, with the text "Daily message quota exceeded" or "Maximum sending rate exceeded". morimail reports it as transient. SES does not send that mail and does not try it again on its own: the AWS page on sending-quota errors says SES "drops the message and doesn't attempt to redeliver it" (https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html, read 2026-12-02). The sample waits 30 seconds and tries again, three times, then records the row as failed and goes on with the next row. After three rows in a row that failed this way, the run stops with exit 3. With the quota exhausted, that takes about 90 seconds per row, and the rows after them are not tried. If fewer than three rows in a row fail, the run goes on to the end and ends with exit 1. Run the same command again once the quota has room: the journal skips accepted rows, and the run sends the failed and the untried ones.

The same page advises waiting up to 10 minutes before a retry. That is longer than the sample's 30 seconds, so for a campaign near the quota, split the recipient list or wait for the next window.

At-least-once: a send that ends in a timeout or a dropped connection after SES received the request is reported as transient. The sample sends that mail again, and the recipient can get it twice. A normal return means SES accepted the mail, not that it was delivered.

## 8. Fill in account-ses.properties

Copy the example campaign to a directory outside the repository. Run this from the repository root:

```bash
mkdir -p ~/morimail-campaigns && test ! -e ~/morimail-campaigns/first-test && cp -r morimail-sample-serial/example-campaign ~/morimail-campaigns/first-test
```

The copy target must not exist yet. If `first-test` is already there (for example from the Graph guide), the command copies nothing, because `cp -r` into an existing directory would create `first-test/example-campaign` and the commands below would not find `account-ses.properties`. Move or delete the old directory first, or use another name here and in every later command.

Edit `account-ses.properties` in the copy. The copy also holds the Graph `account.properties`, which this guide does not use. Start from `account-ses.properties`, not from a Graph account file with `transport` changed, because keys of the other transport are still read and can stop pre-flight. The file uses these keys:

| Key | Value |
|-----|-------|
| `account.id` | Any short id for this account, for example `ses-main`. |
| `transport` | Exactly `ses`. |
| `from` | An address on the domain from step 2, for example `newsletter@example.com`. |
| `region` | The Region from step 1, for example `eu-central-1`. |
| `accessKeyId` | The access key id from step 4, written literally, for example `AKIAIOSFODNN7EXAMPLE`. |
| `secretAccessKeyEnv` | The name of the variable from step 5: `MAIL_SES_SECRET_ACCESS_KEY`. |
| `sessionTokenEnv` | Only for temporary credentials: remove the `#` and keep `MAIL_SES_SESSION_TOKEN`. Otherwise leave the line commented out, because a present key whose variable is unset stops pre-flight with exit 2. |

The file holds the names of environment variables, never the secret.

The library's `ses` transport takes one more, optional account option, `baseUrl`: an absolute https URL (http only for `localhost`, `127.0.0.1` and `[::1]`) for another SES endpoint, such as a FIPS or dual-stack host, while `region` still sets the credential scope. [Spec section 10.5](spec.md) has the full rules. The sample's account file has no `baseUrl` key and does not read such a line, so the sample always sends to `https://email.` plus the Region plus `.amazonaws.com`, for example `https://email.eu-central-1.amazonaws.com`.

Edit `recipients.csv` in the copy. Keep the header line `email,firstName,city,topic`. Put your own address in row 1. Put test addresses that you control in the other rows. In the sandbox, each of them must be verified as in step 3.

The copy, its `journal.jsonl` and its output directory hold real addresses, so keep them outside the repository.

## 9. Verify with the sample

Run one command at a time. Wait for each to finish before you start the next. Run all of them from the repository root.

**(a) Build the sample.**

```bash
./mvnw -B -ntp -DskipTests package -pl morimail-sample-serial -am
```

**(b) Dry run.** This writes the rendered mails and lists the attachments. It needs no environment variable and does not touch the network or the journal. It does not check the SES rules either: whether `region` and `accessKeyId` are well-formed and whether each mail keeps the SES limits, such as the message size and the blocked attachment types, is checked only by a real run, before its first mail; a problem there stops the run with exit 2, and nothing is sent. It ends with `dry run:` plus the number of mails and the output directory.

```bash
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account ~/morimail-campaigns/first-test/account-ses.properties --campaign ~/morimail-campaigns/first-test --dry-run --out ~/morimail-campaigns/first-test-out
```

Open the files in the output directory and read the subject and the body of a mail.

**(c) One real mail.** The real runs need the secret in the environment. If you work in a new shell, run the `read` command from step 5 again. This command sends exactly one mail: row 1, to your own address.

```bash
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account ~/morimail-campaigns/first-test/account-ses.properties --campaign ~/morimail-campaigns/first-test --limit 1
```

The run ends with `accepted 1, skipped 0, failed 0`. Check your inbox.

**(d) The campaign.** Run the same command without `--limit`. Row 1 is skipped, because the journal records it as accepted. The other rows go to your test addresses, at most `--rate` mails per minute (default 20).

```bash
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account ~/morimail-campaigns/first-test/account-ses.properties --campaign ~/morimail-campaigns/first-test
```

**(e) The same command again.** It sends nothing and prints `accepted 0, skipped <rows>, failed 0`, where `<rows>` is the number of rows in `recipients.csv`.

```bash
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account ~/morimail-campaigns/first-test/account-ses.properties --campaign ~/morimail-campaigns/first-test
```

**Exit codes.**

| Exit | Meaning |
|------|---------|
| 0 | Nothing failed. |
| 1 | At least one mail failed, or the journal could not be written. |
| 2 | A pre-flight or argument problem. Nothing was sent. |
| 3 | The run was stopped by a rejected sender, by required authentication, or after three rows in a row that failed transiently after all retries. |

What to do for exit 3:

- `UnrecognizedClientException`: AWS does not know the key id. Check `accessKeyId` and that the key is active.
- `InvalidSignatureException`: the secret is wrong. Run the `read` command from step 5 again.
- `ExpiredTokenException`: the temporary credentials have expired. Export fresh ones (step 5).
- `SendingPausedException` or `AccountSuspendedException`: check the Account dashboard.
- `AccessDeniedException`: check the resource ARN of the policy, its Region and its account ID (step 4).
- `Stopped: 3 rows in a row failed transiently after all retries`: with `ThrottlingException`, the quota or the sending rate is used up, see step 7. With `no response`, check the network. Then run the same command again.

What to do for exit 1:

- `MessageRejected` for every row: the From address is not on a verified identity in this Region. This was seen live for an unverified sender. In the sandbox, also check that each recipient is verified.
- Single `ThrottlingException` rows, fewer than three in a row: see step 7.

A stopped or interrupted run is resumed by running the same command again. Rows already accepted are skipped. A row whose send was interrupted can arrive twice (step 7).

The library's own live test is `LiveSesTest`. The owner runs it with the `MORIMAIL_DEV_SES_*` variables that the root `.env.sample` lists: `./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest`. It sends real mail.

## Not yet verified live

These are the items that no live run has confirmed. The owner's live test of 2026-12-01 sent single mails through the library. The owner's run of this guide on 2026-12-04 confirmed, from an empty AWS account: the console paths of steps 1 to 9, a policy on the domain identity ARN alone, no configuration-set ARN in the policy under a default configuration set, and a full campaign through the sample with real credentials, including the rerun that skips every row.

- The 40,000,000-byte limit: an attachment of 29,980,000 bytes was accepted, but the boundary itself was not sent.
- `AccessDeniedException` as the answer for a missing permission.
- `SignatureDoesNotMatch`: a wrong secret answered `InvalidSignatureException`.
- Throttling (`ThrottlingException`, `TooManyRequestsException`) and whether SES sends `Retry-After`.
- Temporary credentials with a session token.
- An account with production access.
