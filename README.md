<h1 align="center">
  <img src="src/main/resources/static/logo.png" alt="Komm logo" width="80"><br>
  Komm Hub
</h1>

<h3 align="center">
  The central service of <a href="https://kommvoice.com">Komm</a>.
</h3>

<p align="center">
  Accounts, friends, direct messages, the list of servers and the website.
</p>

<p align="center">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-orange?logo=openjdk&logoColor=white">
  <img alt="Spring Boot 4" src="https://img.shields.io/badge/Spring%20Boot-4-6DB33F?logo=springboot&logoColor=white">
  <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-required-4169E1?logo=postgresql&logoColor=white">
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/License-MIT-blue"></a>
</p>

---

> **You probably don't need this.** To host a community, use [komm-server](https://github.com/B077AS/komm-server): it works with the official hub at
> [kommvoice.com](https://kommvoice.com). Your own hub is a separate Komm, with its own accounts and servers.

## The parts of Komm

| Part | What | Who runs it |
|---|---|---|
| [komm](https://github.com/B077AS/komm) | The desktop app | Everyone |
| [komm-server](https://github.com/B077AS/komm-server) | The server of a community: channels, messages, voice and files | Who hosts a community |
| **komm-hub** | Accounts, friends, direct messages and the list of servers | [kommvoice.com](https://kommvoice.com) |

## What it does

- **Accounts:** registration with a code by mail, sign-in, and signed-in devices
- **Friends and direct messages,** with reactions, GIFs and files
- **Servers:** it signs the certificate of each server and knows which ones are online
- **Website:** the pages of kommvoice.com

The messages, voice and files of a community never pass through the hub.

## How it works

**A new server.** The owner creates it in the app and gets a code that works once. The server sends the code to the hub on its first start,
and gets a signed certificate back. From then on it uses HTTPS and stays connected to the hub.

**Signing in.** The app sends the password once, with the public half of a key it has just made. From then on it signs a challenge with the
private half, which stays in the computer's keystore. A session lasts as long as the connection; there are no refresh tokens. The account page
on the website lists the signed-in computers and can remove them. The website itself uses an ordinary session cookie.

**Joining a community.** The app connects directly to the server, checks its certificate against the hub, and signs a challenge with the same
device key. The server asks the hub whether that key belongs to the user, and gives back a session that lasts as long as the connection.

## Run your own

You need Java 25, PostgreSQL and a mail account that can send over SMTP.

1. Create a database, such as `komm`. The hub makes the tables.
2. Copy `src/main/resources/application-local.properties.example` to `application-local.properties`. Fill in the database and the mail account.
3. Copy `src/main/filters/local-dev.properties.example` to `local-dev.properties`. The build needs this file.
4. Build and start it:

```bash
mvn clean package -DskipTests
java -Xmx512m -jar target/komm-hub.jar      # on port 8085
```

- **Back up `keys/`.** It is the identity of your hub. Without it, every server has to be set up again.
- **Behind a proxy:** the hub trusts `X-Forwarded-For` from proxies on private addresses, so port 8085 must only be reachable through the proxy.
  A proxy on a public address, such as a CDN, has to be listed in `server.tomcat.remoteip.internal-proxies` or `trusted-proxies`.
- **From an IDE:** run `mvn generate-resources` once, or the website has no icons.
- **Website:** the pages are made for kommvoice.com. Change them for your own hub.

| Setting | What |
|---|---|
| `spring.datasource.*` | The database. Required |
| `spring.mail.*` | The mail account. Required |
| `klipy.api-key` | GIF search, with a key from [Klipy](https://klipy.com) |
| `komm.site.*` | Address, GitHub and download links of the website |
| `komm.beta.enabled` | Registration only with an invite key. Off by default |
| `komm.ratelimit.enabled` | Limits on requests. On by default |

**Invite keys:** a user with `role = 'SUPER_ADMIN'` in the `users` table makes them at `/dashboard`. Accounts that never confirm their mail address are deleted
after 7 days.

## License

[MIT](LICENSE)
