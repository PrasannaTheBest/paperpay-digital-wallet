# PaperPay Digital Wallet: study guide

For revising the project before an interview. A [PDF version](GUIDE.pdf) is next to this file.

## In one minute

Moving money needs more care than most features: nothing may be lost, doubled or spent twice, even when requests arrive together.

**Built with:** Java 21, Spring Boot 3, Spring Security + JWT, JPA/Hibernate, H2, Next.js 16, React 19, TypeScript, Tailwind CSS

## How it flows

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

## The parts and how they connect

| Part | What it is |
|---|---|
| Frontend | Next.js App Router with a hand-drawn design, Framer Motion and a Zustand store for login. |
| Backend | Spring Boot in layers: controller, service, repository, entity. |
| Data | H2 file database through JPA. Balances are BigDecimal, never double. |
| Connection | The browser sends JSON with a JWT in the Authorization header. CORS allows only listed sites. |

## Read the code in this order

1. `paperpay-backend/.../service/TransactionService.java`: locking and transfers
2. `paperpay-backend/src/test/.../MoneyMovementTest.java`: tests with simultaneous payments
3. `paperpay-backend/.../security/JwtAuthFilter.java`: login on every request
4. `paperpay/lib/api/client.ts`: all API calls in one file

## Basics to know

| Term | Meaning |
|---|---|
| **ACID transaction** | A group of changes that all happen or none do. |
| **Pessimistic lock** | Others wait until you finish with the row. |
| **Deadlock** | Two transactions each hold what the other needs. Locking in a fixed order prevents it. |
| **JWT** | A signed token that proves who you are without a server session. |
| **BigDecimal** | Exact decimal arithmetic. Doubles cannot represent 0.1 exactly. |
| **BCrypt** | A deliberately slow password hash. |

## Interview questions

**Tell me about a bug you fixed.**

Two people paying each other at once could deadlock, and withdrawals took no lock. In tests, only 15 of 40 crossing payments worked, and ten ₹300 withdrawals all succeeded from ₹1,000. Locking wallets in a fixed order fixed both.

**Why does the fraud check wait for the commit?**

It runs on another thread. Before the commit, that thread cannot see the payment.

**What is missing for production?**

A real bank connection, PostgreSQL, refresh tokens, rate limits on login and an append-only ledger.

## Where this is used

Every wallet, bank and UPI app has to solve exactly these concurrency problems.

## What to improve next

- **Double-entry ledger:** Store every movement as two entries and work out balances from them.
- **PostgreSQL and Flyway:** Replace H2 and version the schema.
- **Idempotency keys:** So a double tap cannot pay twice.

## What to learn

- [ ] Spring Boot layers
- [ ] JPA and transactions
- [ ] Database locks
- [ ] JWT
- [ ] Next.js App Router
