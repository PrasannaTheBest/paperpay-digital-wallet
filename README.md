![PaperPay Digital Wallet: Wallet, UPI-style transfers and fraud alerts in a sketchbook interface](docs/banner.svg)

[Study guide](docs/GUIDE.md) · [Study guide as PDF](docs/GUIDE.pdf)

[![CI](https://github.com/PrasannaTheBest/paperpay-digital-wallet/actions/workflows/ci.yml/badge.svg)](https://github.com/PrasannaTheBest/paperpay-digital-wallet/actions/workflows/ci.yml)

Moving money needs more care than most features: nothing may be lost, doubled or spent twice, even when requests arrive together.

## Highlights

- **Transfers that stay correct under pressure.** Wallets are locked in a fixed order inside one transaction.
- **Fraud alerts** for large, rapid and repeated round-number payments, raised after the payment is saved.
- **Expense tracking** with budgets and monthly analytics.
- **Sign-in** with BCrypt passwords and JWT, plus an admin area.
- **A sketchbook interface** with paper cards, tape and ink.

## A bug worth reading about

The first version locked the sender's wallet first, and withdrawals took no lock. [Tests with simultaneous requests](paperpay-backend/src/test/java/com/paperpay/MoneyMovementTest.java) showed the effect:

| Test | Before | After |
|---|---|---|
| 40 crossing payments between two people | 15 succeeded, the rest deadlocked | **40 succeeded** |
| Ten ₹300 withdrawals from ₹1,000 | 10 succeeded | **3 succeeded, 7 refused** |

The fix is in [`TransactionService`](paperpay-backend/src/main/java/com/paperpay/service/TransactionService.java): always lock the wallet with the lower user id first.

## How it works

```mermaid
flowchart LR
    N0["<b>Next.js page</b><br/>user sends ₹500"]
    N1["<b>JWT filter</b><br/>who is asking?"]
    N2["<b>TransactionService</b><br/>one database transaction"]
    N3["<b>Lock wallets</b><br/>always lowest user id first"]
    N4["<b>Move money</b><br/>debit, credit, record"]
    N5["<b>Commit</b><br/>all of it or none of it"]
    N6["<b>Fraud rules</b><br/>run after commit, raise alerts"]
    N0 --> N1 --> N2 --> N3 --> N4 --> N5 --> N6
```

- **Frontend:** Next.js App Router with a hand-drawn design, Framer Motion and a Zustand store for login.
- **Backend:** Spring Boot in layers: controller, service, repository, entity.
- **Data:** H2 file database through JPA. Balances are BigDecimal, never double.
- **Connection:** The browser sends JSON with a JWT in the Authorization header. CORS allows only listed sites.

## Run it

You need Java 21, Maven and Node.js 22.

```bash
cd paperpay-backend && mvn spring-boot:run      # API on http://localhost:8080
cd paperpay && npm install && npm run dev       # site on http://localhost:3000
```

| Setting | Default | Purpose |
|---|---|---|
| `JWT_SECRET` | a new key at every start | Base64 signing key: `openssl rand -base64 32` |
| `ADMIN_PASSWORD` | `Admin@1234` | Admin account made on first run. Change it before deploying |
| `ALLOWED_ORIGINS` | `http://localhost:3000` | Sites allowed to call the API |
| `NEXT_PUBLIC_API_URL` | `http://localhost:8080/api` | Where the site finds the API |

## Structure

```
paperpay-backend/   Spring Boot: controller > service > repository > entity
paperpay/           Next.js: app (pages), components, lib (API client, login store)
docs/               study guide and file-by-file walkthrough
```

## Limits

A learning project: no real money moves and no bank is connected. Before real use it would need PostgreSQL, an append-only ledger, refresh tokens and login rate limits.

## License

[MIT](LICENSE)
