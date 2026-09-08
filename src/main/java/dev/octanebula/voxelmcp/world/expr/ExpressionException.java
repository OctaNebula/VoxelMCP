package dev.octanebula.voxelmcp.world.expr;

/** A parse or evaluation problem, worded for the model. */
public final class ExpressionException extends Exception {
    public ExpressionException(String message) {
        super(message);
    }
}
