package com.paperpay;

import com.paperpay.dto.request.AddMoneyRequest;
import com.paperpay.dto.request.RegisterRequest;
import com.paperpay.dto.request.SendMoneyRequest;
import com.paperpay.entity.User;
import com.paperpay.repository.FraudAlertRepository;
import com.paperpay.repository.UserRepository;
import com.paperpay.repository.WalletRepository;
import com.paperpay.service.AuthService;
import com.paperpay.service.TransactionService;
import com.paperpay.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/** Money must never be created, lost or spent twice, even when requests arrive together. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.jpa.hibernate.ddl-auto=create-drop"})
@Timeout(60)
class MoneyMovementTest {

    @Autowired AuthService auth;
    @Autowired WalletService wallets;
    @Autowired TransactionService transactions;
    @Autowired UserRepository users;
    @Autowired WalletRepository walletRepository;
    @Autowired FraudAlertRepository alerts;

    User asha, ravi;

    @BeforeEach
    void twoFundedUsers() {
        asha = register();
        ravi = register();
        wallets.addMoney(asha, amount("1000"));
        wallets.addMoney(ravi, amount("1000"));
    }

    @Test
    void transferMovesTheExactAmount() {
        transactions.send(asha, to(ravi, "250.50"));
        assertMoney("749.50", asha);
        assertMoney("1250.50", ravi);
    }

    @Test
    void cannotSpendMoreThanTheBalance() {
        assertThrows(IllegalArgumentException.class, () -> transactions.send(asha, to(ravi, "1000.01")));
        assertMoney("1000.00", asha);
        assertMoney("1000.00", ravi);
    }

    @Test
    void simultaneousPaymentsInBothDirectionsDoNotDeadlock() throws Exception {
        List<Callable<Object>> work = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            work.add(() -> transactions.send(asha, to(ravi, "10")));
            work.add(() -> transactions.send(ravi, to(asha, "10")));
        }
        assertEquals(40, runTogether(work));
        assertMoney("1000.00", asha);
        assertMoney("1000.00", ravi);
    }

    @Test
    void simultaneousWithdrawalsCannotOverdraw() throws Exception {
        List<Callable<Object>> work = new ArrayList<>();
        for (int i = 0; i < 10; i++) work.add(() -> wallets.withdraw(asha, amount("300")));
        assertEquals(3, runTogether(work));
        assertMoney("100.00", asha);
    }

    @Test
    void largeTransferRaisesAnAlertAfterItIsSaved() throws Exception {
        long before = alerts.count();
        wallets.addMoney(asha, amount("90000"));
        transactions.send(asha, to(ravi, "60000"));
        for (int i = 0; i < 50 && alerts.count() == before; i++) Thread.sleep(100);
        assertEquals(before + 1, alerts.count());
    }

    /** Starts every task at the same moment and returns how many succeeded. */
    private int runTogether(List<Callable<Object>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> results = new ArrayList<>();
        for (Callable<Object> t : tasks) results.add(pool.submit(() -> { start.await(); return t.call(); }));
        start.countDown();
        int ok = 0;
        for (Future<Object> r : results) {
            try { r.get(); ok++; } catch (java.util.concurrent.ExecutionException ignored) { /* counted as a refusal */ }
        }
        pool.shutdown();
        return ok;
    }

    private User register() {
        RegisterRequest r = new RegisterRequest();
        r.setFullName("Test User");
        r.setEmail("u" + UUID.randomUUID().toString().replace("-", "") + "@example.com");
        r.setPassword("Str0ng!pass");
        auth.register(r);
        return users.findByEmail(r.getEmail()).orElseThrow();
    }

    private AddMoneyRequest amount(String value) {
        AddMoneyRequest r = new AddMoneyRequest();
        r.setAmount(new BigDecimal(value));
        return r;
    }

    private SendMoneyRequest to(User receiver, String value) {
        SendMoneyRequest r = new SendMoneyRequest();
        r.setToUpiId(receiver.getEmail().split("@")[0] + "@paperpay");
        r.setAmount(new BigDecimal(value));
        return r;
    }

    private void assertMoney(String expected, User u) {
        assertEquals(0, new BigDecimal(expected).compareTo(walletRepository.findByUser(u).orElseThrow().getBalance()));
    }
}
