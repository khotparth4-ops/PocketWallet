package model;

import config.Limits;
import exception.InsufficientBalanceException;
import exception.InvalidAmountException;
import exception.WalletLimitExceededException;
import util.MoneyUtil;

import java.io.Serializable;

/**
 * A wallet holding money in paise.
 *
 * ENCAPSULATION: balancePaise is private and has no setter. The ONLY ways to change it are
 * credit() and debit(), and both check their rules first. So no code anywhere in the app can
 * make a balance negative or above the limit, even by mistake.
 */
public class Wallet implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String walletId;
    private final String ownerId;
    private long balancePaise;   // starts at 0

    /** Creates an empty wallet for a user. */
    public Wallet(String walletId, String ownerId) {
        this.walletId = walletId;
        this.ownerId = ownerId;
    }

    /**
     * Adds money.
     *
     * @throws InvalidAmountException       if the amount is zero or negative
     * @throws WalletLimitExceededException if the new balance would pass Limits.MAX_WALLET_BALANCE
     */
    public void credit(long amountPaise) throws InvalidAmountException, WalletLimitExceededException {
        if (amountPaise <= 0) {
            throw new InvalidAmountException("Amount must be more than zero.");
        }
        // Written as "amount > MAX - balance" instead of "balance + amount > MAX"
        // so a huge amount cannot overflow the long and wrap around to a negative number.
        if (amountPaise > Limits.MAX_WALLET_BALANCE - balancePaise) {
            throw new WalletLimitExceededException("This would take the wallet above the maximum balance of "
                    + MoneyUtil.format(Limits.MAX_WALLET_BALANCE) + ".");
        }
        balancePaise += amountPaise;
    }

    /**
     * Takes money out.
     *
     * @throws InvalidAmountException       if the amount is zero or negative
     * @throws InsufficientBalanceException if the wallet has less than the amount
     */
    public void debit(long amountPaise) throws InvalidAmountException, InsufficientBalanceException {
        if (amountPaise <= 0) {
            throw new InvalidAmountException("Amount must be more than zero.");
        }
        if (amountPaise > balancePaise) {
            throw new InsufficientBalanceException("Insufficient balance. Available: "
                    + MoneyUtil.format(balancePaise) + ".");
        }
        balancePaise -= amountPaise;
    }

    /** @return the current balance in paise */
    public long getBalancePaise() {
        return balancePaise;
    }

    /** @return the wallet ID, e.g. WAL0001 */
    public String getWalletId() {
        return walletId;
    }

    /** @return the user ID of the owner */
    public String getOwnerId() {
        return ownerId;
    }
}
