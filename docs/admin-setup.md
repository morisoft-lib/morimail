# Admin setup: Google, Microsoft 365 and Amazon SES for morimail

This manual is for administrators. It shows, click by click, how to set up Google Workspace, a Google account, Microsoft 365 or Amazon SES so that morimail can send mail. You need no Java.

morimail sends mail as an app, not as a person who signs in. It proves who it is with a key, a certificate or a token that you create here, and it can do only what you allow. Each section says what a grant allows before the steps start.

The person who runs morimail is called "the operator" in this manual. It may be you.

The portal labels in this manual were read on the official pages listed at the end on 2026-12-21. Portals rename things, so a label may differ a little. Where no official page confirmed a detail, the manual says so, and the section "Not confirmed yet" lists those details.

Status of the paths:

- Microsoft 365 works with the `graph` transport, with a certificate or a client secret, since release 0.1.0. The steps for all mailboxes were verified live on 2026-11-22. The steps for chosen mailboxes were not.
- The two Google paths use the `gmail` transport. It is not released yet and comes with 0.4.0. It has not been verified live, and neither has this manual.
- Amazon SES works with the `ses` transport since release 0.3.0. Its section follows [ses-setup.md](ses-setup.md), whose console path was run live from an empty AWS account on 2026-12-04. Temporary credentials and an account with production access were not part of that run.

## Which path do you need?

| You send from | Follow | You need these rights |
|---------------|--------|-----------------------|
| A Google Workspace domain, unattended, from any mailbox of the domain | [Google Workspace: service account](#google-workspace-service-account) | A Google Cloud account that may create a project, a service account and a key, and a super administrator of the Workspace domain |
| One Google account, also a personal one, or one Workspace mailbox | [Google account: refresh token](#google-account-refresh-token) | The owner of the mailbox. For a Workspace mailbox in a restricted domain, also a super administrator |
| Microsoft 365 | [Microsoft 365](#microsoft-365) | An application developer, and a Privileged Role Administrator for the consent. For chosen mailboxes only, also an Exchange administrator |
| Amazon SES | [Amazon SES](#amazon-ses) | An AWS sign-in that may administer IAM and Amazon SES, and access to the DNS of the domain |

## How the values reach morimail

You do the portal part. The operator does the rest. At the end of each path a table lists what you hand over: each value, where the portal shows it, and which key of the account file it fills.

The account file is a text file, for example `account.properties`. It has one line per key, such as `tenantId=...`. The sample program of this repository reads it. Three rules hold for every path:

- Ids and addresses go into the account file as they are. They are not secret.
- A secret never goes into the account file. A key that ends in `Env` holds the name of an environment variable, for example `MAIL_CLIENT_SECRET`, never the secret. The operator puts the secret into that variable.
- Hand secrets over through a password manager, and never by mail, chat or ticket. Keep key files and certificate files outside any repository.

## Google Workspace: service account

Use this path when morimail sends unattended from a Google Workspace domain. You create a service account, a JSON key for it and a delegation in the Admin console. Roles you need:

- A Google Cloud account that may create a project, a service account (role Create Service Accounts) and a key (role Service Account Key Admin).
- A super administrator of the Workspace domain for W6.

> **What this grants.** With domain-wide delegation, the service account can send as any user of the domain. The scope allows sending only. It cannot read mail. Whoever has the key file has this power. To allow one mailbox only, use the [refresh-token path](#google-account-refresh-token) with the audience **Internal**. Review the delegation list in the Admin console from time to time. Deleting the entry stops the app at once.

### W1. Create a project

1. Open https://console.cloud.google.com/ and sign in with your Workspace account.
2. Go to **Menu** > **IAM & Admin** > **Create a Project**.
3. In **Project Name**, enter `morimail`.
4. Next to **Location**, select **Browse**.
5. Pick your organization. If it is missing, you are not signed in with a Workspace account.
6. Select **Select**.
7. Select **Create**. This can take up to a few minutes.
8. In the project picker, select the new project.

### W2. Turn on the Gmail API

1. Go to **Menu** > **APIs & Services** > **Library** > **Google Workspace**.
2. Click **Gmail API**.
3. Click **Enable**.

### W3. Create the service account

1. Go to **Menu** > **IAM & Admin** > **Service Accounts**.
2. Select the project.
3. Select **Create service account**.
4. In the service account name, enter `morimail-sender`. Google makes the ID from the name and you cannot change it later.
5. Select **Done**. The account needs no role in the project.

### W4. Create the JSON key

1. On the **Service Accounts** page, click the email address of the account. It ends in `.iam.gserviceaccount.com`.
2. Open the **Keys** tab.
3. Select **Add key** > **Create new key**.
4. Set **Key type** to **JSON**.
5. Select **Create**. The browser downloads the file.

This file is a secret, and it is the only copy. Google cannot give it to you again. Hand it to the operator through a password manager.

If Google refuses to create the key, an organization policy blocks it. The constraint is `iam.disableServiceAccountKeyCreation`. It is on by default for organizations created on or after 2024-05-03. A managed form, `iam.managed.disableServiceAccountKeyCreation`, also exists. An Organization Policy Administrator must exempt the project. Google describes this in its section [Allow service account key creation](https://docs.cloud.google.com/iam/docs/keys-create-delete#allow-creation). The exact text of the refusal is not confirmed.

### W5. Copy the client ID

1. On the **Service Accounts** page, click the email address of the account again.
2. Select **Show advanced settings**.
3. Under **Domain-wide delegation**, copy the **Client ID**. It is a long number, not the email address.

### W6. Allow the delegation

A super administrator does this part.

1. Open https://admin.google.com/ as a super administrator.
2. Go to **Menu** > **Security** > **Access and data control** > **API controls**.
3. Select **Manage Domain Wide Delegation**.
4. Select **Add new**.
5. In **Client ID**, enter the number from W5.
6. In **OAuth scopes (comma-delimited)**, enter `https://www.googleapis.com/auth/gmail.send` and nothing else.
7. Select **Authorize**.
8. Point to the new client ID and select **View details**.
9. Check that the scope is listed.

Google says: "Changes can take up to 24 hours but typically happen more quickly." If multi-party approval is on, another super administrator must approve the entry.

### W7. Check the mailbox

The mailbox must be a user of the domain, not a group. Gmail must be on for it.

1. In the Admin console, go to **Menu** > **Apps** > **Google Workspace** > **Service status**.
2. Look at **Gmail**.

The mailbox also needs a licence that includes Gmail. No page we read says this in these words. Google limits each user to 2,000 messages a day, and to 500 in a trial.

### W8. Hand over

| Value | Where the portal shows it | Key in the account file | Secret | Environment variable |
|-------|---------------------------|-------------------------|--------|----------------------|
| The JSON key file from W4 | Not in the portal. The browser downloaded it once | `keyFile` | The file is secret, its path is not | none |
| Address of the sending mailbox | Your user list in the Admin console | `from` | No | none |
| Fixed text `gmail` | Not in the portal | `transport` | No | none |
| The same address as `from`, optional | Not in the portal | `mailbox` | No | none |

The key `keyFile` takes the absolute path of the file on the machine that runs morimail. The Client ID of W5 stays in the Admin console. It goes into no key.

### W9. When something fails

| morimail prints | What to fix |
|-----------------|-------------|
| `Google token request failed`, `unauthorized_client` | The delegation is missing or not active yet. Check the number and the scope in W6, and wait up to 24 hours. |
| `Google token request failed`, `access_denied` | The scope in W6 is not the one morimail asks for. Compare it letter by letter. |
| `Google token request failed`, `invalid_grant` | The mailbox does not exist, the key was deleted, or the clock of the machine is wrong. |
| `Google token request failed`, `admin_policy_enforced` | A Workspace policy blocks the scope. |
| `Google token request failed`, `disabled_client` | The key or the client is disabled. Enable it or make a new key. |
| `Google token request failed`, `deleted_client` | The service account was deleted. Start again at W3. |
| `Gmail send failed`, `domainPolicy` | The policy of the domain does not allow the app to use Gmail. |
| `Gmail send failed`, `failedPrecondition` | Probably no Gmail for this mailbox. Check W7. This is not confirmed. |
| `keyFile: the file does not exist or is not a regular file` | The operator corrects the path. |

Any other HTTP 403 that names no quota: check W2 first, because the API may be off. This is not confirmed.

## Google account: refresh token

Use this path for one mailbox: a personal Google account, or one Workspace mailbox without delegation. The owner of the mailbox signs in once and allows sending. The refresh token stands for this consent.

What this grants: the app can send mail as this one account, and nothing else. The scope allows sending only. Whoever has the client secret and the refresh token has this power.

There are two ways to the OAuth client. Use R1 (Personal mode) when the account that sends also creates the project and no other account will ever send with it. Use R2 (consent screen) in every other case: another account owns the project, several mailboxes send, or the project already has a consent screen.

### R1. Personal mode: create the OAuth client

Google says Personal mode needs no verification, shows no "unverified app" screen and has no 7-day expiry. The choice is final for the project. You cannot switch an existing project to it.

1. Sign in to https://console.cloud.google.com/ with the account that will send.
2. Open https://console.cloud.google.com/auth/overview/personal
3. Under **Personal mode project**, keep the offered new project or choose **Create a new project**.
4. Set the application type to **Web application**.
5. In **Authorized redirect URIs**, enter `https://developers.google.com/oauthplayground` with no slash at the end.
6. Leave **Use this client for an AI-powered agent** empty.
7. Tick the Terms of Service box.
8. Select **Continue**.
9. In the dialog **OAuth client created**, copy the **Client ID**.
10. In the same dialog, copy the **Client secret**. Google never shows the full secret again.
11. Turn on the Gmail API in this project, as in W2.

Then go on with R3.

### R2. Consent screen and OAuth client

Do this instead of R1. First do W1 (a personal account has no organization to pick) and W2. Then set up the consent screen:

1. Go to **Menu** > **Google Auth platform** > **Branding**.
2. Select **Get started**.
3. In **App name**, enter `morimail`.
4. In **User support email**, enter your address.
5. Select **Next**.
6. For **Audience**, choose **Internal** when the project and the sending mailbox belong to the same Workspace organization. Otherwise choose **External**.
7. Select **Next**.
8. In **Contact Information**, enter your address.
9. Select **Next**.
10. Tick **I agree to the Google API Services: User Data Policy**.
11. Select **Continue**.
12. Select **Create**.

Then add the scope:

1. Open **Data Access**.
2. Select **Add or Remove Scopes**.
3. In the box under **Manually add scopes**, enter `https://www.googleapis.com/auth/gmail.send`
4. Add it to the table. The label of this button is not confirmed.
5. Select **Update**.
6. Select **Save**, if the page shows it. One Google page names Update and another names Save.

For **External** only, publish the app. Until you do, the status is **Testing**. In **Testing**, only listed test users can sign in, and the consent, with the refresh token, expires after 7 days. An app in production that Google has not verified shows a warning at sign-in and may get at most 100 users over its lifetime. Google does not require verification for fewer than 100 users. Internal apps have neither the warning nor the 7 days.

1. Open **Audience**.
2. Select **Publish app**.
3. Check that the status reads **In production**.

Then create the client:

1. Open **Clients**.
2. Select **Create client**.
3. Set **Application type** to **Web application**.
4. In **Name**, enter `morimail`.
5. In **Authorized redirect URIs**, enter `https://developers.google.com/oauthplayground` with no slash at the end.
6. Select **Create**.
7. Copy the **Client ID**.
8. Copy the **Client secret**. It is shown only now. Later the console shows its last four characters only. A client has at most two secrets, and **Add Secret** makes a new one.

A changed redirect URI can take 5 minutes to a few hours to work.

### R3. Get the refresh token with Google's OAuth 2.0 Playground

The owner of the mailbox does this part.

1. Open a private browser window.
2. Open https://developers.google.com/oauthplayground/
3. Click the gear button. The panel **OAuth 2.0 Configuration** opens.
4. Set **OAuth flow** to **Server-side**.
5. Set **Access type** to **Offline**.
6. Set **Force prompt** to **Consent Screen**.
7. Tick **Use your own OAuth credentials**.
8. In **OAuth Client ID**, enter the Client ID.
9. In **OAuth Client secret**, enter the client secret.
10. Click **Close**.
11. In step 1 of the page, select nothing in the list. In the field for your own scopes, enter `https://www.googleapis.com/auth/gmail.send`
12. Click **Authorize APIs**.
13. Sign in with the mailbox that will send.
14. For **External** only: Google warns that it has not verified the app. Go on only because it is your own app. The words and links of this screen are not confirmed.
15. Allow sending mail.
16. In step 2, click **Exchange authorization code for tokens**.
17. Copy the value of **Refresh token**. If the page moved on, open step 2 again.
18. Close the window.

Two cautions. Without your own credentials the Playground revokes the token after 24 hours, and the token then belongs to Google's client, not to yours. The Playground also sends your client ID and secret through a Google server. Google says it does not log them. morimail has no sign-in of its own, so the token comes from this one run.

Personal mode with the Playground: Google documents each part. Nobody tried the combination. This is not confirmed.

### R4. Workspace mailbox only: allow the client

Do this only when your domain restricts apps. A super administrator does it.

1. Open https://admin.google.com/
2. Go to **Security** > **Access and data control** > **API controls** > **Manage App Access**.
3. Select **Configure new app**.
4. Enter the client ID and select **Search**.
5. Pick the app.
6. Choose the organizational unit and select **Continue**.
7. Choose **Specific Google data** with the scope `https://www.googleapis.com/auth/gmail.send`, or choose **Trusted**.
8. Select **Continue**.
9. Select **Finish**.

This can take up to 24 hours.

**What ends a refresh token.** Google lists these cases:

- The user removes the access.
- The token is not used for six months.
- The password of the account changes (this holds for Gmail scopes).
- More than 100 live tokens exist for one account and one client.
- The app is External and in **Testing**, after 7 days.

Then repeat R3 and give the operator the new value. Google also deletes a client that was not used for six months.

To withdraw the access:

1. Open https://myaccount.google.com/linkedapps
2. Go to **Access to your Google Account** and select the app.
3. Select **See details**.
4. Select **Remove access**.
5. Select **Confirm**.

A personal account may send 500 mails a day, with at most 500 recipients in one mail.

### R5. Hand over

| Value | Where the portal shows it | Key in the account file | Secret | Environment variable |
|-------|---------------------------|-------------------------|--------|----------------------|
| Client ID | The dialog **OAuth client created**, or **Clients** | `clientId` | No | none |
| Client secret | The same dialog, shown once | `clientSecretEnv` | Yes | `MAIL_GMAIL_CLIENT_SECRET` holds the secret |
| Refresh token | Step 2 of the Playground | `refreshTokenEnv` | Yes | `MAIL_GMAIL_REFRESH_TOKEN` holds the token |
| Address of the account that signed in | Not in the portal | `from` | No | none |
| Fixed text `gmail` | Not in the portal | `transport` | No | none |

Leave `keyFile` and `mailbox` out. Keys of both ways in one file stop the run before the first mail.

### R6. When something fails

What morimail prints:

| morimail prints | What to fix |
|-----------------|-------------|
| `Google token request failed`, `invalid_grant` | The refresh token was revoked or has expired. Check the list in R4. In R2, check that the status reads **In production**. Repeat R3. |
| `Google token request failed`, `invalid_client` | The client ID or the secret is wrong, or the client was deleted. |
| `Google token request failed`, `org_internal` | The audience is Internal and the mailbox is outside the organization. |
| `Google token request failed`, `admin_policy_enforced` | A Workspace policy blocks the client. See R4. |

What the browser shows during R3:

| The browser shows | What to fix |
|-------------------|-------------|
| `redirect_uri_mismatch` | The redirect URI differs from the one in the client, also by a slash at the end. |
| `client_user_mismatch` | Personal mode, and you signed in with another account than the one that made the project. |
| `admin_policy_enforced` | See R4. |

## Microsoft 365

You need three roles. Microsoft names them on its pages:

- Application Developer registers the app (M1 and M2).
- Privileged Role Administrator grants admin consent to a Microsoft Graph application permission (M3). Cloud Application Administrator is not enough for this.
- For chosen mailboxes only: the Exchange Administrator role in Microsoft Entra ID and the Organization Management role group in Exchange Online (M3).

### M1. Register the app

1. Open https://entra.microsoft.com/ and sign in.
2. Go to **Entra ID** > **App registrations**.
3. Select **New registration**.
4. In **Name**, enter `morimail`.
5. Under **Supported account types**, select the option that starts with **Single tenant only**.
6. Add no redirect URI. Client credentials need none.
7. Select **Register**.
8. On **Overview**, copy **Application (client) ID**. It is the `clientId`.
9. On **Overview**, copy **Directory (tenant) ID**. It is the `tenantId`.

### M2. Add a credential

Choose one of the two credentials.

**Certificate, for production.** The operator makes the certificate with the openssl commands of [step 2 in entra-setup.md](entra-setup.md#2-create-a-certificate) and gives you `app.cer`. This is the public part. It is not a secret. The upload steps are here, so you can skip the upload paragraph of that step.

1. In the app registration, go to **Certificates & secrets** > **Certificates**.
2. Select **Upload certificate**.
3. Select the file `app.cer`. Entra accepts `.cer`, `.pem` and `.crt`.
4. Select **Add**.

morimail does not need the thumbprint.

**Client secret, for a first test.** Microsoft says client secrets are not for production.

1. In the app registration, go to **Certificates & secrets** > **Client secrets**.
2. Select **New client secret**.
3. Enter a description, for example `morimail`.
4. Choose an expiration. Microsoft recommends less than 12 months. The maximum is 24 months.
5. Select **Add**.
6. Copy the **Value** at once. Entra never shows it again. Do not copy the ID next to it.
7. Write the expiry date in a calendar. After that date every send fails until you make a new secret.

### M3. Allow sending

Choose one of the two permissions. Decide first how far the permission reaches.

**All mailboxes.** With admin consent, the app can send as any user of the organization. Whoever has the certificate or the secret has this power too.

1. In the app registration, go to **API permissions**.
2. Select **Add a permission**.
3. Select **Microsoft Graph**.
4. Select **Application permissions**. Do not choose Delegated permissions.
5. Under **Select permissions**, find `Mail.Send` and tick it.
6. Select **Add permissions**.
7. Select **Grant admin consent for** and your tenant's name.
8. Confirm the question.
9. Check that **Status** reads **Granted for** and your tenant's name.

**Chosen mailboxes only.** This is done in Exchange Online PowerShell, not in the portal. It was not verified live. Do not grant the consent above. If it is there already, remove it with [step 4 in entra-setup.md](entra-setup.md#4-the-union-trap), because both grants add up and the wide one wins. Collect these values for the Exchange administrator:

1. Go to **Entra ID** > **Enterprise apps** > **All applications**.
2. Select `morimail`.
3. Copy the **Application ID**.
4. Copy the **Object ID**. This is not the Object ID that **App registrations** shows. The two differ.
5. Add the address of the mailbox.

The Exchange administrator then follows path B in [step 3 of entra-setup.md](entra-setup.md#3-grant-mailsend).

Both ways: a change takes 30 minutes to 2 hours until it is active.

### M4. Check the mailbox

The sending mailbox needs an Exchange Online licence. It must be on your own domain, not on `onmicrosoft.com`. Details and limits are in [step 7 of entra-setup.md](entra-setup.md#7-the-sending-mailbox).

1. Open the Microsoft 365 admin center.
2. Go to **Users** > **Active users**.
3. Select the user of the sending mailbox.
4. Select **Licenses and Apps**.
5. Check that a licence with Exchange Online is on.

### M5. Hand over

| Value | Where the portal shows it | Key in the account file | Secret | Environment variable |
|-------|---------------------------|-------------------------|--------|----------------------|
| Directory (tenant) ID | **App registrations** > `morimail` > **Overview** | `tenantId` | No | none |
| Application (client) ID | **App registrations** > `morimail` > **Overview** | `clientId` | No | none |
| Address of the sending mailbox | **Users** > **Active users** in the Microsoft 365 admin center | `from` | No | none |
| Fixed text `graph` | Not in the portal. You may leave the key out, then morimail uses `graph` | `transport` | No | none |
| The file `app.p12`, with a certificate | Not in the portal. The operator makes it | `certificate.path` | The file is secret, its path is not | none |
| The password of `app.p12`, with a certificate | Not in the portal. The operator chooses it | `certificate.passwordEnv` | Yes | `MAIL_CERT_PASSWORD` holds the password |
| The client secret **Value**, with a secret | **Certificates & secrets** > **Client secrets**, shown once | `secretEnv` | Yes | `MAIL_CLIENT_SECRET` holds the secret |

Use a certificate or a client secret, not both. The key `certificate.path` takes the absolute path of the file on the machine that runs morimail.

### M6. When something fails

| morimail prints | What to fix |
|-----------------|-------------|
| `Entra token request failed`, `AADSTS700016` | The app is not in this tenant. Check both ids from M1. |
| `Entra token request failed`, `AADSTS90002` | The tenant id is wrong. |
| `Entra token request failed`, `AADSTS7000215` | The client secret is wrong. Was the Value copied, and not the ID? |
| `Entra token request failed`, `AADSTS7000222` | The client secret has expired. Make a new one in M2. |
| `Entra token request failed`, `AADSTS700027` | The uploaded certificate does not match `app.p12`. Upload the right `app.cer`. |
| `Graph sendMail failed`, `ErrorAccessDenied` | The permission is missing, is younger than 2 hours, or the mailbox is out of scope. Check M3, wait, run again. |
| `Graph sendMail failed`, `ErrorInvalidUser` | The mailbox does not exist or has no Exchange licence. Check M4. |

## Amazon SES

Use this path when morimail sends through Amazon SES. You verify a domain, then create a policy, a user and an access key. You need:

- An AWS sign-in that may administer IAM and Amazon SES. Do not use the root user for the access key.
- Access to the DNS of the domain, for A2.

> **What this grants.** The access key can send as any address of the domain, in one Region. A verified domain covers its subdomains too. The policy allows sending only. It cannot read mail, and it allows nothing else in the AWS account. Whoever has the key ID and the secret has this power. AWS has a condition key, `ses:FromAddress`, that limits a policy to one sender address. It is described in [the AWS page on access control](https://docs.aws.amazon.com/ses/latest/dg/control-user-access.html#iam-and-ses-examples-from-address). Nobody tried it with morimail.

### A1. Choose the Region

1. Open https://console.aws.amazon.com/ses/ and sign in.
2. In the Region selector of the console, choose a Region that offers Amazon SES.
3. Note the code of the Region, for example `eu-central-1`. morimail needs the code, not the name of the place.

Stay in this Region for every Amazon SES step. The domain, the DNS records, the sandbox and the quotas are separate in each Region. The domain, the policy in A4 and the key `region` must name the same Region.

### A2. Verify the domain

1. Go to **Configuration** > **Identities**. Some pages call it **Verified identities**.
2. Select **Create identity**.
3. Under **Identity details**, select **Domain**.
4. In **Domain**, enter the domain without `www.`, for example `example.com`.
5. Leave **Assign a default configuration set** empty. Keep the other defaults. They give Easy DKIM with a 2048-bit key.
6. Select **Create identity**.
7. On the page of the identity, open the **Authentication** tab.
8. Expand **Publish DNS records**. It shows three CNAME records.
9. Create all three records at your DNS provider.
10. Later, check that **Identity status** reads **Verified** and that **DKIM configuration** reads **Successful**.

Allow up to 72 hours. Keep the underscore in the record names. Some DNS providers add the domain to the name on their own. If yours does, leave the domain out of the name. If the DNS zone is in Route 53 in the same AWS account, Amazon SES can publish the records itself.

For a first try with one address instead of a domain, see [step 2 of ses-setup.md](ses-setup.md#2-verify-the-sending-identity).

### A3. Request production access

A new account is in the sandbox, in each Region. In the sandbox, it sends only to verified addresses and domains, at most 200 messages in 24 hours and 1 message per second. For a first test you can stay there. Then verify each test recipient as in the link at the end of A2.

Do A2 first. AWS says a verified domain speeds up the approval.

1. Go to **Account dashboard**.
2. In the box "Your Amazon SES account is in the sandbox", choose **View Get set up page**.
3. Choose **Request production access**.
4. Choose **Marketing** or **Transactional**, whichever fits most of your mail.
5. In **Website URL**, enter the address of your website.
6. Under **Additional contacts**, enter up to four addresses.
7. Choose the **Preferred contact language**.
8. Tick the box under **Acknowledgement**. You confirm that you mail only people who asked for it and that you have a process for bounces and complaints.
9. Select **Submit request**.

AWS gives a first answer within 96 hours. After the approval, any recipient works. The sender must still be on a verified domain. The **Account dashboard** shows the quota. For the quota, see [step 7 of ses-setup.md](ses-setup.md#7-daily-quota-and-at-least-once-delivery). For bounces and complaints, see the optional configuration set in [step 6 of ses-setup.md](ses-setup.md#6-optional-a-default-configuration-set).

### A4. Create the policy

First find the account ID:

1. At the upper right, choose your account name.
2. Choose **Security credentials**.
3. Under **Account details**, copy the number next to **AWS account ID**. It has 12 digits. If the menu has no such entry, it shows the number next to **Account**.

Then create the policy:

1. Open https://console.aws.amazon.com/iam/
2. Go to **Policies**.
3. Select **Create policy**.
4. In **Policy editor**, choose **JSON**.
5. Replace the text in the editor with the policy below.
6. Replace `eu-central-1`, `123456789012` and `example.com` with your Region, your account ID and your domain.
7. Select **Next**.
8. In **Policy Name**, enter `morimail-ses-send`.
9. Select **Create policy**.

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

Never put a `*` into **Resource**. The key could then send from every identity of the account.

### A5. Create the user

1. Go to **Users**.
2. Select **Create user**.
3. In **User name**, enter `morimail-ses`.
4. Give the user no console access. morimail needs none.
5. Select **Next**.
6. Choose **Attach policies directly**.
7. Tick `morimail-ses-send` and nothing else.
8. Select **Next**.
9. Select **Create user**.

### A6. Create the access key

1. Go to **Users** > `morimail-ses`.
2. Open the **Security credentials** tab.
3. Under **Access keys**, select **Create access key**.
4. Choose **Other**.
5. Select **Next**.
6. Enter a description tag, if you want one. It is optional.
7. Select **Create access key**.
8. Copy the access key ID.
9. Choose **Show** and copy the secret access key. Or choose **Download .csv file**, which holds both.

AWS shows the secret only this once. If you lose it, make a new key. A user can have two keys. Hand the secret over through a password manager. Never make an access key for the root user.

AWS recommends temporary credentials over long-term keys. morimail takes temporary credentials with a session token. It reads no AWS profile and no role. See [step 5 of ses-setup.md](ses-setup.md#5-credentials-for-the-sample).

To withdraw the access:

1. Go to **Users** > `morimail-ses`.
2. Open the **Security credentials** tab.
3. At the key, choose **Actions** > **Deactivate**.
4. Confirm with **Deactivate**.

AWS refuses calls with an inactive key. To remove the key for good, choose **Actions** > **Delete**, enter the key ID, and choose **Delete**. A deleted key cannot be restored.

### A7. Hand over

| Value | Where the portal shows it | Key in the account file | Secret | Environment variable |
|-------|---------------------------|-------------------------|--------|----------------------|
| Code of the Region from A1 | The Region selector of the console | `region` | No | none |
| Access key ID | A6. Later **Users** > `morimail-ses` > **Security credentials** | `accessKeyId` | No | none |
| Secret access key | A6, shown once | `secretAccessKeyEnv` | Yes | `MAIL_SES_SECRET_ACCESS_KEY` holds the secret |
| Sender address on the domain from A2, for example `newsletter@example.com` | Not in the console | `from` | No | none |
| Fixed text `ses` | Not in the console | `transport` | No | none |
| Session token, only with temporary credentials | Where you made them | `sessionTokenEnv` | Yes | `MAIL_SES_SESSION_TOKEN` holds the token |

With the key from A6, the operator leaves `sessionTokenEnv` out. A key whose variable is empty stops the run before the first mail. The policy, the account ID and the user name go into no key.

### A8. When something fails

| morimail prints | What to fix |
|-----------------|-------------|
| `SES SendEmail failed`, `UnrecognizedClientException` | AWS does not know the key ID. Compare `accessKeyId` with A6 and check that the key is active. |
| `SES SendEmail failed`, `InvalidSignatureException` | The secret is wrong. The operator sets the variable again. |
| `SES SendEmail failed`, `AccessDeniedException` | The policy does not fit. Check Region, account ID and domain in A4, and that the user has the policy (A5). |
| `SES SendEmail failed`, `MessageRejected` | The sender is not on a verified domain in this Region. Check A2 and `region`. In the sandbox, check also that each recipient is verified. |
| `SES SendEmail failed`, `ThrottlingException` | The daily quota or the sending rate is used up. Look at the **Account dashboard**. In the sandbox, see A3. The operator runs the same command again later. |
| `SES SendEmail failed`, `SendingPausedException` | AWS stopped sending for the account. Look at the **Account dashboard**. |
| `SES SendEmail failed`, `AccountSuspendedException` | AWS stopped sending for the account. Look at the **Account dashboard**. |
| `SES SendEmail failed`, `ExpiredTokenException` | The temporary credentials have expired. Hand over new ones. |
| `option region must be a region name such as eu-central-1` | The account file holds something else than the code from A1. |

morimail prints the code only, not the text of the AWS answer.

## First test

The operator does this part. It follows [step 8](entra-setup.md#8-fill-in-accountproperties) and [step 9](entra-setup.md#9-verify-with-the-sample) of entra-setup.md. For Google, use `account-gmail.properties` of the example campaign in place of `account.properties` in every command, and read the comments in that file. The file holds a refresh token setup. The comments say what to change for a service account. For Amazon SES, follow steps [5](ses-setup.md#5-credentials-for-the-sample), [8](ses-setup.md#8-fill-in-account-sesproperties) and [9](ses-setup.md#9-verify-with-the-sample) of ses-setup.md instead of those two steps.

Set the two Google secrets the same way as the certificate password, so that the shell reads them without echoing them:

```bash
read -rs MAIL_GMAIL_CLIENT_SECRET && export MAIL_GMAIL_CLIENT_SECRET
read -rs MAIL_GMAIL_REFRESH_TOKEN && export MAIL_GMAIL_REFRESH_TOKEN
```

Send one mail first, with `--limit 1`, to your own address. Run the whole campaign only after that mail arrived.

## Not confirmed yet

- Neither Google path was run against live Google. The `gmail` transport has not been verified live either. The Google steps come from Google's pages only.
- Google, W4: the exact text of the refusal when an organization policy blocks the key.
- Google, W7: whether a licence that includes Gmail is needed. No page says so in these words.
- Google, W9: that `failedPrecondition` means no Gmail for the mailbox, and that a 403 without a named quota means the API is off. Both are guesses.
- Google, R2: the label of the button that adds the scope, and whether the page shows Update or Save.
- Google, R3: the words and links of the "not verified" warning for an External app.
- Google, R3: Personal mode together with the Playground. Each part is documented, the combination was not tried.
- Microsoft 365: the steps for chosen mailboxes were not verified live. [entra-setup.md](entra-setup.md#not-yet-verified-live) lists what no live run has confirmed.
- Microsoft 365: the roles come from Microsoft's pages. Whether a role below the one named also works was not tried.
- Amazon SES: the live run of 2026-12-04 followed [ses-setup.md](ses-setup.md), not the wording of this manual. [ses-setup.md](ses-setup.md#not-yet-verified-live) lists what no live run has confirmed.
- Amazon SES, A2: the 72 hours for the DNS records. They come from a reading of 2026-12-02. The AWS pages read on 2026-12-21 name no time.
- Amazon SES, A4, A5 and A6: the labels in A4 and A5 and the steps to withdraw a key in A6 come from AWS pages only. In A4, this holds for the way to the account ID. In A5, AWS names **Attach policies directly** on its page for existing users. For a new user, its page describes only the way through a group.
- Amazon SES, "What this grants": the condition key `ses:FromAddress`, which limits a policy to one sender address. Nobody tried it with morimail.
- This manual was written from the official pages and, for Amazon SES, from [ses-setup.md](ses-setup.md). A person has not walked through the portals with it yet.

## Sources

Read on 2026-12-21.

- Google: https://developers.google.com/workspace/guides/create-project
- Google: https://developers.google.com/workspace/guides/enable-apis
- Google: https://developers.google.com/workspace/guides/create-credentials (service account, key, client ID, OAuth client)
- Google: https://docs.cloud.google.com/iam/docs/service-accounts-create
- Google: https://docs.cloud.google.com/iam/docs/keys-create-delete
- Google: https://docs.cloud.google.com/resource-manager/docs/organization-policy/restricting-service-accounts
- Google: https://knowledge.workspace.google.com/admin/apps/control-api-access-with-domain-wide-delegation
- Google: https://developers.google.com/identity/protocols/oauth2/service-account
- Google: https://knowledge.workspace.google.com/admin/users/advanced/turn-a-service-on-or-off-for-google-workspace-users
- Google: https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace
- Google: https://developers.google.com/workspace/gmail/api/guides/handle-errors
- Google: https://support.google.com/cloud/answer/15544987 (get started, Personal mode)
- Google: https://support.google.com/cloud/answer/15549945 (audience, publishing status, user cap)
- Google: https://developers.google.com/workspace/guides/configure-oauth-consent
- Google: https://support.google.com/cloud/answer/15549135 (data access)
- Google: https://support.google.com/cloud/answer/7454865 (unverified apps)
- Google: https://support.google.com/cloud/answer/15549257 (clients and secrets)
- Google: https://support.google.com/cloud/answer/13464323 (when verification is not needed)
- Google: https://developers.google.com/oauthplayground/
- Google: https://knowledge.workspace.google.com/admin/apps/control-which-apps-access-google-workspace-data
- Google: https://developers.google.com/identity/protocols/oauth2
- Google: https://support.google.com/accounts/answer/13533235
- Google: https://support.google.com/mail/answer/22839
- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-register-app
- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/how-to-add-credentials
- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-configure-app-access-web-apis
- Microsoft: https://learn.microsoft.com/en-us/entra/identity/enterprise-apps/grant-admin-consent
- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/reference-error-codes
- Microsoft: https://learn.microsoft.com/en-us/exchange/permissions-exo/application-rbac
- Microsoft: https://learn.microsoft.com/en-us/microsoft-365/admin/manage/assign-licenses-to-users
- AWS: https://docs.aws.amazon.com/ses/latest/dg/regions.html
- AWS: https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html
- AWS: https://docs.aws.amazon.com/ses/latest/dg/troubleshoot-verification.html
- AWS: https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html
- AWS: https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html
- AWS: https://docs.aws.amazon.com/ses/latest/dg/control-user-access.html
- AWS: https://docs.aws.amazon.com/service-authorization/latest/reference/list_amazonsimpleemailservicev2.html (the ARN of an identity)
- AWS: https://docs.aws.amazon.com/accounts/latest/reference/manage-acct-identifiers.html
- AWS: https://docs.aws.amazon.com/IAM/latest/UserGuide/access_policies_create-console.html
- AWS: https://docs.aws.amazon.com/IAM/latest/UserGuide/getting-started-workloads.html (create a user)
- AWS: https://docs.aws.amazon.com/IAM/latest/UserGuide/id_users_change-permissions.html
- AWS: https://docs.aws.amazon.com/IAM/latest/UserGuide/access-keys-admin-managed.html
