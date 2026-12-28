package com.stack.ecom.exceptions;

/** A verified payment could not be turned into an order, so the money has to go back. */
public class PaidButNotPlacedException extends ValidationException {
    public PaidButNotPlacedException(String reason) {
        super(reason);
    }
}
