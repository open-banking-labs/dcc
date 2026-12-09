package cn.org.openbanking.dcc.domain.shared;

/** Request conflicts with the current state of a resource. */
public final class ConflictException extends DomainException {

    public ConflictException(String message) {
        super(ErrorCode.CONFLICT, message);
    }
}
