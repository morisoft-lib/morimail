# morimail

morimail is a small Java 17 library that sends templated mail through pluggable transports, one mail at a time. It has three built-in transports: Microsoft Graph, authenticated as an Entra app with a certificate or a client secret; Amazon SES, authenticated with an AWS access key; and the Gmail API, authenticated with a Google service account or a refresh token. The Gmail transport is on `main` and comes with 0.4.0. The repository also holds a command-line sample, `serial-mail`. It sends one template to a CSV of recipients and keeps a journal, so a rerun skips every mail already accepted. The only runtime dependency of the library is Jackson.

**[docs/admin-setup.md](docs/admin-setup.md)** is the step-by-step manual for administrators of Google, Microsoft 365 and Amazon SES. [docs/entra-setup.md](docs/entra-setup.md) adds the certificate commands, the Exchange scoping and the first campaign for Graph, and [docs/ses-setup.md](docs/ses-setup.md) adds the quotas, temporary credentials, the optional configuration set and the first campaign for Amazon SES. The contracts and the deviations from the Microsoft and AWS documentation are in [docs/architecture.md](docs/architecture.md).

## Transports and auth methods

| Transport | Sends through | Auth method | In Java | For whom | Since | Setup |
|-----------|---------------|-------------|---------|----------|-------|-------|
| `graph` | Microsoft 365 through Microsoft Graph | Entra app with a certificate | `EntraClientCredentials.withCertificate` | Microsoft 365 organizations in production | 0.1.0 | [Microsoft 365](docs/admin-setup.md#microsoft-365) |
| `graph` | Microsoft 365 through Microsoft Graph | Entra app with a client secret | `EntraClientCredentials.withSecret` | A first test | 0.1.0 | [Microsoft 365](docs/admin-setup.md#microsoft-365) |
| `ses` | Amazon SES | AWS access key, and for temporary credentials a session token | The account options `region`, `accessKeyId`, `secretAccessKey` and `sessionToken` | AWS accounts | 0.3.0 | [Amazon SES](docs/admin-setup.md#amazon-ses) |
| `gmail` | Gmail API | Google service account with domain-wide delegation | `GoogleCredentials.withServiceAccountKeyFile` | Google Workspace domains | 0.4.0 (not released yet) | [Google Workspace: service account](docs/admin-setup.md#google-workspace-service-account) |
| `gmail` | Gmail API | OAuth client with a refresh token | `GoogleCredentials.withRefreshToken` | One Google account, also a personal one | 0.4.0 (not released yet) | [Google account: refresh token](docs/admin-setup.md#google-account-refresh-token) |

The `gmail` transport is not on Maven Central yet and has not been verified live. Administrators find click-by-click steps and the values to hand over in [docs/admin-setup.md](docs/admin-setup.md).

## Status

morimail is pre-1.0. The API may change between minor versions.

## Coordinates

```xml
<dependency>
  <groupId>de.morisoft</groupId>
  <artifactId>morimail</artifactId>
  <version>0.3.0</version>
</dependency>
```

0.3.0 adds the Amazon SES transport.

## Quick start

```java
import de.morisoft.morimail.*;
import de.morisoft.morimail.entra.EntraClientCredentials;
import java.nio.file.Path;
import java.util.Map;

public class QuickStart {
    public static void main(String[] args) throws MailException {
        var auth = EntraClientCredentials.withCertificate(
            "00000000-0000-0000-0000-000000000000", // directory (tenant) id
            "00000000-0000-0000-0000-000000000000", // application (client) id
            Path.of("/path/app.p12"),
            System.getenv("MAIL_CERT_PASSWORD").toCharArray());

        MailAccount account = MailAccount.builder("entra-main")
            .transport("graph")
            .auth(auth)
            .defaultFrom("newsletter@example.com")
            .build();
        Mailer mailer = Mailer.of(account);

        MailTemplate template = new MailTemplate(
            "Hello $$firstName$$", "<p>Hello $$firstName$$,</p>", "Hello $$firstName$$,");

        // build() throws InvalidMailException, naming what is wrong
        Mail mail = Mail.using("entra-main")
            .to("anna@example.org")
            .template(template, Map.of("firstName", "Anna"))
            .attach(Path.of("info.pdf"))
            .build();

        try {
            mailer.send(mail); // a normal return means accepted, not delivered
        } catch (TransientMailException e) {
            // Not sent this time. Try again later, after e.retryAfter() if present.
            System.err.println("try again later: " + e.getMessage());
        } catch (PermanentMailException e) {
            // This mail will never be accepted as it is. Drop it or fix it.
            // A SenderRejectedException (caught here) means the sending mailbox is
            // missing or not granted: fix the setup before sending more.
            System.err.println("rejected: " + e.getMessage());
        } catch (AuthRequiredException e) {
            // The app's credentials or consent need fixing. Stop until they are fixed.
            System.err.println("authentication needed: " + e.getMessage());
        }
    }
}
```

## Amazon SES

The `ses` transport sends each mail as one Amazon SES v2 `SendEmail` call, signed with an AWS access key (AWS Signature Version 4 on the JDK, no AWS SDK). It takes no `TokenProvider`: the region and the credentials are account options. Set up the AWS side with the [admin manual](docs/admin-setup.md#amazon-ses). [docs/ses-setup.md](docs/ses-setup.md) goes on to the first campaign.

```java
import de.morisoft.morimail.*;
import java.nio.file.Path;
import java.util.Map;

public class SesQuickStart {
    public static void main(String[] args) throws MailException {
        MailAccount account = MailAccount.builder("ses-main")
            .transport("ses")
            .option("region", "eu-central-1")
            .option("accessKeyId", "AKIAIOSFODNN7EXAMPLE")
            .option("secretAccessKey", System.getenv("MAIL_SES_SECRET_ACCESS_KEY"))
            .defaultFrom("newsletter@example.com")
            .build();
        Mailer mailer = Mailer.of(account);

        MailTemplate template = new MailTemplate(
            "Hello $$firstName$$", "<p>Hello $$firstName$$,</p>", "Hello $$firstName$$,");

        Mail mail = Mail.using("ses-main")
            .to("anna@example.org")
            .template(template, Map.of("firstName", "Anna"))
            .attach(Path.of("info.pdf"))
            .build();

        mailer.send(mail); // the exceptions are handled as in the Quick start
    }
}
```

Set `MAIL_SES_SECRET_ACCESS_KEY` before you run it: an unset variable gives a null option value, and `build()` throws `NullPointerException`. With temporary credentials (a key id starting with `ASIA`), also pass the option `sessionToken`.

What differs from Graph:

- The HTML and the text body are both sent, as alternatives.
- A mail may be up to 40,000,000 bytes after base64 encoding, estimated before the call, with at most 50 recipients across To, Cc and Bcc.
- Recipients and Reply-To are sent as bare addresses, without display names.
- The error mapping with its live status is in [docs/spec.md](docs/spec.md), section 10.5, and the deviations from the AWS documentation are in [docs/architecture.md](docs/architecture.md).

## Gmail

The `gmail` transport sends each mail as one Gmail API `messages.send` call, as a finished MIME message. Release 0.3.0 does not contain it: it comes with 0.4.0 and has not been verified live. It takes a `TokenProvider` from the `google` package. Set up the Google side with [docs/admin-setup.md](docs/admin-setup.md).

```java
import de.morisoft.morimail.*;
import de.morisoft.morimail.google.GoogleCredentials;
import java.nio.file.Path;

public class GmailQuickStart {
    public static Mailer mailer() {
        MailAccount account = MailAccount.builder("gmail-main")
            .transport("gmail")
            .auth(GoogleCredentials.withServiceAccountKeyFile(
                Path.of("/path/outside/repo/gmail-sa-key.json"), "newsletter@example.com"))
            .defaultFrom("newsletter@example.com")
            .build();
        return Mailer.of(account);
    }
}
```

For one Google account, use `GoogleCredentials.withRefreshToken(clientId, clientSecret, refreshToken)` and read the client secret and the refresh token from the environment. The HTML and the text body are both sent.

## Inline images

An inline image is shown inside the HTML body instead of arriving as a separate attachment. Add it with `.inline(file, contentId)` and refer to it in the HTML as `cid:` plus the content ID. The `mailer` below is the one from the Quick start.

```java
import de.morisoft.morimail.*;
import java.nio.file.Path;
import java.util.Map;

public class InlineImage {
    public static void send(Mailer mailer) throws MailException {
        MailTemplate template = new MailTemplate(
            "Hello $$firstName$$",
            "<p><img src=\"cid:logo\" alt=\"Logo\"></p><p>Hello $$firstName$$,</p>",
            "Hello $$firstName$$,");

        Mail mail = Mail.using("entra-main")
            .to("anna@example.org")
            .template(template, Map.of("firstName", "Anna"))
            .inline(Path.of("logo.png"), "logo")
            .build();

        mailer.send(mail);
    }
}
```

`build()` checks the images. Every `cid:` reference in the rendered HTML must match the content ID of an inline image exactly, case included, and every inline image must be referenced, so an inline image in a mail without an HTML body fails. Content IDs must be unique in a mail, not blank and free of whitespace, quotes, parentheses and angle brackets, and an inline image needs an `image/` content type.

Inline images count toward the Graph transport's attachment limits: under 3 MiB (3 x 1024 x 1024 bytes) per file and for all attachments together, and at most 4 MiB for the estimated request. Details are in [docs/architecture.md](docs/architecture.md).

## morimail-html

The helper module turns ordinary image sources in an HTML template, such as `<img src="images/logo.png">`, into `cid:` references plus inline images. Convert the template once, before rendering, and use the result for every mail. The helper brings `morimail` with it and adds no other dependency.

```xml
<dependency>
  <groupId>de.morisoft</groupId>
  <artifactId>morimail-html</artifactId>
  <version>0.3.0</version>
</dependency>
```

Local sources resolve against a base directory and must lie inside it.

```java
import de.morisoft.morimail.*;
import de.morisoft.morimail.html.HtmlImages;
import java.nio.file.Path;
import java.util.Map;

public class EmbedImages {
    public static void send(Mailer mailer) throws MailException {
        MailTemplate template = new MailTemplate(
            "Hello $$firstName$$",
            "<p><img src=\"images/logo.png\" alt=\"Logo\"></p><p>Hello $$firstName$$,</p>",
            "Hello $$firstName$$,");

        HtmlImages.Result result = HtmlImages.embed(template, Path.of("campaign"));
        Mail.Builder builder = Mail.using("entra-main")
            .to("anna@example.org")
            .template(result.template(), Map.of("firstName", "Anna"));
        for (Attachment image : result.images()) {
            builder.attach(image);
        }
        Mail mail = builder.build();
        mailer.send(mail);

        // With a work directory, http(s) and data: sources are converted too.
        HtmlImages.Result withRemote = HtmlImages.embed(template, Path.of("campaign"), Path.of("work"));

        // The storable form: HTML whose images are data: URIs.
        MailTemplate storable = HtmlImages.toDataUris(template, Path.of("campaign"));
    }
}
```

`http(s)` and `data:` sources stay unchanged unless a work directory is passed, an existing directory that the caller owns and cleans up. With it the helper downloads remote images into it, with a timeout, a 3 MiB cap and an image type check, and decodes `data:` images there. A template URL can reach any host this machine can reach, so pass a work directory only for templates you trust. Recipient data never reaches the helper, because a `src` with a `$$` placeholder stays unchanged.

`toDataUris` gives the storable form, HTML whose images are `data:` URIs so the template alone carries them, and `embed` with a work directory turns it back into inline images.

## Serial-mail sample

The sample `serial-mail` reads a campaign directory and sends one mail per row of `recipients.csv`.

```text
campaign/
  subject.txt      subject template
  body.html        HTML template
  body.txt         text template (optional)
  recipients.csv   header row with an email column; every column is a placeholder
  attachments/     optional; every file is attached to every mail
  inline/          optional; every file is an inline image of every mail
```

The content ID of a file in `inline/` is its name without the last extension, so `body.html` refers to `logo.png` as `cid:logo`, and the match is exact. Pre-flight checks the campaign before the first mail and stops with exit code 2, sending nothing, when a `cid:` has no image in `inline/`, an image is not referenced, two files share a base name or a file is not an image. It accepts names such as `50%.png` and `a&b.png`, but a mail client may decode the `%` or `&` in the `cid:` reference and then not find the image, so name inline files with ASCII letters, digits, `-`, `_` and `.` only. Dot-files such as `.DS_Store` are skipped. Run `send --help` for every option.

You can try the sample without any account. It renders the example campaign to files and sends nothing:

```bash
./mvnw -B -ntp -DskipTests package -pl morimail-sample-serial -am
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account morimail-sample-serial/example-campaign/account.properties --campaign morimail-sample-serial/example-campaign --dry-run --out out
# or, with the client secret:
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account morimail-sample-serial/dev-account-secret.properties --campaign morimail-sample-serial/example-campaign --dry-run --out out
# or, with Amazon SES (transport=ses):
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account morimail-sample-serial/example-campaign/account-ses.properties --campaign morimail-sample-serial/example-campaign --dry-run --out out
# or, with the Gmail API (transport=gmail):
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account morimail-sample-serial/example-campaign/account-gmail.properties --campaign morimail-sample-serial/example-campaign --dry-run --out out
```

This writes the rendered mails to `out/` and needs no secrets. For a real send, follow [docs/entra-setup.md](docs/entra-setup.md) for Graph or [docs/ses-setup.md](docs/ses-setup.md) for Amazon SES. An account file with `transport=ses` sends through SES, one with `transport=gmail` sends through the Gmail API, and one without a `transport` key sends through Graph. [docs/admin-setup.md](docs/admin-setup.md) has the portal steps for Google, Microsoft 365 and Amazon SES. On Graph the sample sends no `saveToSentItems`, so Graph's default applies and every campaign mail also lands in the sender's Sent Items.

The development account file `morimail-sample-serial/dev-account-ses.properties` reads the `MORIMAIL_DEV_SES_*` variables (see Development setup), and its dry run stops with exit code 2 while they are unset.

The example campaign has `inline/logo.png`. The dry run copies it once to `out/inline/` and the written HTML points at it by relative path, so a browser shows the logo, while a real send keeps the `cid:` reference.

## Development setup

One file on the development machine holds every value the live test and the sample need. Use a test tenant and a test app registration, for SES a test AWS account, and for Gmail a test Google account or Workspace domain, never production credentials.

```bash
cp .env.sample .env
# fill in .env
set -a; . ./.env; set +a
```

The live test sends real mail to `MORIMAIL_DEV_TO`:

```bash
./mvnw -B -ntp -Plive test -pl morimail
```

`LiveSesTest` sends real mail through SES to `MORIMAIL_DEV_SES_TO` when the `MORIMAIL_DEV_SES_*` variables are set, and skips itself while they are empty, so a Graph-only `.env` keeps the live run green. To run only it:

```bash
./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest
```

`LiveGmailTest` sends real mail through the Gmail API to `MORIMAIL_DEV_GMAIL_TO` when the `MORIMAIL_DEV_GMAIL_*` variables are set, and skips itself while they are all empty.

The sample reads the same variables through one of five account files: `morimail-sample-serial/dev-account.properties` for the certificate, `morimail-sample-serial/dev-account-secret.properties` for the client secret, `morimail-sample-serial/dev-account-ses.properties` for Amazon SES, `morimail-sample-serial/dev-account-gmail-sa.properties` for a Gmail service account and `morimail-sample-serial/dev-account-gmail-rt.properties` for a Gmail refresh token:

```bash
./mvnw -B -ntp -DskipTests package -pl morimail-sample-serial -am
java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account morimail-sample-serial/dev-account.properties --campaign morimail-sample-serial/example-campaign --dry-run --out out
```

The dry run stops with exit code 2 and names every key whose variable is unset. A real send drops `--dry-run` and points `--campaign` at a copy with your own test recipients, as in [docs/entra-setup.md](docs/entra-setup.md).

## What morimail is not

- Not a bulk mailer or campaign tool. It sends one mail per call, with no batching, queues, scheduling or retries; those belong to the consumer.
- On Graph, Exchange Online documents a limit of 30 messages per minute per mailbox for SMTP client submission, and 10,000 recipients per day (Microsoft's Exchange Online limits page, read 2026-11-22). Microsoft does not say whether Graph `sendMail` counts against the per-minute limit. The sample's default of 20 mails per minute stays below it either way. Tenants also have a limit for external recipients, and a sender on an onmicrosoft.com address reaches at most 100 external recipients per 24 hours. For bulk mail to external recipients, Microsoft points to Azure Communication Services.
- On Graph, attachments must stay under 3 MiB (3 x 1024 x 1024 bytes), per file and in total. Larger files need Graph upload sessions, which morimail does not do.
- On Graph, one body per mail. When both HTML and text are given, only the HTML is sent.
- On SES, a mail may be at most 40 MB after base64 encoding (morimail estimates 40,000,000 bytes before the call) and have at most 50 recipients across To, Cc and Bcc (AWS SES quotas page, read 2026-12-02).
- On SES, a new account starts in the sandbox in each Region: it sends only to verified addresses and domains, at most 200 messages per 24-hour period and 1 message per second (AWS, read 2026-12-02), until AWS grants production access.
- On SES, an exhausted daily quota or sending rate comes back as `ThrottlingException`, which morimail reports as transient. The serial-mail sample retries such a mail three times and then records it as failed. After three such mails in a row it stops with exit code 3, on every transport. A rerun after the quota has room sends the failed and the untried mails ([docs/ses-setup.md](docs/ses-setup.md), step 7).
- On Gmail, a mail may have at most 500 recipients and at most 36,700,160 bytes after MIME encoding. Google allows a Workspace user 2,000 messages a day, and 500 in a trial, and a personal account 500 (Google's limit pages, read 2026-12-21). Google says a 200 answer does not prove that the mail was sent.

## Delivery semantics

A normal return from send means the service accepted the mail, not that it was delivered.

A send that ended in a timeout may still have been accepted, so retrying after a timeout can deliver the same mail twice: delivery is at-least-once.

The Graph transport sends once and repeats the call only after a 401, once, with a fresh token. The SES transport sends once and never retries. The Gmail transport repeats the call after a 401 like Graph does.

## Tests

The file `morimail/src/test/resources/test-keystore-throwaway.p12` is a throwaway PKCS12 key store for the tests only (password `changeit`, certificate `CN=morimail-test-throwaway`): it protects nothing and is not a leaked credential.

## License

MIT, see [LICENSE](LICENSE).

## Security

To report a vulnerability, see [SECURITY.md](SECURITY.md).
