package at.spengergasse.VAG_Diplomarbeit.exception;

public class NotMatchingPasswordsException extends RuntimeException {

    public NotMatchingPasswordsException(String message) {
        super(message);
    }
}
