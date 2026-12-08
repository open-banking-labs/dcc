package cn.org.openbanking.dcc.domain.shared;

/** Referenced object does not exist. */
public final class NotFoundException extends DomainException {

    public NotFoundException(String message) {
        super(ErrorCode.NOT_FOUND, message);
    }
}
