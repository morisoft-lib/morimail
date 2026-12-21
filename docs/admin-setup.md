# Admin setup: Google and Microsoft 365 for morimail

This manual is for administrators. It shows, click by click, how to set up Google Workspace, a Google account or Microsoft 365 so that morimail can send mail. You need no Java.

morimail sends mail as an app, not as a person who signs in. It proves who it is with a key, a certificate or a token that you create here, and it can do only what you allow. Each section says what a grant allows before the steps start.

The person who runs morimail is called "the operator" in this manual. It may be you.

The portal labels in this manual were read on the official pages listed at the end on 2026-12-21. Portals rename things, so a label may differ a little. Where no official page confirmed a detail, the manual says so, and the section "Not confirmed yet" lists those details.

Status of the paths:

- Microsoft 365 works with the `graph` transport, with a certificate or a client secret, since release 0.1.0. The steps for all mailboxes were verified live on 2026-11-22. The steps for chosen mailboxes were not.
- The two Google paths use the `gmail` transport. It is not released yet and comes with 0.4.0. It has not been verified live, and neither has this manual.
- Amazon SES has its own guide: [ses-setup.md](ses-setup.md).

## Which path do you need?

| You send from | Follow | You need these rights |
|---------------|--------|-----------------------|
| A Google Workspace domain, unattended, from any mailbox of the domain | Google Workspace: service account (below, part W) | A Google Cloud account that may create a project, a service account and a key, and a super administrator of the Workspace domain |
| One Google account, also a personal one, or one Workspace mailbox | Google account: refresh token (below, part R) | The owner of the mailbox. For a Workspace mailbox in a restricted domain, also a super administrator |
| Microsoft 365 | [Microsoft 365](#microsoft-365) | An application developer, and a Privileged Role Administrator for the consent. For chosen mailboxes only, also an Exchange administrator |
| Amazon SES | [ses-setup.md](ses-setup.md) | An AWS sign-in that may administer IAM and Amazon SES |

## How the values reach morimail

You do the portal part. The operator does the rest. At the end of each path a table lists what you hand over: each value, where the portal shows it, and which key of the account file it fills.

The account file is a text file, for example `account.properties`. It has one line per key, such as `tenantId=...`. The sample program of this repository reads it. Three rules hold for every path:

- Ids and addresses go into the account file as they are. They are not secret.
- A secret never goes into the account file. A key that ends in `Env` holds the name of an environment variable, for example `MAIL_CLIENT_SECRET`, never the secret. The operator puts the secret into that variable.
- Hand secrets over through a password manager, and never by mail, chat or ticket. Keep key files and certificate files outside any repository.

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

## First test

The operator does this part. It follows [step 8](entra-setup.md#8-fill-in-accountproperties) and [step 9](entra-setup.md#9-verify-with-the-sample) of entra-setup.md. For Google, use `account-gmail.properties` of the example campaign in place of `account.properties` in every command, and read the comments in that file. The file holds a refresh token setup. The comments say what to change for a service account.

Set the two Google secrets the same way as the certificate password, so that the shell reads them without echoing them:

```bash
read -rs MAIL_GMAIL_CLIENT_SECRET && export MAIL_GMAIL_CLIENT_SECRET
read -rs MAIL_GMAIL_REFRESH_TOKEN && export MAIL_GMAIL_REFRESH_TOKEN
```

Send one mail first, with `--limit 1`, to your own address. Run the whole campaign only after that mail arrived.

## Not confirmed yet

- Microsoft 365: the steps for chosen mailboxes were not verified live. [entra-setup.md](entra-setup.md#not-yet-verified-live) lists what no live run has confirmed.
- Microsoft 365: the roles come from Microsoft's pages. Whether a role below the one named also works was not tried.
- This manual was written from the official pages. A person has not walked through the portals with it yet.

## Sources

Read on 2026-12-21.

- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-register-app
- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/how-to-add-credentials
- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-configure-app-access-web-apis
- Microsoft: https://learn.microsoft.com/en-us/entra/identity/enterprise-apps/grant-admin-consent
- Microsoft: https://learn.microsoft.com/en-us/entra/identity-platform/reference-error-codes
- Microsoft: https://learn.microsoft.com/en-us/exchange/permissions-exo/application-rbac
- Microsoft: https://learn.microsoft.com/en-us/microsoft-365/admin/manage/assign-licenses-to-users
