package sample.shop;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Deprecated
public class OrderService<T extends Comparable<T>> implements Auditable, Comparable<OrderService<T>> {

    private static final int MAX_ITEMS = 25;
    private final Map<String, List<T>> orders;
    protected Optional<String> lastError = Optional.empty();

    public OrderService(Map<String, List<T>> orders) {
        this.orders = orders;
    }

    @Override
    public List<T> find(String customerId, int limit) throws IllegalStateException {
        if (customerId == null) {
            throw new IllegalStateException("missing id");
        }
        return orders.getOrDefault(customerId, List.of());
    }

    public static <R> R first(List<R> values) {
        return values.isEmpty() ? null : values.get(0);
    }

    @Override
    public int compareTo(OrderService<T> other) {
        return Integer.compare(orders.size(), other.orders.size());
    }

    private class Line {
        String sku;
        int quantity;
    }
}
