package com.paperpay.service;

import com.paperpay.dto.request.SendMoneyRequest;
import com.paperpay.dto.response.TransactionResponse;
import com.paperpay.entity.*;
import com.paperpay.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final UpiAccountRepository upiAccountRepository;
    private final FraudDetectionService fraudDetectionService;

    @Transactional
    public TransactionResponse send(User sender, SendMoneyRequest req) {
        // Resolve receiver via UPI ID
        UpiAccount receiverUpi = upiAccountRepository.findByUpiId(req.getToUpiId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "UPI ID not found: " + req.getToUpiId() + ". Make sure the recipient has a PaperPay account."));

        User receiver = receiverUpi.getUser();

        if (receiver.getId().equals(sender.getId())) {
            throw new IllegalArgumentException("You cannot send money to yourself");
        }

        // Check if receiver is active
        if (!receiver.getIsActive()) {
            throw new IllegalArgumentException("Recipient account is inactive");
        }

        // Lock both wallets in a fixed order (lowest user id first). If each payment locked its own
        // sender first, A->B and B->A at the same moment would wait for each other forever.
        boolean senderFirst = sender.getId() < receiver.getId();
        Wallet first = lockWallet(senderFirst ? sender : receiver);
        Wallet second = lockWallet(senderFirst ? receiver : sender);
        Wallet senderWallet = senderFirst ? first : second;
        Wallet receiverWallet = senderFirst ? second : first;

        if (senderWallet.getBalance().compareTo(req.getAmount()) < 0) {
            throw new IllegalArgumentException("Insufficient balance. Available: ₹" + senderWallet.getBalance() + ", Required: ₹" + req.getAmount());
        }

        Transaction.PaymentMethod method;
        try {
            method = Transaction.PaymentMethod.valueOf(req.getMethod().toUpperCase());
        } catch (Exception e) {
            method = Transaction.PaymentMethod.UPI;
        }

        Transaction tx = Transaction.builder()
                .refId(WalletService.generateRefId())
                .sender(sender)
                .receiver(receiver)
                .amount(req.getAmount())
                .type(Transaction.TransactionType.TRANSFER)
                .category("Transfer")
                .method(method)
                .status(Transaction.TransactionStatus.COMPLETED)
                .note(req.getNote())
                .build();
        senderWallet.setBalance(senderWallet.getBalance().subtract(req.getAmount()));
        receiverWallet.setBalance(receiverWallet.getBalance().add(req.getAmount()));
        walletRepository.save(senderWallet);
        walletRepository.save(receiverWallet);
        Transaction saved = transactionRepository.save(tx);

        // The fraud check runs on another thread, so it must wait until this payment is committed.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                fraudDetectionService.checkTransaction(sender, saved);
            }
        });

        return TransactionResponse.from(saved);
    }

    private Wallet lockWallet(User user) {
        return walletRepository.findByUserLocked(user)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found"));
    }

    public Page<TransactionResponse> getTransactions(User user, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Transaction> txPage = transactionRepository.findAllByUser(user, pageable);
        return txPage.map(TransactionResponse::from);
    }

    public List<TransactionResponse> getAllTransactions(User user) {
        return transactionRepository.findAllByUserList(user)
                .stream().map(TransactionResponse::from).collect(Collectors.toList());
    }
}
