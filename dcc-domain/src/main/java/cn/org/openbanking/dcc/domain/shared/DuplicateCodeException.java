package cn.org.openbanking.dcc.domain.shared;

/** A code is already taken in the tenant. */
public final class DuplicateCodeException extends DomainException {

    public DuplicateCodeException(String message) {
        super(ErrorCode.CODE_DUPLICATE, message);
    }
}
