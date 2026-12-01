package sample.shop;

public interface Auditable {

    String AUDIT_PREFIX = "audit-";

    void audit(String message);

    default String describe() {
        return AUDIT_PREFIX + getClass().getSimpleName();
    }
}
