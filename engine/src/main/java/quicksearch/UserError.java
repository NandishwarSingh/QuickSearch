package quicksearch;

/** A failure whose message is written for the person using the app and is safe to show as is. */
public final class UserError extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final String code;

    public UserError(String code, String message) {
        super(message, null, false, false);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
