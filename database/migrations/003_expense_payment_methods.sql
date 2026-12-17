-- Run once in each existing user schema before synchronizing the updated app.
ALTER TABLE expenses
    ADD COLUMN payment_method VARCHAR(30) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (payment_method IN ('UNKNOWN', 'PIX', 'DEBIT', 'CREDIT', 'CREDIT_INSTALLMENTS', 'CASH', 'BOLETO')),
    ADD COLUMN installment_count INTEGER NOT NULL DEFAULT 1
        CHECK ((payment_method = 'CREDIT_INSTALLMENTS' AND installment_count BETWEEN 2 AND 36)
            OR (payment_method <> 'CREDIT_INSTALLMENTS' AND installment_count = 1));
