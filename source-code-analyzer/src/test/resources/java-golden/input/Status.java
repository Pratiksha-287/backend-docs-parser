package sample.shop;

public enum Status {
    NEW("n"), PAID("p"), SHIPPED("s");

    private final String code;

    Status(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
