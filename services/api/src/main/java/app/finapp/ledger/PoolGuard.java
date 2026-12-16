package app.finapp.ledger;

import app.finapp.identity.CurrentUser;
import app.finapp.money.Money;

/**
 * Lets the ledger ask the budget whether taking money out of a currency pool's available to
 * assign is allowed, without depending on the budgeting module (which depends on the ledger).
 * Implemented by budgeting.
 */
public interface PoolGuard {

    /**
     * Serializes budget-affecting writes for the user and fails with 409 OVER_ASSIGN if removing
     * {@code outflow} would make available to assign negative and {@code confirmed} is false.
     * Must run inside the caller's transaction.
     */
    void checkOutflow(CurrentUser user, Money outflow, boolean confirmed);
}
