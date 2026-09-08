package dev.octanebula.voxelmcp.mcp;

/**
 * A tool failure the model can act on. The message is returned to the client as an
 * {@code isError} tool result rather than a protocol error, so the model sees it and can
 * correct its call. Write messages for a model, not a stack trace: say what was wrong and
 * what a valid call looks like.
 */
public class ToolException extends Exception {
    public ToolException(String message) {
        super(message);
    }

    public ToolException(String message, Throwable cause) {
        super(message, cause);
    }
}
