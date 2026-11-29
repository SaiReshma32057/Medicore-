# Notification service

The service sends a plain-text email when `POST /api/notifications` is called.
It first saves the notification as `PENDING`, then sends the email and saves
`SENT`. If delivery fails, it saves `FAILED` and returns HTTP `502` with a safe
error and the notification ID. `GET /api/notifications/{id}` continues to return
the notification and its status.

## Create a notification

```http
POST /api/notifications
Content-Type: application/json
```

```json
{
  "userId": 123,
  "message": "Your appointment is tomorrow.",
  "recipientEmail": "patient@example.com",
  "subject": "Appointment reminder"
}
```

`userId` is required; `message` and `subject` must not be blank; and
`recipientEmail` must be a valid email address.

The status endpoint remains `PATCH /api/notifications/{id}/status?value=...`.
It accepts `PENDING`, `SENT`, and `FAILED`, but cannot set `SENT` unless the
service has recorded a successful email delivery.

## SMTP configuration

Configure these environment variables for your SMTP provider:

| Variable | Purpose | Default |
| --- | --- | --- |
| `SMTP_HOST` | SMTP server hostname | `smtp.gmail.com` |
| `SMTP_PORT` | SMTP server port | `587` |
| `SMTP_USERNAME` | SMTP authentication username | Required for deployment |
| `SMTP_PASSWORD` | SMTP authentication password or provider app password | Required for deployment |
| `SMTP_FROM` | Sender email address | Required for deployment |
| `SMTP_TLS` | Enable SMTP STARTTLS | `true` |
| `SMTP_AUTH` | Enable SMTP authentication | `true` |

See [`.env.example`](./.env.example) for the complete service configuration.
Spring Boot does not load `.env` files automatically, so set the values in your
local shell before starting the service; do not put real credentials in source
files or commit them. For example, in PowerShell:

```powershell
$env:SMTP_HOST = "smtp.example.com"
$env:SMTP_PORT = "587"
$env:SMTP_USERNAME = "your-smtp-username"
$env:SMTP_PASSWORD = "your-provider-password"
$env:SMTP_FROM = "notifications@example.com"
$env:SMTP_TLS = "true"
$env:SMTP_AUTH = "true"
```

Replace the example host, sender, and credentials with the values from your
provider. These PowerShell variables apply only to the current shell session.

## Run tests

From `backend/notification-service`, run:

```powershell
mvn test
```

Tests use a mocked `JavaMailSender`; they do not connect to an SMTP server.
