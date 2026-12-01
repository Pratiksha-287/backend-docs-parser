package sample.compact;

import static java.util.Collections.emptyList;
import static java.util.Collections.*;

import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.List;
import java.util.Map;

import sample.compact.model.Item;

@Deprecated
@SuppressWarnings("unused")
public class ConfiguredService extends BaseService implements Runnable, AutoCloseable {

    @Deprecated
    private int first, second;

    private final Map<String, List<Item>> cache = new HashMap<>();

    @Deprecated
    public ConfiguredService() {
        super();
    }

    public ConfiguredService(Map<String, List<Item>> seed) {
        cache.putAll(seed);
    }

    @Override
    public void run() {
        cache.clear();
        helper();
    }

    @Override
    protected void doWork() {
        cache.clear();
        List<Item> items = emptyList();
        helper();
    }

    private void helper() {
        try {
            cache.size();
            cache.clear();
        } catch (IllegalStateException failure) {
            throw failure;
        }
    }

    @Override
    @Deprecated
    public void close() throws IOException {
        cache.clear();
    }
}
