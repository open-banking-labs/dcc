package cn.org.openbanking.dcc.domain.shared;

/** The caller exceeded a bounded queue or rate; retrying later may succeed. */
public final class RateLimitedException extends DomainException {

    public RateLimitedException(String message) {
        super(ErrorCode.RATE_LIMITED, message);
    }
}
